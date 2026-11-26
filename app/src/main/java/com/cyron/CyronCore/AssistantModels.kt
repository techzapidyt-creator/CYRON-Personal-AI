package com.cyron.CyronCore

/** Live assistant states surfaced as glowing status pills in the UI. */
enum class AssistantStatus(val label: String) {
    LISTENING("LISTENING"),
    VOICE_VERIFIED("VOICE VERIFIED"),
    OFFLINE("OFFLINE"),
    EXECUTING("EXECUTING"),
}

/** Device telemetry shown on the dashboard. */
data class SystemStats(
    val ramUsedMb: Int = 0,
    val ramTotalMb: Int = 0,
    val batteryPercent: Int = 0,
    val isCharging: Boolean = false,
    val capturedAt: Long = 0L,
) {
    val ramPercent: Float
        get() = if (ramTotalMb <= 0) 0f else (ramUsedMb.toFloat() / ramTotalMb.toFloat()).coerceIn(0f, 1f)
}

/** Transcript state produced by the on-device speech recognizer. */
data class VoiceInputState(
    val isListening: Boolean = false,
    val partialTranscript: String = "",
    val finalTranscript: String = "",
    val error: String? = null,
)
