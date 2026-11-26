package com.cyron.SpeechRecognitionEngine

import com.cyron.CyronCore.AppSettings
import com.cyron.CyronCore.AudioSignal
import com.cyron.CyronCore.CyronConstants
import com.cyron.CyronCore.ModelKind
import com.cyron.CyronCore.ModelManager
import com.cyron.CyronCore.PcmRecorder
import com.cyron.LoggingEngine.LogCategory
import com.cyron.LoggingEngine.LoggingEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/** Everything the UI needs to explain what the recognizer is doing. */
data class SpeechRecognitionState(
    val isListening: Boolean = false,
    val modelReady: Boolean = false,
    val engineLabel: String = "",
    val statusMessage: String = "",
    val lastTranscript: String = "",
    val lastDurationMs: Long = 0L,
    val lastError: String? = null,
)

data class RecognitionOutcome(
    val text: String,
    val audio: FloatArray,
    val durationMs: Long,
    val engineLabel: String,
) {
    override fun equals(other: Any?): Boolean =
        other is RecognitionOutcome && other.text == text && other.durationMs == durationMs

    override fun hashCode(): Int = text.hashCode() * 31 + durationMs.hashCode()
}

/**
 * 100% offline listen-once recognizer: captures microphone audio, detects the
 * end of speech with an energy-based endpoint, and transcribes the utterance
 * with the owner's imported Sherpa-ONNX ASR model.
 */
class SpeechRecognitionEngine(
    private val modelManager: ModelManager,
    private val loggingEngine: LoggingEngine,
) {

    private val _state = MutableStateFlow(SpeechRecognitionState())
    val state: StateFlow<SpeechRecognitionState> = _state.asStateFlow()

    @Volatile
    private var cancelled = false

    private var cachedKey: String? = null
    private var cachedEngine: OfflineAsrEngine? = null

    fun isModelAvailable(settings: AppSettings): Boolean =
        modelManager.resolvedModel(ModelKind.ASR, settings.asrModelId) != null

    fun cancel() {
        cancelled = true
    }

    @Suppress("MissingPermission")
    suspend fun listenOnce(
        settings: AppSettings,
        timeoutMs: Int = 12_000,
        silenceMs: Int = 1_100,
    ): RecognitionOutcome? = withContext(Dispatchers.IO) {
        cancelled = false
        val model = modelManager.resolvedModel(ModelKind.ASR, settings.asrModelId)
        if (model == null) {
            _state.value = _state.value.copy(
                isListening = false,
                modelReady = false,
                lastError = "No speech-recognition model imported yet. Open Model Manager to import one.",
                statusMessage = "Waiting for an offline ASR model",
            )
            return@withContext null
        }

        val engine = obtainEngine(model, settings)
        if (engine == null) {
            _state.value = _state.value.copy(
                isListening = false,
                modelReady = false,
                lastError = "The imported model could not be loaded. Check the model files in Model Manager.",
                statusMessage = "Model failed to load",
            )
            return@withContext null
        }

        _state.value = _state.value.copy(
            isListening = true,
            modelReady = true,
            engineLabel = engine.description,
            statusMessage = "Listening on device…",
            lastError = null,
        )

        val recorder = PcmRecorder(CyronConstants.SAMPLE_RATE)
        if (!recorder.start()) {
            _state.value = _state.value.copy(
                isListening = false,
                lastError = "Microphone is unavailable. Grant microphone permission and try again.",
                statusMessage = "Microphone unavailable",
            )
            return@withContext null
        }

        val buffer = FloatBuffer(CyronConstants.SAMPLE_RATE * 14)
        val chunk = FloatArray(CyronConstants.SAMPLE_RATE / 10)
        var totalMs = 0
        var trailingSilenceMs = 0
        var speechDetected = false

        try {
            while (totalMs < timeoutMs && !cancelled) {
                val read = recorder.read(chunk)
                if (read <= 0) break
                buffer.append(chunk, read)
                val frameMs = read * 1_000 / CyronConstants.SAMPLE_RATE
                totalMs += frameMs
                val level = AudioSignal.rms(chunk, 0, read)
                if (level > SPEECH_LEVEL) {
                    speechDetected = true
                    trailingSilenceMs = 0
                } else if (speechDetected) {
                    trailingSilenceMs += frameMs
                }
                if (speechDetected && trailingSilenceMs >= silenceMs) break
            }
        } finally {
            recorder.stop()
        }

        val audio = buffer.toArray()
        _state.value = _state.value.copy(
            isListening = false,
            statusMessage = "Recognising offline…",
        )

        if (audio.size < CyronConstants.SAMPLE_RATE / 4) {
            _state.value = _state.value.copy(
                statusMessage = "No speech captured",
                lastError = "I didn't hear anything. Tap the orb and speak again.",
            )
            return@withContext null
        }

        val text = runCatching {
            engine.transcribe(audio, CyronConstants.SAMPLE_RATE)
        }.onFailure { error ->
            _state.value = _state.value.copy(
                lastError = error.message ?: "Recognition failed",
                statusMessage = "Recognition failed",
            )
        }.getOrDefault("")

        val duration = audio.size * 1_000L / CyronConstants.SAMPLE_RATE
        _state.value = _state.value.copy(
            lastTranscript = text,
            lastDurationMs = duration,
            statusMessage = if (text.isBlank()) "Nothing recognised" else "Recognised on device",
            lastError = if (text.isBlank()) "No words were recognised. Try speaking a little closer." else null,
        )
        if (text.isNotBlank()) {
            loggingEngine.log(LogCategory.VOICE, "Offline transcript (${engine.description}): $text")
        }
        RecognitionOutcome(text = text, audio = audio, durationMs = duration, engineLabel = engine.description)
    }

    private fun obtainEngine(
        model: com.cyron.CyronCore.ImportedModel,
        settings: AppSettings,
    ): OfflineAsrEngine? {
        val key = "${model.id}:${settings.language.storageKey}"
        cachedEngine?.let { engine ->
            if (cachedKey == key) return engine
        }
        cachedEngine?.close()
        cachedEngine = null
        cachedKey = null
        val created = OfflineAsrEngine.create(model, settings.language) ?: return null
        cachedEngine = created
        cachedKey = key
        loggingEngine.log(LogCategory.VOICE, "Loaded ASR model ${model.displayName}")
        return created
    }

    fun release() {
        cachedEngine?.close()
        cachedEngine = null
        cachedKey = null
    }

    /** Minimal growable float buffer to avoid boxing 160k samples per utterance. */
    private class FloatBuffer(initialCapacity: Int) {
        private var data = FloatArray(initialCapacity.coerceAtLeast(1024))
        private var size = 0

        fun append(source: FloatArray, length: Int) {
            if (size + length > data.size) {
                var capacity = data.size
                while (capacity < size + length) capacity *= 2
                data = data.copyOf(capacity)
            }
            System.arraycopy(source, 0, data, size, length)
            size += length
        }

        fun toArray(): FloatArray = data.copyOf(size)
    }

    private companion object {
        const val SPEECH_LEVEL = 0.012f
    }
}
