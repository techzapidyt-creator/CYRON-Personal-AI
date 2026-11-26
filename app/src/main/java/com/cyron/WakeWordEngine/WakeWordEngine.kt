package com.cyron.WakeWordEngine

import android.content.Context
import android.os.SystemClock
import com.cyron.CyronCore.AppSettings
import com.cyron.CyronCore.AudioSignal
import com.cyron.CyronCore.CyronConstants
import com.cyron.CyronCore.ModelKind
import com.cyron.CyronCore.ModelManager
import com.cyron.CyronCore.PcmRecorder
import com.cyron.LoggingEngine.LogCategory
import com.cyron.LoggingEngine.LoggingEngine
import com.cyron.SpeechRecognitionEngine.SpeechRecognitionEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class WakeWordBackend(val label: String) {
    KEYWORD_SPOTTER("Sherpa-ONNX keyword spotter"),
    SPEECH_MATCH("On-device speech match"),
    UNAVAILABLE("No wake-word model"),
}

data class WakeWordEvent(
    val wakeWord: String,
    val backend: WakeWordBackend,
    val confidence: Float,
    val at: Long = System.currentTimeMillis(),
)

data class WakeWordState(
    val armed: Boolean = false,
    val backend: WakeWordBackend = WakeWordBackend.UNAVAILABLE,
    val wakeWord: String = CyronConstants.DEFAULT_WAKE_WORD,
    val sensitivity: Float = CyronConstants.DEFAULT_WAKE_WORD_SENSITIVITY,
    val detections: Int = 0,
    val rejectedActivations: Int = 0,
    val lastDetectionAt: Long = 0L,
    val lastScore: Float = 0f,
    val energy: Float = 0f,
    val message: String = "Wake word idle",
    val error: String? = null,
)

/**
 * CYRON Wake Word Center engine.
 *
 * Uses the user's customizable wake word from Settings and supports two
 * backends: a streaming Sherpa-ONNX keyword spotter (when a KWS model is
 * imported) and an on-device speech-match fallback that transcribes short
 * bursts and fuzzy-matches the wake word. A false-activation filter with
 * cooldown and confidence thresholds prevents repeat triggers.
 */
class WakeWordEngine(
    private val appContext: Context,
    private val modelManager: ModelManager,
    private val recognitionEngine: SpeechRecognitionEngine,
    private val loggingEngine: LoggingEngine,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val filter = FalseActivationFilter()

    private val _state = MutableStateFlow(WakeWordState())
    val state: StateFlow<WakeWordState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<WakeWordEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<WakeWordEvent> = _events.asSharedFlow()

    private var listenerJob: Job? = null

    fun start(settings: AppSettings) {
        if (!settings.wakeWordEnabled) {
            stop(message = "Wake word is switched off")
            return
        }
        if (listenerJob?.isActive == true) return
        _state.value = WakeWordState(
            armed = true,
            wakeWord = settings.wakeWord,
            sensitivity = settings.wakeWordSensitivity,
            message = "Arming ${settings.wakeWord}…",
        )
        listenerJob = scope.launch {
            listen(settings)
        }
    }

    fun stop(message: String = "Wake word paused") {
        listenerJob?.cancel()
        listenerJob = null
        _state.update { it.copy(armed = false, energy = 0f, message = message) }
    }

    fun restart(settings: AppSettings) {
        stop(message = "Restarting…")
        start(settings)
    }

    fun release() {
        stop(message = "Released")
        scope.cancel()
    }

    fun resetStats() {
        filter.reset()
        _state.update { it.copy(detections = 0, rejectedActivations = 0, lastScore = 0f) }
    }

    private suspend fun listen(settings: AppSettings) {
        val kwsAvailable = modelManager.resolvedModel(ModelKind.KEYWORD_SPOTTER, settings.kwsModelId) != null
        val asrAvailable = modelManager.resolvedModel(ModelKind.ASR, settings.asrModelId) != null

        when {
            kwsAvailable -> {
                _state.update { it.copy(backend = WakeWordBackend.KEYWORD_SPOTTER) }
                if (!runKeywordSpotter(settings)) {
                    if (asrAvailable) runSpeechMatch(settings) else reportNoModel()
                }
            }

            asrAvailable -> {
                _state.update { it.copy(backend = WakeWordBackend.SPEECH_MATCH) }
                runSpeechMatch(settings)
            }

            else -> reportNoModel()
        }
    }

    private fun reportNoModel() {
        _state.update {
            it.copy(
                armed = false,
                backend = WakeWordBackend.UNAVAILABLE,
                message = "Import a keyword-spotting or ASR model",
                error = "Model Manager → import a KWS model (best) or an ASR model to arm the wake word.",
            )
        }
    }

    private suspend fun runKeywordSpotter(settings: AppSettings): Boolean = withContext(Dispatchers.IO) {
        val model = modelManager.resolvedModel(ModelKind.KEYWORD_SPOTTER, settings.kwsModelId)
            ?: return@withContext false
        val keywordsFile = WakeWordMatcher.ensureKeywordsFile(
            cacheDir = appContext.cacheDir,
            model = model,
            wakeWord = settings.wakeWord,
        ) ?: return@withContext false

        val spotter = SherpaKeywordSpotter.create(
            model = model,
            keywordsFile = keywordsFile,
            threshold = settings.wakeWordThreshold,
        ) ?: return@withContext false

        val recorder = PcmRecorder(CyronConstants.SAMPLE_RATE)
        if (!recorder.start()) {
            spotter.close()
            _state.update {
                it.copy(
                    armed = false,
                    message = "Microphone unavailable",
                    error = "Grant microphone permission to arm the wake word.",
                )
            }
            return@withContext false
        }

        val stream = spotter.createStream()
        _state.update {
            it.copy(
                armed = true,
                backend = WakeWordBackend.KEYWORD_SPOTTER,
                message = "Listening for “${settings.wakeWord}” · ${spotter.description}",
                error = null,
            )
        }

        val chunk = FloatArray(CyronConstants.SAMPLE_RATE / 10)
        var lastUiUpdate = 0L
        try {
            while (currentCoroutineContext().isActive) {
                val read = recorder.read(chunk)
                if (read <= 0) break
                val frame = chunk.copyOf(read)
                spotter.accept(stream, frame, CyronConstants.SAMPLE_RATE)
                spotter.decode(stream)

                val keyword = spotter.detectedKeyword(stream)
                if (keyword != null) {
                    val confidence = 0.9f + settings.wakeWordSensitivity * 0.1f
                    val now = SystemClock.elapsedRealtime()
                    if (filter.shouldAccept(confidence, MIN_KEYWORD_CONFIDENCE, settings.wakeWordCooldownMs, now)) {
                        emitDetection(keyword, WakeWordBackend.KEYWORD_SPOTTER, confidence)
                    } else {
                        _state.update { it.copy(rejectedActivations = filter.rejections) }
                    }
                    spotter.reset(stream)
                }

                val now = SystemClock.elapsedRealtime()
                if (now - lastUiUpdate > 150L) {
                    val energy = AudioSignal.rms(frame)
                    lastUiUpdate = now
                    _state.update { it.copy(energy = energy) }
                }
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } finally {
            recorder.stop()
            spotter.releaseStream(stream)
            spotter.close()
        }
        return@withContext true
    }

    private suspend fun runSpeechMatch(settings: AppSettings) {
        _state.update {
            it.copy(
                armed = true,
                backend = WakeWordBackend.SPEECH_MATCH,
                message = "Listening for “${settings.wakeWord}” · on-device speech match",
                error = null,
            )
        }

        while (currentCoroutineContext().isActive) {
            val onset = awaitSpeechOnset()
            if (!onset) {
                delay(250)
                continue
            }
            val outcome = recognitionEngine.listenOnce(
                settings = settings,
                timeoutMs = 5_000,
                silenceMs = 700,
            )
            if (outcome == null) {
                delay(300)
                continue
            }
            val confidence = WakeWordMatcher.confidence(outcome.text, settings.wakeWord)
            val now = SystemClock.elapsedRealtime()
            if (confidence > 0f &&
                filter.shouldAccept(confidence, MIN_SPEECH_CONFIDENCE, settings.wakeWordCooldownMs, now)
            ) {
                emitDetection(settings.wakeWord, WakeWordBackend.SPEECH_MATCH, confidence)
            } else {
                _state.update { it.copy(rejectedActivations = filter.rejections, lastScore = confidence) }
            }
            delay(200)
        }
    }

    private suspend fun awaitSpeechOnset(): Boolean = withContext(Dispatchers.IO) {
        val recorder = PcmRecorder(CyronConstants.SAMPLE_RATE)
        if (!recorder.start()) {
            _state.update {
                it.copy(
                    armed = false,
                    message = "Microphone unavailable",
                    error = "Grant microphone permission to arm the wake word.",
                )
            }
            return@withContext false
        }
        val chunk = FloatArray(CyronConstants.SAMPLE_RATE / 10)
        var speechFrames = 0
        var elapsedMs = 0L
        var lastUiUpdate = 0L
        try {
            while (elapsedMs < 30_000L && currentCoroutineContext().isActive) {
                val read = recorder.read(chunk)
                if (read <= 0) break
                elapsedMs += read * 1_000L / CyronConstants.SAMPLE_RATE
                val level = AudioSignal.rms(chunk, 0, read)
                val now = SystemClock.elapsedRealtime()
                if (now - lastUiUpdate > 150L) {
                    lastUiUpdate = now
                    _state.update { it.copy(energy = level) }
                }
                if (level > ONSET_LEVEL) {
                    speechFrames++
                    if (speechFrames >= 2) return@withContext true
                } else {
                    speechFrames = 0
                }
            }
            false
        } finally {
            recorder.stop()
        }
    }

    private suspend fun emitDetection(
        wakeWord: String,
        backend: WakeWordBackend,
        confidence: Float,
    ) {
        _state.update {
            it.copy(
                detections = it.detections + 1,
                rejectedActivations = filter.rejections,
                lastDetectionAt = System.currentTimeMillis(),
                lastScore = confidence,
                message = "Wake word detected",
                error = null,
            )
        }
        loggingEngine.log(
            LogCategory.VOICE,
            "Wake word “${wakeWord.ifBlank { state.value.wakeWord }}” detected via ${backend.label}",
        )
        _events.emit(WakeWordEvent(wakeWord = wakeWord, backend = backend, confidence = confidence))
    }

    private companion object {
        const val ONSET_LEVEL = 0.02f
        const val MIN_KEYWORD_CONFIDENCE = 0.5f
        const val MIN_SPEECH_CONFIDENCE = 0.4f
    }
}
