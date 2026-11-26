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
)

/** Voice offered in the TTS Voice Studio. */
data class VoiceOption(
    val id: String,
    val label: String,
    val localeLabel: String,
    val isHindi: Boolean,
) {
    val isOffline: Boolean get() = true
}
