package com.cyron.UserInterface.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyron.CyronCore.AppLanguage
import com.cyron.CyronCore.AppSettings
import com.cyron.CyronCore.CyronContainer
import com.cyron.CyronCore.VoiceOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val voices: List<VoiceOption> = emptyList(),
    val ttsReady: Boolean = false,
    val message: String? = null,
    val isSpeaking: Boolean = false,
)

class SettingsViewModel(
    private val container: CyronContainer,
) : ViewModel() {

    private val _state = MutableStateFlow(SettingsUiState())
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    init {
        container.ttsController.initialize()
        viewModelScope.launch {
            container.settingsRepository.settings.collect { settings ->
                _state.update { it.copy(settings = settings) }
            }
        }
        viewModelScope.launch {
            container.ttsController.voices.collect { voices ->
                _state.update { current ->
                    val selected = current.settings.voiceName
                    val resolved = if (selected.isBlank() || voices.none { it.id == selected }) {
                        voices.firstOrNull()?.id ?: ""
                    } else {
                        selected
                    }
                    current.copy(voices = voices, settings = current.settings.copy(voiceName = resolved))
                }
            }
        }
        viewModelScope.launch {
            container.ttsController.isReady.collect { ready ->
                _state.update { it.copy(ttsReady = ready) }
            }
        }
    }

    fun setAssistantName(value: String) = viewModelScope.launch {
        container.settingsRepository.setAssistantName(value)
        container.loggingEngine.log(
            com.cyron.LoggingEngine.LogCategory.SETTINGS,
            "Assistant name updated to \"${value.trim()}\".",
        )
    }

    fun setWakeWord(value: String) = viewModelScope.launch {
        container.settingsRepository.setWakeWord(value)
        container.loggingEngine.log(
            com.cyron.LoggingEngine.LogCategory.SETTINGS,
            "Wake word updated to \"${value.trim()}\".",
        )
    }

    fun setVoice(voiceId: String) = viewModelScope.launch {
        container.settingsRepository.setVoiceName(voiceId)
    }

    fun setPitch(value: Float) = viewModelScope.launch {
        container.settingsRepository.setPitch(value)
    }

    fun setSpeed(value: Float) = viewModelScope.launch {
        container.settingsRepository.setSpeed(value)
    }

    fun setLanguage(language: AppLanguage) = viewModelScope.launch {
        container.settingsRepository.setLanguage(language)
        container.loggingEngine.log(
            com.cyron.LoggingEngine.LogCategory.SETTINGS,
            "Assistant language set to ${language.label}.",
        )
    }

    fun testVoice() {
        val current = _state.value
        val phrase = container.ttsController.samplePhrase(current.settings.assistantName, current.settings.language)
        if (!current.ttsReady) {
            container.ttsController.initialize()
            _state.update { it.copy(message = "Preparing offline voices… tap Test again in a moment.") }
            return
        }
        _state.update { it.copy(isSpeaking = true, message = null) }
        container.ttsController.initialize()
        container.ttsController.speak(
            text = phrase,
            voiceId = current.settings.voiceName.ifBlank { null },
            pitch = current.settings.pitch,
            speed = current.settings.speed,
            language = current.settings.language,
            onMissingVoice = {
                _state.update { it.copy(isSpeaking = false, message = "No offline voice installed for this language.") }
            },
        )
        viewModelScope.launch {
            kotlinx.coroutines.delay(2_000)
            _state.update { it.copy(isSpeaking = false) }
        }
        container.loggingEngine.log(com.cyron.LoggingEngine.LogCategory.VOICE, "Voice studio test played.")
    }

    fun stopVoice() {
        container.ttsController.stop()
        _state.update { it.copy(isSpeaking = false) }
    }

    fun consumeMessage() {
        _state.update { it.copy(message = null) }
    }

    override fun onCleared() {
        container.ttsController.stop()
        super.onCleared()
    }
}
