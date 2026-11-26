package com.cyron.UserInterface.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyron.CyronCore.CyronContainer
import com.cyron.LoggingEngine.ActivityLogEntry
import com.cyron.LoggingEngine.LogCategory
import com.cyron.SecurityEngine.SecurityState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SecurityUiState(
    val security: SecurityState = SecurityState(),
    val logs: List<ActivityLogEntry> = emptyList(),
    val banner: String? = null,
)

class SecurityViewModel(
    private val container: CyronContainer,
) : ViewModel() {

    private val _state = MutableStateFlow(SecurityUiState())
    val state: StateFlow<SecurityUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            container.securityEngine.state.collect { security ->
                _state.update { it.copy(security = security, banner = security.message ?: it.banner) }
            }
        }
        viewModelScope.launch {
            container.loggingEngine.entries.collect { logs -> _state.update { it.copy(logs = logs) } }
        }
        container.securityEngine.refreshBiometricAvailability()
    }

    fun createPin(pin: String) = viewModelScope.launch {
        container.securityEngine.setPin(pin)
    }

    fun changePin(currentPin: String, newPin: String) = viewModelScope.launch {
        container.securityEngine.changePin(currentPin, newPin)
    }

    fun unlock(pin: String) = viewModelScope.launch {
        container.securityEngine.unlockWithPin(pin)
    }

    fun biometricUnlocked() {
        container.securityEngine.unlockWithBiometric()
    }

    fun lock() {
        container.securityEngine.lock("Owner locked CYRON")
        container.privacyEngine.resetToOffline()
    }

    fun removePin() {
        container.securityEngine.clearPin()
        container.privacyEngine.resetToOffline()
    }

    fun setSessionTimeout(seconds: Int) {
        container.securityEngine.setSessionTimeout(seconds)
        viewModelScope.launch {
            container.settingsRepository.setSessionTimeout(seconds)
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        container.securityEngine.setBiometricEnabled(enabled)
    }

    fun hasPermission(permission: String): Boolean =
        container.diagnosticsEngine.hasPermission(permission)

    fun clearLogs() {
        container.loggingEngine.clear()
        viewModelScope.launch {
            container.loggingEngine.log(LogCategory.SECURITY, "Activity log cleared by owner.")
        }
        _state.update { it.copy(banner = "Activity log cleared.") }
    }

    fun consumeBanner() {
        container.securityEngine.clearMessage()
        _state.update { it.copy(banner = null) }
    }
}
