package com.cyron.SecurityEngine

import android.content.Context
import android.util.Base64
import androidx.biometric.BiometricManager
import com.cyron.CyronCore.CyronConstants
import com.cyron.LoggingEngine.LogCategory
import com.cyron.LoggingEngine.LoggingEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Immutable snapshot of the CYRON lock state. */
data class SecurityState(
    val hasPin: Boolean = false,
    val isLocked: Boolean = false,
    val failedAttempts: Int = 0,
    val lockoutUntil: Long = 0L,
    val sessionTimeoutSeconds: Int = CyronConstants.DEFAULT_SESSION_TIMEOUT_SECONDS,
    val lastUnlockAt: Long = 0L,
    val biometricAvailable: Boolean = false,
    val biometricEnabled: Boolean = false,
    val message: String? = null,
) {
    val isLockedOut: Boolean get() = lockoutUntil > System.currentTimeMillis()
    val lockoutRemainingSeconds: Int
        get() = ((lockoutUntil - System.currentTimeMillis()) / 1000L).toInt().coerceAtLeast(0)
    val attemptsRemaining: Int get() = (MAX_ATTEMPTS - failedAttempts).coerceAtLeast(0)

    companion object {
        const val MAX_ATTEMPTS = 5
        const val LOCKOUT_MS = 60_000L
    }
}

/**
 * Owner-only lock for CYRON. The PIN is stored as a PBKDF2 hash inside the
 * Keystore-encrypted vault; biometrics gate the same session state.
 */
class SecurityEngine(
    context: Context,
    private val logger: LoggingEngine,
) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("cyron_security", Context.MODE_PRIVATE)
    private val vault = KeystoreVault(appContext)

    private val _state = MutableStateFlow(
        SecurityState(
            hasPin = vault.contains(KEY_PIN_HASH),
            isLocked = vault.contains(KEY_PIN_HASH),
            failedAttempts = prefs.getInt(KEY_FAILED_ATTEMPTS, 0),
            lockoutUntil = prefs.getLong(KEY_LOCKOUT_UNTIL, 0L),
            sessionTimeoutSeconds = prefs.getInt(KEY_TIMEOUT, CyronConstants.DEFAULT_SESSION_TIMEOUT_SECONDS),
            biometricEnabled = prefs.getBoolean(KEY_BIOMETRIC_ENABLED, true),
        ),
    )
    val state: StateFlow<SecurityState> = _state.asStateFlow()

    init {
        refreshBiometricAvailability()
        logger.log(LogCategory.SECURITY, "Security engine armed (Keystore + biometric gate).")
    }

    fun refreshBiometricAvailability() {
        val manager = BiometricManager.from(appContext)
        val available = manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
            BiometricManager.BIOMETRIC_SUCCESS
        _state.update { it.copy(biometricAvailable = available) }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC_ENABLED, enabled).apply()
        _state.update { it.copy(biometricEnabled = enabled) }
        logger.log(LogCategory.SECURITY, "Biometric unlock ${if (enabled) "enabled" else "disabled"}.")
    }

    suspend fun setPin(pin: String): Boolean {
        if (!isValidPin(pin)) {
            _state.update { it.copy(message = "PIN must be 4–6 digits.") }
            return false
        }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = hashPin(pin, salt)
        vault.putString(KEY_PIN_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
        vault.putString(KEY_PIN_HASH, hash)
        prefs.edit()
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .putLong(KEY_LOCKOUT_UNTIL, 0L)
            .putLong(KEY_LAST_UNLOCK, System.currentTimeMillis())
            .apply()
        _state.update {
            it.copy(
                hasPin = true,
                isLocked = false,
                failedAttempts = 0,
                lockoutUntil = 0L,
                lastUnlockAt = System.currentTimeMillis(),
                message = "Owner PIN created.",
            )
        }
        logger.log(LogCategory.SECURITY, "Owner PIN created (stored as Keystore-encrypted PBKDF2 hash).")
        return true
    }

    suspend fun changePin(currentPin: String, newPin: String): Boolean {
        if (!verifyPin(currentPin)) {
            _state.update { it.copy(message = "Current PIN is incorrect.") }
            return false
        }
        return setPin(newPin)
    }

    fun clearPin() {
        vault.remove(KEY_PIN_HASH)
        vault.remove(KEY_PIN_SALT)
        prefs.edit().putInt(KEY_FAILED_ATTEMPTS, 0).putLong(KEY_LOCKOUT_UNTIL, 0L).apply()
        _state.update { it.copy(hasPin = false, isLocked = false, failedAttempts = 0, lockoutUntil = 0L) }
        logger.log(LogCategory.SECURITY, "Owner PIN removed. Lock disabled.")
    }

    fun unlockWithPin(pin: String): Boolean {
        val current = _state.value
        if (current.isLockedOut) {
            _state.update { it.copy(message = "Locked out. Try again in ${it.lockoutRemainingSeconds}s.") }
            return false
        }
        if (!verifyPin(pin)) {
            val attempts = current.failedAttempts + 1
            val lockout = attempts >= SecurityState.MAX_ATTEMPTS
            if (lockout) {
                prefs.edit()
                    .putInt(KEY_FAILED_ATTEMPTS, 0)
                    .putLong(KEY_LOCKOUT_UNTIL, System.currentTimeMillis() + SecurityState.LOCKOUT_MS)
                    .apply()
                _state.update {
                    it.copy(
                        failedAttempts = 0,
                        lockoutUntil = System.currentTimeMillis() + SecurityState.LOCKOUT_MS,
                        message = "Too many failed attempts. Locked for 60 seconds.",
                    )
                }
                logger.log(LogCategory.SECURITY, "PIN lockout triggered after ${SecurityState.MAX_ATTEMPTS} failures.")
            } else {
                prefs.edit().putInt(KEY_FAILED_ATTEMPTS, attempts).apply()
                _state.update {
                    it.copy(
                        failedAttempts = attempts,
                        message = "Incorrect PIN. ${SecurityState.MAX_ATTEMPTS - attempts} attempts left.",
                    )
                }
                logger.log(LogCategory.SECURITY, "Failed PIN attempt ($attempts/${SecurityState.MAX_ATTEMPTS}).")
            }
            return false
        }
        prefs.edit().putInt(KEY_FAILED_ATTEMPTS, 0).putLong(KEY_LOCKOUT_UNTIL, 0L).apply()
        markUnlocked("PIN")
        return true
    }

    fun unlockWithBiometric() {
        if (_state.value.isLockedOut) return
        markUnlocked("BiometricPrompt")
    }

    fun lock(reason: String = "Manual lock") {
        if (!_state.value.hasPin) return
        _state.update { it.copy(isLocked = true, message = null) }
        logger.log(LogCategory.SECURITY, "CYRON locked: $reason")
    }

    fun markSessionActivity() {
        prefs.edit().putLong(KEY_LAST_UNLOCK, System.currentTimeMillis()).apply()
        _state.update { it.copy(lastUnlockAt = System.currentTimeMillis()) }
    }

    /** Called from the UI heartbeat to enforce the owner's session timeout. */
    fun enforceSessionTimeout() {
        val current = _state.value
        if (!current.hasPin || current.isLocked) return
        val timeoutMs = current.sessionTimeoutSeconds * 1000L
        val idle = System.currentTimeMillis() - prefs.getLong(KEY_LAST_UNLOCK, System.currentTimeMillis())
        if (idle >= timeoutMs) {
            lock("Session timed out after ${current.sessionTimeoutSeconds}s")
        }
    }

    fun setSessionTimeout(seconds: Int) {
        val clamped = seconds.coerceIn(
            CyronConstants.MIN_SESSION_TIMEOUT_SECONDS,
            CyronConstants.MAX_SESSION_TIMEOUT_SECONDS,
        )
        prefs.edit().putInt(KEY_TIMEOUT, clamped).apply()
        _state.update { it.copy(sessionTimeoutSeconds = clamped) }
        logger.log(LogCategory.SECURITY, "Session timeout set to ${clamped}s.")
    }

    fun clearMessage() {
        _state.update { it.copy(message = null) }
    }

    fun verifyPin(pin: String): Boolean {
        val storedHash = vault.getString(KEY_PIN_HASH) ?: return false
        val salt = vault.getString(KEY_PIN_SALT)?.let { Base64.decode(it, Base64.NO_WRAP) } ?: return false
        val candidate = hashPin(pin, salt)
        return MessageDigest.isEqual(storedHash.toByteArray(), candidate.toByteArray())
    }

    private fun markUnlocked(method: String) {
        prefs.edit().putLong(KEY_LAST_UNLOCK, System.currentTimeMillis()).apply()
        _state.update {
            it.copy(
                isLocked = false,
                failedAttempts = 0,
                lockoutUntil = 0L,
                lastUnlockAt = System.currentTimeMillis(),
                message = "Unlocked with $method.",
            )
        }
        logger.log(LogCategory.SECURITY, "CYRON unlocked via $method.")
    }

    private fun hashPin(pin: String, salt: ByteArray): String {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 60_000, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val hash = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return Base64.encodeToString(hash, Base64.NO_WRAP)
    }

    private fun isValidPin(pin: String): Boolean = pin.length in 4..6 && pin.all { it.isDigit() }

    private companion object {
        const val KEY_PIN_HASH = "owner_pin_hash"
        const val KEY_PIN_SALT = "owner_pin_salt"
        const val KEY_FAILED_ATTEMPTS = "failed_attempts"
        const val KEY_LOCKOUT_UNTIL = "lockout_until"
        const val KEY_TIMEOUT = "session_timeout"
        const val KEY_LAST_UNLOCK = "last_unlock"
        const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
    }
}
