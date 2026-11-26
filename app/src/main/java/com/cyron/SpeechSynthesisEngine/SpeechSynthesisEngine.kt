package com.cyron.SpeechSynthesisEngine

import com.cyron.CyronCore.AppLanguage
import com.cyron.CyronCore.AppSettings
import com.cyron.CyronCore.ModelKind
import com.cyron.CyronCore.ModelManager
import com.cyron.CyronCore.VoiceOption
import com.cyron.LoggingEngine.LoggingEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

data class SynthesisState(
    val isSpeaking: Boolean = false,
    val engineLabel: String = "",
    val lastSpoken: String = "",
    val error: String? = null,
)

/**
 * Chooses the voice for each reply: an imported neural voice when one is
 * assigned, otherwise the installed Android TTS voice with the owner's pitch,
 * speed and `hi-IN` / `en-IN` locale.
 */
class SpeechSynthesisEngine(
    private val androidTts: AndroidTtsEngine,
    private val modelManager: ModelManager,
    private val loggingEngine: LoggingEngine,
) {

    private val _state = MutableStateFlow(SynthesisState())
    val state: StateFlow<SynthesisState> = _state.asStateFlow()

    val voices: StateFlow<List<VoiceOption>> get() = androidTts.voices
    val androidReady: StateFlow<Boolean> get() = androidTts.ready

    private var neural: OfflineNeuralTts? = null
    private var neuralKey: String? = null

    fun initialize() {
        androidTts.initialize()
    }

    suspend fun speak(text: String, settings: AppSettings): Boolean {
        if (text.isBlank()) return false
        _state.value = _state.value.copy(isSpeaking = true, error = null)

        androidTts.initialize()
        val neuralModel = modelManager.resolvedModel(ModelKind.TTS, settings.ttsModelId)
        if (neuralModel != null) {
            val engine = obtainNeural(neuralModel.id) ?: OfflineNeuralTts.create(neuralModel)
            if (engine != null) {
                neural = engine
                neuralKey = neuralModel.id
                val spoken = withContext(Dispatchers.IO) {
                    runCatching { engine.speak(text, settings.speed) }.getOrDefault(false)
                }
                if (spoken) {
                    _state.value = SynthesisState(
                        isSpeaking = false,
                        engineLabel = engine.description,
                        lastSpoken = text,
                    )
                    loggingEngine.log(com.cyron.LoggingEngine.LogCategory.VOICE, "Neural voice reply: $text")
                    return true
                }
            }
        }

        val started = androidTts.speak(text, settings)
        _state.value = _state.value.copy(
            isSpeaking = false,
            engineLabel = if (androidTts.ready.value) "Android TTS" else "No offline voice installed",
            lastSpoken = if (started) text else _state.value.lastSpoken,
            error = if (started) null else "Install an offline Android TTS voice for ${settings.language.label}.",
        )
        if (started) {
            loggingEngine.log(com.cyron.LoggingEngine.LogCategory.VOICE, "Spoke reply: $text")
        }
        return started
    }

    fun samplePhrase(assistantName: String, language: AppLanguage): String =
        androidTts.samplePhrase(assistantName, language)

    fun stop() {
        androidTts.stop()
        _state.value = _state.value.copy(isSpeaking = false)
    }

    fun shutdown() {
        androidTts.shutdown()
        neural?.close()
        neural = null
        neuralKey = null
    }

    private fun obtainNeural(modelId: String): OfflineNeuralTts? {
        if (neural != null && neuralKey == modelId) return neural
        neural?.close()
        neural = null
        neuralKey = null
        return null
    }
}
