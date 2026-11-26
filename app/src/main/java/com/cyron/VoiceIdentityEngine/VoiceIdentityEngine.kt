package com.cyron.VoiceIdentityEngine

import com.cyron.CyronCore.AppSettings
import com.cyron.CyronCore.CyronConstants
import com.cyron.CyronCore.ImportedModel
import com.cyron.CyronCore.ModelKind
import com.cyron.CyronCore.ModelManager
import com.cyron.CyronCore.PcmRecorder
import com.cyron.CyronCore.SettingsRepository
import com.cyron.LoggingEngine.LogCategory
import com.cyron.LoggingEngine.LoggingEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/** Outcome of comparing a live utterance with the enrolled owner profile. */
sealed interface VoiceVerification {
    data class Verified(val similarity: Float) : VoiceVerification
    data class Rejected(val similarity: Float, val reason: String) : VoiceVerification
    data class Uncertain(val similarity: Float, val reason: String) : VoiceVerification
    data object NoProfile : VoiceVerification
    data class Unavailable(val reason: String) : VoiceVerification
}

data class EnrollmentState(
    val sampleCount: Int = 0,
    val required: Int = CyronConstants.MIN_VOICE_SAMPLES,
    val isRecording: Boolean = false,
    val isEnrolling: Boolean = false,
    val message: String = "",
    val error: String? = null,
    val lastLiveness: LivenessResult? = null,
)

/**
 * Owner voice identity: enrolment of 3–5 samples, encrypted embedding storage,
 * cosine-similarity verification, liveness screening and a biometric fallback
 * whenever the match is ambiguous.
 */
class VoiceIdentityEngine(
    private val modelManager: ModelManager,
    private val profileStore: VoiceProfileStore,
    private val settingsRepository: SettingsRepository,
    private val loggingEngine: LoggingEngine,
) {

    private val _enrollment = MutableStateFlow(EnrollmentState())
    val enrollment: StateFlow<EnrollmentState> = _enrollment.asStateFlow()

    private val collected = mutableListOf<FloatArray>()
    private var encoder: SpeakerEncoder? = null
    private var encoderKey: String? = null

    fun hasProfile(): Boolean = profileStore.hasProfile()

    fun profile(): VoiceProfile? = profileStore.load()

    fun reset() {
        collected.clear()
        profileStore.clear()
        _enrollment.value = EnrollmentState(message = "Voice profile deleted")
        loggingEngine.log(LogCategory.SECURITY, "Voice profile deleted")
    }

    /** Records one fixed-length enrolment sample from the microphone. */
    suspend fun recordSample(settings: AppSettings): LivenessResult? = withContext(Dispatchers.IO) {
        val speaker = resolveEncoder(settings)
        if (speaker == null) {
            _enrollment.value = _enrollment.value.copy(
                error = "Import a speaker-embedding model (for example 3D-Speaker) in Model Manager first.",
                message = "Speaker model missing",
            )
            return@withContext null
        }

        _enrollment.value = _enrollment.value.copy(
            isRecording = true,
            error = null,
            message = "Recording ${CyronConstants.VOICE_SAMPLE_SECONDS}s sample…",
        )

        val recorder = PcmRecorder(CyronConstants.SAMPLE_RATE)
        if (!recorder.start()) {
            _enrollment.value = _enrollment.value.copy(
                isRecording = false,
                error = "Microphone unavailable. Grant microphone permission.",
                message = "Recording failed",
            )
            return@withContext null
        }

        val target = CyronConstants.SAMPLE_RATE * CyronConstants.VOICE_SAMPLE_SECONDS
        val buffer = FloatArray(target)
        val chunk = FloatArray(CyronConstants.SAMPLE_RATE / 10)
        var filled = 0
        try {
            while (filled < target) {
                val read = recorder.read(chunk)
                if (read <= 0) break
                val copy = minOf(read, target - filled)
                System.arraycopy(chunk, 0, buffer, filled, copy)
                filled += copy
            }
        } finally {
            recorder.stop()
        }

        if (filled < CyronConstants.SAMPLE_RATE / 2) {
            _enrollment.value = _enrollment.value.copy(
                isRecording = false,
                error = "Sample too short. Hold the phone closer and speak clearly.",
                message = "Sample rejected",
            )
            return@withContext null
        }

        val audio = buffer.copyOf(filled)
        val liveness = LivenessDetector.inspect(audio, CyronConstants.SAMPLE_RATE)
        if (!liveness.passed) {
            _enrollment.value = _enrollment.value.copy(
                isRecording = false,
                lastLiveness = liveness,
                error = "Sample rejected: ${liveness.notes.first()}",
                message = "Try again in a quieter room",
            )
            return@withContext null
        }

        val embedding = speaker.embed(audio, CyronConstants.SAMPLE_RATE)
        if (embedding == null) {
            _enrollment.value = _enrollment.value.copy(
                isRecording = false,
                lastLiveness = liveness,
                error = "Could not extract a voice fingerprint from that sample.",
                message = "Embedding failed",
            )
            return@withContext null
        }

        collected += embedding
        val count = collected.size.coerceAtMost(CyronConstants.MAX_VOICE_SAMPLES)
        _enrollment.value = _enrollment.value.copy(
            isRecording = false,
            sampleCount = count,
            lastLiveness = liveness,
            message = "Sample $count of ${CyronConstants.MIN_VOICE_SAMPLES} captured",
            error = null,
        )
        loggingEngine.log(LogCategory.SECURITY, "Voice enrolment sample $count captured")
        liveness
    }

    /** Persists the encrypted profile once enough samples exist. */
    suspend fun completeEnrollment(settings: AppSettings): Boolean = withContext(Dispatchers.IO) {
        if (collected.size < CyronConstants.MIN_VOICE_SAMPLES) {
            _enrollment.value = _enrollment.value.copy(
                error = "Record at least ${CyronConstants.MIN_VOICE_SAMPLES} samples (${collected.size} so far).",
                message = "Not enough samples",
            )
            return@withContext false
        }
        _enrollment.value = _enrollment.value.copy(isEnrolling = true, message = "Encrypting voice profile…")
        val dimension = collected.first().size
        val profile = profileStore.save(
            embeddings = collected.toList(),
            dimension = dimension,
            threshold = settings.speakerThreshold,
        )
        _enrollment.value = _enrollment.value.copy(isEnrolling = false)
        if (profile == null) {
            _enrollment.value = _enrollment.value.copy(
                error = "Voice profile could not be encrypted.",
                message = "Enrolment failed",
            )
            return@withContext false
        }
        settingsRepository.setVoiceProfile(enrolled = true, sampleCount = profile.sampleCount)
        loggingEngine.log(
            LogCategory.SECURITY,
            "Voice profile enrolled with ${profile.sampleCount} encrypted embeddings",
        )
        _enrollment.value = EnrollmentState(
            sampleCount = profile.sampleCount,
            required = CyronConstants.MIN_VOICE_SAMPLES,
            message = "Voice profile ready (${profile.sampleCount} samples)",
        )
        true
    }

    fun resetEnrollmentDraft() {
        collected.clear()
        _enrollment.value = EnrollmentState(message = "Ready to record")
    }

    /** Verifies a captured utterance against the enrolled owner profile. */
    fun verify(audio: FloatArray, settings: AppSettings): VoiceVerification {
        val profile = profileStore.load()
            ?: return VoiceVerification.NoProfile

        val liveness = LivenessDetector.inspect(audio, CyronConstants.SAMPLE_RATE)
        if (!liveness.passed) {
            loggingEngine.log(LogCategory.SECURITY, "Voice verification blocked: ${liveness.notes.first()}")
            return VoiceVerification.Rejected(
                similarity = 0f,
                reason = "Liveness check failed: ${liveness.notes.first()}",
            )
        }

        val speaker = resolveEncoder(settings)
            ?: return VoiceVerification.Unavailable("No speaker-embedding model imported")

        val embedding = speaker.embed(audio, CyronConstants.SAMPLE_RATE)
            ?: return VoiceVerification.Unavailable("Could not extract a voice fingerprint")

        val similarity = profile.embeddings.maxOfOrNull { enrolled ->
            SpeakerEncoder.cosine(embedding, enrolled)
        } ?: 0f

        val threshold = settings.speakerThreshold
        val verdict = when {
            similarity >= threshold -> VoiceVerification.Verified(similarity)
            similarity >= threshold - UNCERTAIN_MARGIN -> VoiceVerification.Uncertain(
                similarity = similarity,
                reason = "Close match — confirm with biometrics",
            )
            else -> VoiceVerification.Rejected(
                similarity = similarity,
                reason = "Unknown speaker (${"%.2f".format(similarity)} < ${"%.2f".format(threshold)})",
            )
        }

        val summary = when (verdict) {
            is VoiceVerification.Verified -> "verified (${"%.2f".format(similarity)})"
            is VoiceVerification.Uncertain -> "uncertain (${"%.2f".format(similarity)})"
            is VoiceVerification.Rejected -> "rejected (${"%.2f".format(similarity)})"
            else -> "unavailable"
        }
        loggingEngine.log(LogCategory.SECURITY, "Voice identity $summary")
        return verdict
    }

    private fun resolveEncoder(settings: AppSettings): SpeakerEncoder? {
        val model: ImportedModel = modelManager.resolvedModel(ModelKind.SPEAKER, settings.speakerModelId)
            ?: return null
        if (encoder != null && encoderKey == model.id) return encoder
        encoder?.close()
        encoder = SpeakerEncoder.create(model)
        encoderKey = model.id
        return encoder
    }

    fun release() {
        encoder?.close()
        encoder = null
        encoderKey = null
    }

    private companion object {
        const val UNCERTAIN_MARGIN = 0.08f
    }
}

/** Records a short enrolment prompt with a live level meter for the UI. */
class VoiceSampleRecorder(private val sampleRate: Int = CyronConstants.SAMPLE_RATE) {

    suspend fun record(
        durationMs: Int = CyronConstants.VOICE_SAMPLE_SECONDS * 1_000,
        onProgress: (Float) -> Unit = {},
    ): FloatArray? = withContext(Dispatchers.IO) {
        val recorder = PcmRecorder(sampleRate)
        if (!recorder.start()) return@withContext null
        val target = sampleRate * durationMs / 1_000
        val buffer = FloatArray(target)
        val chunk = FloatArray(sampleRate / 20)
        var filled = 0
        try {
            while (filled < target) {
                val read = recorder.read(chunk)
                if (read <= 0) break
                val copy = minOf(read, target - filled)
                System.arraycopy(chunk, 0, buffer, filled, copy)
                filled += copy
                onProgress(filled.toFloat() / target)
            }
        } finally {
            recorder.stop()
        }
        if (filled < sampleRate / 2) null else buffer.copyOf(filled)
    }

    suspend fun countdown(seconds: Int = 3, onTick: (Int) -> Unit = {}) {
        for (tick in seconds downTo 1) {
            onTick(tick)
            delay(1_000)
        }
    }
}
