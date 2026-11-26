package com.cyron.UserInterface.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyron.CyronCore.AppLanguage
import com.cyron.CyronCore.AssistantStatus
import com.cyron.CyronCore.CyronContainer
import com.cyron.CyronCore.LocalizedCopy
import com.cyron.CyronCore.SystemStats
import com.cyron.DiagnosticsEngine.HotwordSupport
import com.cyron.LoggingEngine.LogCategory
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DashboardUiState(
    val assistantName: String = "CYRON",
    val wakeWord: String = "CYRON",
    val language: AppLanguage = AppLanguage.ENGLISH,
    val status: AssistantStatus = AssistantStatus.OFFLINE,
    val transcript: String = "",
    val partialTranscript: String = "",
    val error: String? = null,
    val isListening: Boolean = false,
    val stats: SystemStats = SystemStats(),
    val hotwordSupport: HotwordSupport = HotwordSupport.SOFTWARE,
    val deviceName: String = "",
) {
    val displayTranscript: String
        get() = partialTranscript.ifBlank { transcript }

    val greeting: String
        get() = LocalizedCopy.greeting(assistantName, language)
}

class DashboardViewModel(
    private val container: CyronContainer,
) : ViewModel() {

    private val _state = MutableStateFlow(DashboardUiState())
    val state: StateFlow<DashboardUiState> = _state.asStateFlow()

    private val report = container.diagnosticsEngine.runChecks()

    init {
        _state.update {
            it.copy(
                hotwordSupport = report.hotwordSupport,
                deviceName = report.deviceSummary,
            )
        }

        viewModelScope.launch {
            container.settingsRepository.settings.collect { settings ->
                _state.update {
                    it.copy(
                        assistantName = settings.assistantName,
                        wakeWord = settings.wakeWord,
                        language = settings.language,
                    )
                }
            }
        }

        viewModelScope.launch {
            container.voiceInputController.state.collect { voice ->
                _state.update {
                    it.copy(
                        isListening = voice.isListening,
                        partialTranscript = voice.partialTranscript,
                        error = voice.error,
                        transcript = if (voice.finalTranscript.isNotBlank()) {
                            voice.finalTranscript
                        } else {
                            it.transcript
                        },
                    )
                }
                when {
                    voice.isListening -> _state.update { it.copy(status = AssistantStatus.LISTENING) }
                    voice.finalTranscript.isNotBlank() -> onCommandCaptured(voice.finalTranscript)
                    voice.error != null -> {
                        _state.update { s -> s.copy(status = AssistantStatus.OFFLINE, transcript = s.transcript) }
                        container.loggingEngine.log(LogCategory.VOICE, "Voice input error: ${voice.error}")
                    }
                }
            }
        }

        viewModelScope.launch {
            while (true) {
                val snapshot = container.systemStatsProvider.snapshot()
                _state.update { it.copy(stats = snapshot) }
                delay(3_000)
            }
        }
    }

    private fun onCommandCaptured(command: String) {
        viewModelScope.launch {
            _state.update { it.copy(status = AssistantStatus.EXECUTING) }
            container.loggingEngine.log(LogCategory.VOICE, "Command captured on device: \"$command\"")
            delay(1_600)
            _state.update { it.copy(status = AssistantStatus.OFFLINE) }
            container.voiceInputController.resetTranscript()
        }
    }

    fun toggleListening() {
        val current = _state.value
        if (current.isListening) {
            container.voiceInputController.stopListening()
            return
        }
        _state.update { it.copy(error = null, partialTranscript = "") }
        if (!container.voiceInputController.isAvailable) {
            runSimulatedTranscript()
            return
        }
        container.voiceInputController.startListening(current.language.speechTag)
    }

    /** Used when no on-device recognizer is installed (fresh emulator builds). */
    private fun runSimulatedTranscript() {
        viewModelScope.launch {
            _state.update { it.copy(status = AssistantStatus.LISTENING, isListening = true) }
            val phrase = "Show my system diagnostics"
            val words = phrase.split(" ")
            var progressive = ""
            for (word in words) {
                delay(260)
                progressive = if (progressive.isEmpty()) word else "$progressive $word"
                _state.update { it.copy(partialTranscript = progressive, status = AssistantStatus.VOICE_VERIFIED) }
            }
            _state.update {
                it.copy(
                    isListening = false,
                    partialTranscript = "",
                    transcript = phrase,
                )
            }
            onCommandCaptured(phrase)
        }
    }

    fun clearTranscript() {
        container.voiceInputController.resetTranscript()
        _state.update { it.copy(transcript = "", partialTranscript = "", error = null) }
    }

    fun speakStatus() {
        val current = _state.value
        container.ttsController.speak(
            text = com.cyron.CyronCore.LocalizedCopy.offline(current.language),
            voiceId = container.ttsController.voices.value.firstOrNull()?.id,
            pitch = 1f,
            speed = 1f,
            language = current.language,
        )
    }
}
