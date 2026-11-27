package com.cyron.CyronCore

import android.content.Context
import android.content.Intent
import com.cyron.CommandProcessor.CommandProcessor
import com.cyron.LoggingEngine.LogCategory
import com.cyron.LoggingEngine.LoggingEngine
import com.cyron.SpeechRecognitionEngine.SpeechRecognitionEngine
import com.cyron.SpeechSynthesisEngine.SpeechSynthesisEngine
import com.cyron.VoiceIdentityEngine.VoiceIdentityEngine
import com.cyron.VoiceIdentityEngine.VoiceVerification
import com.cyron.WakeWordEngine.WakeWordEngine
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class MicMode { OFF, WAKE_WORD, LISTENING, PROCESSING, SPEAKING, ERROR }

/** Everything the UI, notification and tile need to render the live session. */
data class VoiceSessionState(
    val micOn: Boolean = false,
    val mode: MicMode = MicMode.OFF,
    val status: AssistantStatus = AssistantStatus.OFFLINE,
    val voiceVerified: Boolean = false,
    val lastHeard: String = "",
    val reply: String = "",
    val error: String? = null,
    val backendLabel: String = "",
    val wakeWordArmed: Boolean = false,
    val batteryPaused: Boolean = false,
    val wakeWordDetections: Int = 0,
    val awaitingBiometric: Boolean = false,
    val biometricReason: String = "",
    val pendingSimilarity: Float = 0f,
)

/**
 * Orchestrates the always-on voice pipeline: wake word → recognition → voice
 * identity → command → spoken reply, plus the battery-aware microphone rules
 * used by the foreground service.
 */
class CyronVoiceRuntime(
    private val appContext: Context,
    private val settingsRepository: SettingsRepository,
    private val recognitionEngine: SpeechRecognitionEngine,
    private val synthesisEngine: SpeechSynthesisEngine,
    private val identityEngine: VoiceIdentityEngine,
    private val wakeWordEngine: WakeWordEngine,
    private val loggingEngine: LoggingEngine,
    private val commandProcessor: CommandProcessor,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _state = MutableStateFlow(VoiceSessionState())
    val state: StateFlow<VoiceSessionState> = _state.asStateFlow()

    private val _actions = MutableSharedFlow<VoiceAction>(extraBufferCapacity = 4)
    val actions: SharedFlow<VoiceAction> = _actions.asSharedFlow()

    /** Routes requested by spoken commands (AI centers, memory, device, …). */
    private val _routes = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val routes: SharedFlow<String> = _routes.asSharedFlow()

    val wakeWordState: StateFlow<com.cyron.WakeWordEngine.WakeWordState> = wakeWordEngine.state
    val recognitionState = recognitionEngine.state

    private var settings = AppSettings()
    private var screenOn = true
    private var charging = false
    private var pendingConfirmation: CompletableDeferred<Boolean>? = null
    private var utteranceJob: Job? = null
    private var lastWakeWord: String = CyronConstants.DEFAULT_WAKE_WORD

    init {
        scope.launch {
            settingsRepository.settings.collect { updated ->
                val wakeWordChanged = updated.wakeWord != settings.wakeWord ||
                    updated.wakeWordSensitivity != settings.wakeWordSensitivity
                settings = updated
                lastWakeWord = updated.wakeWord
                if (wakeWordChanged && _state.value.micOn) {
                    wakeWordEngine.restart(updated)
                }
                _state.update { it.copy(wakeWordDetections = wakeWordEngine.state.value.detections) }
            }
        }
        scope.launch {
            wakeWordEngine.events.collect {
                _state.update {
                    it.copy(
                        wakeWordDetections = wakeWordEngine.state.value.detections,
                        backendLabel = wakeWordEngine.state.value.backend.label,
                    )
                }
                onWakeWordDetected()
            }
        }
        scope.launch {
            wakeWordEngine.state.collect { wordState ->
                _state.update {
                    it.copy(
                        wakeWordArmed = wordState.armed,
                        backendLabel = wordState.backend.label,
                        wakeWordDetections = wordState.detections,
                        error = wordState.error ?: it.error,
                    )
                }
            }
        }
    }

    // ------------------------------------------------------------- microphone

    fun toggleMic(): Boolean {
        return if (_state.value.micOn) {
            stopVoiceSession()
            false
        } else {
            startVoiceSession()
            true
        }
    }

    fun startVoiceSession() {
        synthesisEngine.initialize()
        _state.update {
            it.copy(
                micOn = true,
                mode = MicMode.WAKE_WORD,
                status = AssistantStatus.LISTENING,
                error = null,
                batteryPaused = false,
            )
        }
        ensureForegroundService()
        if (canListenNow()) {
            wakeWordEngine.start(settings)
        } else {
            pauseForBattery()
        }
        loggingEngine.log(LogCategory.VOICE, "Microphone session started")
    }

    fun stopVoiceSession() {
        wakeWordEngine.stop(message = "Microphone off")
        recognitionEngine.cancel()
        synthesisEngine.stop()
        pendingConfirmation?.complete(false)
        pendingConfirmation = null
        _state.update {
            it.copy(
                micOn = false,
                mode = MicMode.OFF,
                status = AssistantStatus.OFFLINE,
                wakeWordArmed = false,
                batteryPaused = false,
                awaitingBiometric = false,
            )
        }
        runCatching {
            appContext.stopService(Intent(appContext, CyronForegroundService::class.java))
        }
        loggingEngine.log(LogCategory.VOICE, "Microphone session stopped")
    }

    /** Called by the power-state receiver and when the screen turns on/off. */
    fun onPowerStateChange(screenOn: Boolean? = null, charging: Boolean? = null) {
        if (screenOn != null) this.screenOn = screenOn
        if (charging != null) this.charging = charging
        if (!_state.value.micOn) return
        if (canListenNow()) {
            if (!_state.value.wakeWordArmed) {
                wakeWordEngine.start(settings)
            }
            _state.update { it.copy(batteryPaused = false) }
        } else {
            pauseForBattery()
        }
    }

    private fun canListenNow(): Boolean = screenOn || charging

    private fun pauseForBattery() {
        wakeWordEngine.stop(message = "Paused while the screen is off")
        _state.update {
            it.copy(
                batteryPaused = true,
                wakeWordArmed = false,
                status = AssistantStatus.OFFLINE,
                error = "Wake word paused to save battery. Use the Quick Settings tile to trigger CYRON while locked.",
            )
        }
        loggingEngine.log(LogCategory.VOICE, "Wake word paused: screen off and not charging")
    }

    // ------------------------------------------------------------- one turn

    fun requestListening(source: String = "manual") {
        if (!_state.value.micOn) {
            startVoiceSession()
        }
        scope.launch { handleUtterance(source) }
    }

    private fun onWakeWordDetected() {
        if (utteranceJob?.isActive == true) return
        loggingEngine.log(LogCategory.VOICE, "Wake word triggered the assistant")
        utteranceJob = scope.launch { handleUtterance("wake_word") }
    }

    private suspend fun handleUtterance(source: String) {
        wakeWordEngine.stop(message = "Heard you")
        _state.update {
            it.copy(
                mode = MicMode.LISTENING,
                status = AssistantStatus.LISTENING,
                error = null,
                reply = "",
                lastHeard = "",
            )
        }

        val outcome = recognitionEngine.listenOnce(settings)
        if (outcome == null || outcome.text.isBlank()) {
            finishTurn(error = recognitionEngine.state.value.lastError)
            return
        }

        _state.update {
            it.copy(
                mode = MicMode.PROCESSING,
                status = AssistantStatus.EXECUTING,
                lastHeard = outcome.text,
            )
        }

        val verification = if (identityEngine.hasProfile()) {
            identityEngine.verify(outcome.audio, settings)
        } else {
            VoiceVerification.NoProfile
        }

        when (verification) {
            is VoiceVerification.Verified -> _state.update {
                it.copy(voiceVerified = true, status = AssistantStatus.VOICE_VERIFIED)
            }

            is VoiceVerification.Uncertain -> {
                val approved = awaitBiometricFallback(verification)
                if (!approved) {
                    val reply = VoiceCommandRouter.rejectionReply(settings)
                    _state.update { it.copy(voiceVerified = false, status = AssistantStatus.EXECUTING) }
                    speak(reply)
                    finishTurn(error = "Voice match uncertain and biometrics were not confirmed")
                    return
                }
                _state.update { it.copy(voiceVerified = true, status = AssistantStatus.VOICE_VERIFIED) }
            }

            is VoiceVerification.Rejected -> {
                val reply = VoiceCommandRouter.rejectionReply(settings)
                _state.update { it.copy(voiceVerified = false, status = AssistantStatus.EXECUTING) }
                speak(reply)
                finishTurn(error = verification.reason)
                return
            }

            is VoiceVerification.Unavailable -> {
                _state.update { it.copy(voiceVerified = false) }
            }

            VoiceVerification.NoProfile -> Unit
        }

        // Tier 1 device commands run instantly; everything else is answered by
        // the local llama.cpp model with RAG memory. Both persist the turn.
        val result = commandProcessor.handle(outcome.text, source = source)
        _state.update { it.copy(status = AssistantStatus.EXECUTING) }
        speak(result.reply)
        if (result.stopListening) {
            stopVoiceSession()
            return
        }
        result.route?.let { route -> _routes.emit(route) }
        finishTurn()
        loggingEngine.log(
            LogCategory.VOICE,
            "Turn handled ($source): “${outcome.text}” → ${result.tier.name}",
        )
    }

    private fun finishTurn(error: String? = null) {
        val micOn = _state.value.micOn
        _state.update {
            it.copy(
                mode = if (micOn) MicMode.WAKE_WORD else MicMode.OFF,
                status = if (micOn) AssistantStatus.LISTENING else AssistantStatus.OFFLINE,
                error = error,
            )
        }
        if (micOn && canListenNow()) {
            wakeWordEngine.start(settings)
        }
    }

    private suspend fun speak(text: String) {
        _state.update { it.copy(mode = MicMode.SPEAKING, reply = text) }
        synthesisEngine.speak(text, settings)
        _state.update { it.copy(mode = MicMode.PROCESSING) }
    }

    // ---------------------------------------------------- biometric fallback

    private suspend fun awaitBiometricFallback(uncertain: VoiceVerification.Uncertain): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        pendingConfirmation = deferred
        _state.update {
            it.copy(
                awaitingBiometric = true,
                biometricReason = uncertain.reason,
                pendingSimilarity = uncertain.similarity,
            )
        }
        val approved = withTimeoutOrNull(BIOMETRIC_TIMEOUT_MS) { deferred.await() } ?: false
        pendingConfirmation = null
        _state.update { it.copy(awaitingBiometric = false, biometricReason = "") }
        return approved
    }

    /** Called by the UI after BiometricPrompt succeeds or the owner cancels. */
    fun resolveBiometricFallback(approved: Boolean) {
        pendingConfirmation?.complete(approved)
        _state.update { it.copy(awaitingBiometric = false) }
    }

    // ---------------------------------------------------------------- helpers

    private fun ensureForegroundService() {
        runCatching {
            val intent = Intent(appContext, CyronForegroundService::class.java)
                .setAction(CyronForegroundService.ACTION_SYNC)
            appContext.startForegroundService(intent)
        }
    }

    fun energyLevel(): Float = wakeWordEngine.state.value.energy

    companion object {
        private const val BIOMETRIC_TIMEOUT_MS = 45_000L
    }
}
