package com.cyron.CyronCore

/** Languages the owner can switch between for speech + UI copy. */
enum class AppLanguage(val storageKey: String, val label: String, val speechTag: String) {
    ENGLISH("ENGLISH", "English", "en-IN"),
    HINDI("HINDI", "Hindi", "hi-IN"),
    HINGLISH("HINGLISH", "Hinglish", "en-IN");

    companion object {
        fun fromStorage(value: String?): AppLanguage =
            entries.firstOrNull { it.storageKey == value } ?: ENGLISH
    }
}

/** Owner-controlled configuration, persisted with DataStore. */
data class AppSettings(
    val assistantName: String = CyronConstants.DEFAULT_ASSISTANT_NAME,
    val wakeWord: String = CyronConstants.DEFAULT_WAKE_WORD,
    val voiceName: String = "",
    val pitch: Float = CyronConstants.DEFAULT_PITCH,
    val speed: Float = CyronConstants.DEFAULT_SPEED,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val sessionTimeoutSeconds: Int = CyronConstants.DEFAULT_SESSION_TIMEOUT_SECONDS,
    val onboardingCompleted: Boolean = false,

    // Step 2 — always-on voice pipeline
    val wakeWordEnabled: Boolean = true,
    val wakeWordSensitivity: Float = CyronConstants.DEFAULT_WAKE_WORD_SENSITIVITY,
    val wakeWordCooldownMs: Int = CyronConstants.DEFAULT_WAKE_WORD_COOLDOWN_MS,
    val micAutoStart: Boolean = true,

    // Step 2 — voice identity
    val speakerThreshold: Float = CyronConstants.DEFAULT_SPEAKER_THRESHOLD,
    val voiceProfileEnrolled: Boolean = false,
    val voiceSampleCount: Int = 0,

    // Step 2 — owner-assigned offline models (empty = not assigned)
    val asrModelId: String = "",
    val kwsModelId: String = "",
    val ttsModelId: String = "",
    val speakerModelId: String = "",

    // Step 4 — local llama.cpp intelligence
    val llmModelId: String = "",
    val llmContextSize: Int = 2048,
    val llmTemperature: Float = 0.7f,
    val llmTopP: Float = 0.95f,
    val llmTopK: Int = 40,
    val llmPersona: String = "jarvis",
    val llmIdleTimeoutSeconds: Int = 180,
) {
    /** Sherpa keyword-spotter threshold derived from the 0..1 sensitivity slider. */
    val wakeWordThreshold: Float
        get() = (0.45f - (wakeWordSensitivity.coerceIn(0f, 1f) * 0.35f)).coerceIn(0.05f, 0.6f)
}

/** Voice offered in the TTS Voice Studio. */
data class VoiceOption(
    val id: String,
    val label: String,
    val localeLabel: String,
    val isHindi: Boolean,
) {
    val isOffline: Boolean get() = true
}
