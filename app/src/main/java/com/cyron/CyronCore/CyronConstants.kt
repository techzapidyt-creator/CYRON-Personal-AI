package com.cyron.CyronCore

/** Shared, owner-tunable defaults for the CYRON assistant. */
object CyronConstants {
    const val DEFAULT_ASSISTANT_NAME = "CYRON"
    const val DEFAULT_WAKE_WORD = "CYRON"

    const val DEFAULT_PITCH = 1.0f
    const val DEFAULT_SPEED = 1.0f

    const val DEFAULT_SESSION_TIMEOUT_SECONDS = 120
    const val MAX_SESSION_TIMEOUT_SECONDS = 600
    const val MIN_SESSION_TIMEOUT_SECONDS = 30

    // Step 2 — voice pipeline defaults
    const val SAMPLE_RATE = 16_000
    const val DEFAULT_WAKE_WORD_SENSITIVITY = 0.5f
    const val DEFAULT_WAKE_WORD_COOLDOWN_MS = 2_000
    const val DEFAULT_SPEAKER_THRESHOLD = 0.62f
    const val MIN_SPEAKER_THRESHOLD = 0.40f
    const val MAX_SPEAKER_THRESHOLD = 0.90f
    const val MIN_VOICE_SAMPLES = 3
    const val MAX_VOICE_SAMPLES = 5
    const val VOICE_SAMPLE_SECONDS = 3

    const val FOREGROUND_CHANNEL_ID = "cyron_voice_channel"
    const val FOREGROUND_NOTIFICATION_ID = 4201

    const val MAX_ACTIVITY_LOG_ENTRIES = 250
    const val NETWORK_APPROVAL_TIMEOUT_MS = 120_000L

    const val APP_PACKAGE = "com.cyron"
}
