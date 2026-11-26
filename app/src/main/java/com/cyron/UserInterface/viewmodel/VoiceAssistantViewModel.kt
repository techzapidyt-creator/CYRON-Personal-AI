package com.cyron.UserInterface.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyron.CyronCore.AppLanguage
import com.cyron.CyronCore.AppSettings
import com.cyron.CyronCore.CyronContainer
import com.cyron.CyronCore.MicMode
import com.cyron.CyronCore.ModelKind
import com.cyron.CyronCore.VoiceOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class VoiceAssistantUiState(
    val language: AppLanguage = AppLanguage.ENGLISH,
    val voiceName: String = "",
    val pitch: Float = 1f,
    val speed: Float = 1f,
    val voices: List<VoiceOption> = emptyList(),
    val ttsReady: Boolean = false,
    val asrModelLabel: String = "",
    val asrModelReady: Boolean = false,
    val ttsModelLabel: String = "",
    val micOn: Boolean = false,
    val mode: MicMode = MicMode.OFF,
    val isListening: Boolean = false,
    val lastHeard: String = "",
    val reply: String = "",
    val error: String? = null,
    val energy: Float = 0f,
    val backendLabel: String = "",
)

class VoiceAssistantViewModel(private val container: CyronContainer) : ViewModel() {

    private val _state = MutableStateFlow(VoiceAssistantUiState())
    val state: StateFlow<VoiceAssistantUiState> = _state.asStateFlow()

    private var settings = AppSettings()

    init {
        container.speechSynthesisEngine.initialize()
        viewModelScope.launch {
            container.settingsRepository.settings.collect { updated ->
                settings = updated
                val asr = container.modelManager.resolvedModel(ModelKind.ASR, updated.asrModelId)
                val ttsModel = container.modelManager.resolvedModel(ModelKind.TTS, updated.ttsModelId)
                _state.update {
                    it.copy(
                        language = updated.language,
                        voiceName = updated.voiceName,
                        pitch = updated.pitch,
                        speed = updated.speed,
                        asrModelLabel = asr?.displayName.orEmpty(),
                        asrModelReady = asr != null,
                        ttsModelLabel = ttsModel?.displayName.orEmpty(),
                    )
                }
            }
        }
        viewModelScope.launch {
            container.speechSynthesisEngine.voices.collect { voices ->
                _state.update { it.copy(voices = voices, ttsReady = container.speechSynthesisEngine.androidReady.value) }
            }
        }
        viewModelScope.launch {
            container.speechSynthesisEngine.androidReady.collect { ready ->
                _state.update { it.copy(ttsReady = ready) }
            }
        }
        viewModelScope.launch {
            container.voiceRuntime.state.collect { session ->
                _state.update {
                    it.copy(
                        micOn = session.micOn,
                        mode = session.mode,
                        lastHeard = session.lastHeard.ifBlank { it.lastHeard },
                        reply = session.reply.ifBlank { it.reply },
                        error = session.error,
                        backendLabel = session.backendLabel,
                    )
                }
            }
        }
        viewModelScope.launch {
            container.wakeWordEngine.state.collect { word ->
                _state.update { it.copy(energy = word.energy) }
            }
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { container.settingsRepository.setLanguage(language) }
    }

    fun setVoice(voiceId: String) {
        viewModelScope.launch { container.settingsRepository.setVoiceName(voiceId) }
    }

    fun setPitch(value: Float) {
        viewModelScope.launch { container.settingsRepository.setPitch(value) }
    }

    fun setSpeed(value: Float) {
        viewModelScope.launch { container.settingsRepository.setSpeed(value) }
    }

    fun testVoice() {
        viewModelScope.launch {
            val phrase = container.speechSynthesisEngine.samplePhrase(
                assistantName = settings.assistantName,
                language = settings.language,
            )
            container.speechSynthesisEngine.speak(phrase, settings)
        }
    }

    fun listenNow() {
        container.voiceRuntime.requestListening("voice_center")
    }

    fun toggleMic() {
        if (container.voiceRuntime.state.value.micOn) {
            container.voiceRuntime.stopVoiceSession()
        } else {
            container.voiceRuntime.startVoiceSession()
        }
    }

    fun stopSpeaking() {
        container.speechSynthesisEngine.stop()
    }
}
