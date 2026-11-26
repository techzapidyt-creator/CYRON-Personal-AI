package com.cyron.UserInterface.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyron.CyronCore.AppSettings
import com.cyron.CyronCore.CyronConstants
import com.cyron.CyronCore.CyronContainer
import com.cyron.CyronCore.ModelKind
import com.cyron.VoiceIdentityEngine.VoiceSampleRecorder
import com.cyron.VoiceIdentityEngine.VoiceVerification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class VoiceIdentityUiState(
    val hasProfile: Boolean = false,
    val sampleCount: Int = 0,
    val requiredSamples: Int = CyronConstants.MIN_VOICE_SAMPLES,
    val threshold: Float = CyronConstants.DEFAULT_SPEAKER_THRESHOLD,
    val isRecording: Boolean = false,
    val isEnrolling: Boolean = false,
    val modelReady: Boolean = false,
    val message: String = "Record 3 to 5 samples to enrol your voice",
    val error: String? = null,
    val livenessNotes: List<String> = emptyList(),
    val lastVerdict: String = "",
    val lastSimilarity: Float? = null,
    val lastVerifiedAt: Long = 0L,
)

class VoiceIdentityViewModel(private val container: CyronContainer) : ViewModel() {

    private val identity = container.voiceIdentityEngine
    private val _state = MutableStateFlow(VoiceIdentityUiState())
    val state: StateFlow<VoiceIdentityUiState> = _state.asStateFlow()

    private var settings = AppSettings()

    init {
        viewModelScope.launch {
            container.settingsRepository.settings.collect { updated ->
                settings = updated
                _state.update {
                    it.copy(
                        hasProfile = updated.voiceProfileEnrolled && identity.hasProfile(),
                        sampleCount = maxOf(it.sampleCount, updated.voiceSampleCount),
                        threshold = updated.speakerThreshold,
                        modelReady = container.modelManager
                            .resolvedModel(ModelKind.SPEAKER, updated.speakerModelId) != null,
                    )
                }
            }
        }
        viewModelScope.launch {
            identity.enrollment.collect { enrollment ->
                _state.update {
                    it.copy(
                        sampleCount = maxOf(it.sampleCount, enrollment.sampleCount),
                        isRecording = enrollment.isRecording,
                        isEnrolling = enrollment.isEnrolling,
                        message = enrollment.message.ifBlank { it.message },
                        error = enrollment.error,
                        livenessNotes = enrollment.lastLiveness?.notes.orEmpty(),
                    )
                }
            }
        }
    }

    fun recordSample() {
        viewModelScope.launch {
            _state.update { it.copy(error = null, lastVerdict = "") }
            identity.recordSample(settings)
        }
    }

    fun completeEnrollment() {
        viewModelScope.launch {
            identity.completeEnrollment(settings)
            _state.update { it.copy(hasProfile = identity.hasProfile()) }
            identity.resetEnrollmentDraft()
        }
    }

    fun setThreshold(value: Float) {
        viewModelScope.launch { container.settingsRepository.setSpeakerThreshold(value) }
    }

    fun resetProfile() {
        identity.reset()
        viewModelScope.launch {
            container.settingsRepository.setVoiceProfile(enrolled = false, sampleCount = 0)
            _state.update {
                it.copy(
                    hasProfile = false,
                    sampleCount = 0,
                    lastVerdict = "",
                    lastSimilarity = null,
                    message = "Voice profile deleted",
                )
            }
        }
    }

    fun verifyTest() {
        viewModelScope.launch {
            if (!identity.hasProfile()) {
                _state.update { it.copy(error = "Enrol your voice first", lastVerdict = "") }
                return@launch
            }
            _state.update { it.copy(isRecording = true, message = "Speak for 3 seconds…", error = null) }
            val audio = VoiceSampleRecorder().record(CyronConstants.VOICE_SAMPLE_SECONDS * 1_000)
            if (audio == null) {
                _state.update { it.copy(isRecording = false, error = "Microphone unavailable") }
                return@launch
            }
            val verdict = identity.verify(audio, settings)
            val (label, similarity) = when (verdict) {
                is VoiceVerification.Verified -> "OWNER VERIFIED" to verdict.similarity
                is VoiceVerification.Rejected -> "UNKNOWN SPEAKER" to verdict.similarity
                is VoiceVerification.Uncertain -> "UNCERTAIN · BIOMETRIC FALLBACK" to verdict.similarity
                is VoiceVerification.Unavailable -> "UNAVAILABLE" to null
                VoiceVerification.NoProfile -> "NO PROFILE" to null
            }
            _state.update {
                it.copy(
                    isRecording = false,
                    message = "Verification complete",
                    lastVerdict = label,
                    lastSimilarity = similarity,
                    error = when (verdict) {
                        is VoiceVerification.Rejected -> verdict.reason
                        is VoiceVerification.Uncertain -> verdict.reason
                        is VoiceVerification.Unavailable -> verdict.reason
                        else -> null
                    },
                )
            }
        }
    }
}
