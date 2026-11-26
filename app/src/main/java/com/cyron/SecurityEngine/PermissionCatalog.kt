package com.cyron.SecurityEngine

import android.Manifest

data class ManagedPermission(
    val permission: String,
    val title: String,
    val rationale: String,
    val shortLabel: String,
)

/** Runtime permissions CYRON can request, with owner-facing rationale. */
object PermissionCatalog {

    val runtimePermissions: List<ManagedPermission> = listOf(
        ManagedPermission(
            permission = Manifest.permission.RECORD_AUDIO,
            title = "Microphone",
            rationale = "Captures voice commands and the wake word. Audio never leaves the device.",
            shortLabel = "Mic",
        ),
        ManagedPermission(
            permission = Manifest.permission.POST_NOTIFICATIONS,
            title = "Notifications",
            rationale = "Shows the listening indicator and privacy alerts.",
            shortLabel = "Notify",
        ),
    )

    const val BIOMETRIC = Manifest.permission.USE_BIOMETRIC
    const val BATTERY = Manifest.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
}
