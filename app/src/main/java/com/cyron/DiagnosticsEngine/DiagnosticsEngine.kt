package com.cyron.DiagnosticsEngine

import android.Manifest
import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat

enum class DiagnosticStatus(val label: String) {
    READY("READY"),
    ACTION_REQUIRED("ACTION REQUIRED"),
    UNSUPPORTED("UNSUPPORTED"),
}

enum class DiagnosticAction {
    NONE,
    REQUEST_RECORD_AUDIO,
    REQUEST_NOTIFICATIONS,
    ASSISTANT_ROLE,
    BATTERY_OPTIMIZATION,
    ACCESSIBILITY_SETTINGS,
    APP_DETAILS,
}

enum class HotwordSupport(val label: String, val detail: String) {
    HARDWARE(
        "HARDWARE HOTWORD",
        "A system voice-interaction engine is present. CYRON can attach to the low-power hotword path.",
    ),
    SOFTWARE(
        "SOFTWARE HOTWORD",
        "No dedicated DSP assistant engine detected. CYRON will use an on-device software wake-word listener.",
    ),
    UNAVAILABLE(
        "HOTWORD UNAVAILABLE",
        "No microphone or speech engine available on this device.",
    ),
}

data class DiagnosticCheck(
    val id: String,
    val title: String,
    val detail: String,
    val status: DiagnosticStatus,
    val action: DiagnosticAction = DiagnosticAction.NONE,
    val permission: String? = null,
)

data class DiagnosticsReport(
    val checks: List<DiagnosticCheck>,
    val hotwordSupport: HotwordSupport,
    val deviceSummary: String,
    val generatedAt: Long = System.currentTimeMillis(),
) {
    val readyCount: Int get() = checks.count { it.status == DiagnosticStatus.READY }
    val totalCount: Int get() = checks.size
    val actionRequiredCount: Int get() = checks.count { it.status == DiagnosticStatus.ACTION_REQUIRED }
    val isFullyReady: Boolean get() = actionRequiredCount == 0
}

/**
 * Audits the Android 14 permissions and OPPO ColorOS settings CYRON needs,
 * returning actionable items with direct shortcut intents.
 */
class DiagnosticsEngine(context: Context) {

    private val appContext = context.applicationContext

    fun runChecks(): DiagnosticsReport {
        val checks = listOf(
            microphoneCheck(),
            notificationCheck(),
            assistantRoleCheck(),
            hotwordCheck(),
            accessibilityCheck(),
            batteryOptimizationCheck(),
            biometricCheck(),
        )
        return DiagnosticsReport(
            checks = checks,
            hotwordSupport = detectHotwordSupport(),
            deviceSummary = com.cyron.CyronCore.DeviceProfile.summary(appContext),
        )
    }

    private fun microphoneCheck(): DiagnosticCheck {
        val granted = hasPermission(Manifest.permission.RECORD_AUDIO)
        return DiagnosticCheck(
            id = "mic",
            title = "Microphone capture",
            detail = if (granted) {
                "RECORD_AUDIO granted. Voice input is processed on device."
            } else {
                "CYRON needs microphone access for voice input and wake-word detection."
            },
            status = if (granted) DiagnosticStatus.READY else DiagnosticStatus.ACTION_REQUIRED,
            action = if (granted) DiagnosticAction.NONE else DiagnosticAction.REQUEST_RECORD_AUDIO,
            permission = Manifest.permission.RECORD_AUDIO,
        )
    }

    private fun notificationCheck(): DiagnosticCheck {
        val granted = hasPermission(Manifest.permission.POST_NOTIFICATIONS)
        return DiagnosticCheck(
            id = "notifications",
            title = "Status notifications (Android 13+)",
            detail = if (granted) {
                "Notifications allowed for listening-state indicators."
            } else {
                "Allow notifications so CYRON can show its listening state and privacy alerts."
            },
            status = if (granted) DiagnosticStatus.READY else DiagnosticStatus.ACTION_REQUIRED,
            action = if (granted) DiagnosticAction.NONE else DiagnosticAction.REQUEST_NOTIFICATIONS,
            permission = Manifest.permission.POST_NOTIFICATIONS,
        )
    }

    private fun assistantRoleCheck(): DiagnosticCheck {
        val isAssistant = isDefaultAssistant()
        return DiagnosticCheck(
            id = "assistant_role",
            title = "Default Assistant role",
            detail = if (isAssistant) {
                "CYRON holds the system Assistant role and can answer the assist gesture."
            } else {
                "Set CYRON as the default assistant to replace the cloud assistant."
            },
            status = if (isAssistant) DiagnosticStatus.READY else DiagnosticStatus.ACTION_REQUIRED,
            action = if (isAssistant) DiagnosticAction.NONE else DiagnosticAction.ASSISTANT_ROLE,
        )
    }

    private fun hotwordCheck(): DiagnosticCheck {
        val support = detectHotwordSupport()
        return DiagnosticCheck(
            id = "hotword",
            title = "Always-on hotword engine",
            detail = support.detail,
            status = if (support == HotwordSupport.UNAVAILABLE) {
                DiagnosticStatus.UNSUPPORTED
            } else {
                DiagnosticStatus.READY
            },
            action = DiagnosticAction.NONE,
        )
    }

    private fun accessibilityCheck(): DiagnosticCheck {
        val enabled = isAccessibilityServiceEnabled()
        return DiagnosticCheck(
            id = "accessibility",
            title = "Accessibility bridge",
            detail = if (enabled) {
                "CYRON Hotword Bridge is enabled. No screen content is read."
            } else {
                "Enable the CYRON accessibility bridge for hotword context. Screen content is never stored."
            },
            status = if (enabled) DiagnosticStatus.READY else DiagnosticStatus.ACTION_REQUIRED,
            action = if (enabled) DiagnosticAction.NONE else DiagnosticAction.ACCESSIBILITY_SETTINGS,
        )
    }

    private fun batteryOptimizationCheck(): DiagnosticCheck {
        val ignoring = isIgnoringBatteryOptimizations()
        return DiagnosticCheck(
            id = "battery",
            title = "ColorOS battery optimization",
            detail = if (ignoring) {
                "CYRON is exempt from battery optimization, so the hotword service stays alive."
            } else {
                "Allow CYRON to run without restrictions, otherwise ColorOS may kill the wake-word listener."
            },
            status = if (ignoring) DiagnosticStatus.READY else DiagnosticStatus.ACTION_REQUIRED,
            action = if (ignoring) DiagnosticAction.NONE else DiagnosticAction.BATTERY_OPTIMIZATION,
        )
    }

    private fun biometricCheck(): DiagnosticCheck {
        val biometricManager = androidx.biometric.BiometricManager.from(appContext)
        val canAuthenticate = biometricManager.canAuthenticate(
            androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
        ) == androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS
        return DiagnosticCheck(
            id = "biometric",
            title = "Biometric unlock",
            detail = if (canAuthenticate) {
                "Fingerprint / face biometrics enrolled for the CYRON lock."
            } else {
                "No biometrics enrolled; the PIN lock remains available."
            },
            status = if (canAuthenticate) DiagnosticStatus.READY else DiagnosticStatus.UNSUPPORTED,
            action = DiagnosticAction.NONE,
        )
    }

    fun detectHotwordSupport(): HotwordSupport {
        val hasMic = appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)
        if (!hasMic) return HotwordSupport.UNAVAILABLE
        val assistEngine = runCatching {
            appContext.packageManager.queryIntentServices(
                Intent("android.service.voice.VoiceInteractionService"),
                0,
            )
        }.getOrDefault(emptyList())
            .any { resolveInfo ->
                resolveInfo.serviceInfo?.packageName != appContext.packageName
            }
        return if (assistEngine) HotwordSupport.HARDWARE else HotwordSupport.SOFTWARE
    }

    fun isDefaultAssistant(): Boolean {
        val roleManager = appContext.getSystemService(android.app.role.RoleManager::class.java)
            ?: return false
        return roleManager.isRoleHeld(android.app.role.RoleManager.ROLE_ASSISTANT)
    }

    fun assistantRoleIntent(): Intent? {
        val roleManager = appContext.getSystemService(android.app.role.RoleManager::class.java)
            ?: return null
        if (!roleManager.isRoleAvailable(android.app.role.RoleManager.ROLE_ASSISTANT)) return null
        return roleManager.createRequestRoleIntent(android.app.role.RoleManager.ROLE_ASSISTANT)
    }

    fun isAccessibilityServiceEnabled(): Boolean {
        val expected = ComponentName(appContext, com.cyron.CyronCore.CyronAccessibilityService::class.java)
        val enabled = Settings.Secure.getString(
            appContext.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ).orEmpty()
        return enabled.split(':').any { entry ->
            ComponentName.unflattenFromString(entry) == expected
        }
    }

    fun accessibilitySettingsIntent(): Intent =
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun isIgnoringBatteryOptimizations(): Boolean {
        val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
        return powerManager.isIgnoringBatteryOptimizations(appContext.packageName)
    }

    /** Direct ColorOS / AOSP request to be exempted from battery optimization. */
    fun batteryOptimizationIntent(): Intent =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${appContext.packageName}")
        }

    /** Fallback for ColorOS builds that hide the battery exemption dialog. */
    fun appDetailsIntent(): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${appContext.packageName}")
        }

    fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(appContext, permission) == PackageManager.PERMISSION_GRANTED

    fun requiredRuntimePermissions(): List<String> = listOf(
        Manifest.permission.RECORD_AUDIO,
        Manifest.permission.POST_NOTIFICATIONS,
    )

    fun grantResultsLabel(activityResultCode: Int): String =
        if (activityResultCode == Activity.RESULT_OK) "Permissions updated" else "Permission request dismissed"

    @Suppress("unused")
    private fun devicePolicyReference(): Class<*> = DevicePolicyManager::class.java

    companion object {
        const val ANDROID_TARGET = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
    }
}
