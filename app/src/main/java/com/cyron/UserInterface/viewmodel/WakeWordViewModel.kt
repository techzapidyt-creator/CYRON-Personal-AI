package com.cyron.UserInterface.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyron.CyronCore.AppSettings
import com.cyron.CyronCore.CyronContainer
import com.cyron.WakeWordEngine.WakeWordBackend
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WakeWordUiState(
    val wakeWord: String = "CYRON",
    val enabled: Boolean = true,
    val sensitivity: Float = 0.5f,
    val cooldownMs: Int = 2_000,
    val backend: WakeWordBackend = WakeWordBackend.UNAVAILABLE,
    val armed: Boolean = false,
    val detections: Int = 0,
    val rejected: Int = 0,
    val energy: Float = 0f,
    val message: String = "",
    val error: String? = null,
    val micOn: Boolean = false,
    val batteryPaused: Boolean = false,
)

class WakeWordViewModel(private val container: CyronContainer) : ViewModel() {

    private val _state = MutableStateFlow(WakeWordUiState())
    val state: StateFlow<WakeWordUiState> = _state.asStateFlow()

    private var settings = AppSettings()

    init {
        viewModelScope.launch {
            container.settingsRepository.settings.collect { updated ->
                settings = updated
                _state.update {
                    it.copy(
                        wakeWord = updated.wakeWord,
                        enabled = updated.wakeWordEnabled,
                        sensitivity = updated.wakeWordSensitivity,
                        cooldownMs = updated.wakeWordCooldownMs,
                    )
                }
            }
        }
        viewModelScope.launch {
            container.wakeWordEngine.state.collect { word ->
                _state.update {
                    it.copy(
                        backend = word.backend,
                        armed = word.armed,
                        detections = word.detections,
                        rejected = word.rejectedActivations,
                        energy = word.energy,
                        message = word.message,
                        error = word.error,
                    )
                }
            }
        }
        viewModelScope.launch {
            container.voiceRuntime.state.collect { session ->
                _state.update {
                    it.copy(micOn = session.micOn, batteryPaused = session.batteryPaused)
                }
            }
        }
    }

    fun setSensitivity(value: Float) {
        viewModelScope.launch {
            container.settingsRepository.setWakeWordSensitivity(value)
            if (settings.micOn()) container.wakeWordEngine.restart(settings)
        }
    }

    fun setCooldown(valueMs: Int) {
        viewModelScope.launch { container.settingsRepository.setWakeWordCooldownMs(valueMs) }
    }

    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsRepository.setWakeWordEnabled(enabled)
            val updated = settings.copy(wakeWordEnabled = enabled)
            if (!enabled) {
                container.wakeWordEngine.stop("Wake word disabled")
            } else if (container.voiceRuntime.state.value.micOn) {
                container.wakeWordEngine.restart(updated)
            }
        }
    }

    fun toggleMic() {
        if (container.voiceRuntime.state.value.micOn) {
            container.voiceRuntime.stopVoiceSession()
        } else {
            container.voiceRuntime.startVoiceSession()
        }
    }

    fun resetStats() {
        container.wakeWordEngine.resetStats()
        _state.update { it.copy(detections = 0, rejected = 0) }
    }

    private fun AppSettings.micOn(): Boolean = container.voiceRuntime.state.value.micOn
}
