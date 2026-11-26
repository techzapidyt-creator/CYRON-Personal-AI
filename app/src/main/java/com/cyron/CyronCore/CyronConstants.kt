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

    const val MAX_ACTIVITY_LOG_ENTRIES = 250
    const val NETWORK_APPROVAL_TIMEOUT_MS = 120_000L

    const val APP_PACKAGE = "com.cyron"
}
