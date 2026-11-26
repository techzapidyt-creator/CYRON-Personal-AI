package com.cyron.CyronCore

import java.util.Locale

/** Navigation target or system action requested by a spoken command. */
enum class VoiceAction {
    NONE,
    OPEN_MODELS,
    OPEN_WAKE_WORD,
    OPEN_VOICE_IDENTITY,
    OPEN_VOICE_ASSISTANT,
    OPEN_SETTINGS,
    OPEN_PRIVACY,
    OPEN_SECURITY,
    STOP_LISTENING,
}

data class VoiceCommandResult(
    val action: VoiceAction,
    val spokenReply: String,
    val handled: Boolean,
)

/**
 * Tiny, 100% on-device command router for the assistant. It recognises English
 * and common Hindi/Hinglish phrasings for CYRON's own centers, so the assistant
 * is useful before any language model is imported.
 */
object VoiceCommandRouter {

    fun route(
        transcript: String,
        settings: AppSettings,
        batteryPercent: Int = -1,
    ): VoiceCommandResult {
        val text = transcript.lowercase(Locale.US).trim()
        if (text.isEmpty()) {
            return VoiceCommandResult(VoiceAction.NONE, helpText(settings), false)
        }

        fun contains(vararg needles: String): Boolean = needles.any { text.contains(it) }

        return when {
            contains("model", "मॉडल") -> VoiceCommandResult(
                VoiceAction.OPEN_MODELS,
                "Opening the Model Manager.",
                true,
            )

            contains("wake word", "hotword", "hot word", "wake-word") -> VoiceCommandResult(
                VoiceAction.OPEN_WAKE_WORD,
                "Opening the Wake Word Center.",
                true,
            )

            contains("voice id", "voice identity", "verify me", "speaker") -> VoiceCommandResult(
                VoiceAction.OPEN_VOICE_IDENTITY,
                "Opening Voice Identity.",
                true,
            )

            contains("assistant center", "voice center", "speech center") -> VoiceCommandResult(
                VoiceAction.OPEN_VOICE_ASSISTANT,
                "Opening the Voice Assistant Center.",
                true,
            )

            contains("privacy", "firewall", "network") -> VoiceCommandResult(
                VoiceAction.OPEN_PRIVACY,
                "Opening Privacy and Firewall.",
                true,
            )

            contains("security", "biometric", "fingerprint") -> VoiceCommandResult(
                VoiceAction.OPEN_SECURITY,
                "Opening Security.",
                true,
            )

            contains("settings", "सेटिंग") -> VoiceCommandResult(
                VoiceAction.OPEN_SETTINGS,
                "Opening Settings.",
                true,
            )

            contains("stop listening", "stop", "band karo", "ruko") -> VoiceCommandResult(
                VoiceAction.STOP_LISTENING,
                "Stopping the microphone.",
                true,
            )

            contains("battery", "बैटरी") && batteryPercent >= 0 -> VoiceCommandResult(
                VoiceAction.NONE,
                "Battery is at $batteryPercent percent.",
                true,
            )

            contains("who are you", "your name", "tum kaun") -> VoiceCommandResult(
                VoiceAction.NONE,
                "I am ${settings.assistantName}, your offline assistant.",
                true,
            )

            else -> VoiceCommandResult(VoiceAction.NONE, helpText(settings), false)
        }
    }

    fun helpText(settings: AppSettings): String = when (settings.language) {
        AppLanguage.HINDI ->
            "मैं ऑफ़लाइन हूँ। आप मॉडल, वेक वर्ड, प्राइवेसी, सिक्योरिटी या सेटिंग्स कह सकते हैं।"

        AppLanguage.HINGLISH ->
            "Main offline hoon. Aap model, wake word, privacy, security ya settings bol sakte hain."

        AppLanguage.ENGLISH ->
            "Try saying models, wake word, voice identity, privacy, security or settings."
    }

    fun rejectionReply(settings: AppSettings): String = when (settings.language) {
        AppLanguage.HINDI -> "क्षमा करें, आवाज़ मालिक से मेल नहीं खाती।"
        AppLanguage.HINGLISH -> "Sorry, yeh awaaz owner se match nahi karti."
        AppLanguage.ENGLISH -> "Sorry, that voice does not match the enrolled owner."
    }
}
