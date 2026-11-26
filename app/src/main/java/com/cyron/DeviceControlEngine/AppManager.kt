package com.cyron.DeviceControlEngine

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import java.util.Locale

data class InstalledApp(
    val packageName: String,
    val label: String,
    val hindiLabel: String?,
    val isSystem: Boolean,
)

/**
 * Installed-application catalogue with English/Hindi search. Launcher apps are
 * enumerated once and cached; no package data leaves the device.
 */
class AppManager(context: Context) {

    private val appContext = context.applicationContext
    private val packageManager: PackageManager = appContext.packageManager
    private var cache: List<InstalledApp> = emptyList()

    fun installedApps(forceRefresh: Boolean = false): List<InstalledApp> {
        if (cache.isNotEmpty() && !forceRefresh) return cache
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = runCatching {
            packageManager.queryIntentActivities(intent, 0)
        }.getOrDefault(emptyList())

        cache = resolved
            .mapNotNull { info ->
                val packageName = info.activityInfo?.packageName ?: return@mapNotNull null
                val label = runCatching {
                    info.loadLabel(packageManager).toString()
                }.getOrDefault(packageName)
                InstalledApp(
                    packageName = packageName,
                    label = label,
                    hindiLabel = HindiGlossary.hindiNameFor(label, packageName),
                    isSystem = (info.activityInfo.applicationInfo?.flags ?: 0) and
                        android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0,
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase(Locale.US) }
        return cache
    }

    fun search(query: String, limit: Int = 40): List<InstalledApp> {
        val apps = installedApps()
        val needle = query.trim()
        if (needle.isEmpty()) return apps.take(limit)

        val english = HindiGlossary.expand(needle).map { it.lowercase(Locale.US) }
        return apps.asSequence()
            .filter { app ->
                val label = app.label.lowercase(Locale.US)
                val hindi = app.hindiLabel.orEmpty()
                english.any { term ->
                    label.contains(term) ||
                        app.packageName.lowercase(Locale.US).contains(term) ||
                        (hindi.isNotEmpty() && (hindi.contains(needle) || hindi.contains(term)))
                } || hindi.contains(needle)
            }
            .take(limit)
            .toList()
    }

    fun launch(packageName: String): Boolean {
        val intent = packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return runCatching {
            appContext.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun isInstalled(packageName: String): Boolean =
        runCatching { packageManager.getPackageInfo(packageName, 0) }.isSuccess
}

/** Small bilingual glossary so the owner can search apps in Hindi or Hinglish. */
object HindiGlossary {

    private val appNames = mapOf(
        "whatsapp" to "व्हाट्सएप",
        "youtube" to "यूट्यूब",
        "chrome" to "क्रोम",
        "gmail" to "जीमेल",
        "instagram" to "इंस्टाग्राम",
        "facebook" to "फेसबुक",
        "telegram" to "टेलीग्राम",
        "camera" to "कैमरा",
        "settings" to "सेटिंग्स",
        "clock" to "घड़ी",
        "calculator" to "कैलकुलेटर",
        "contacts" to "संपर्क",
        "messages" to "संदेश",
        "phone" to "फ़ोन",
        "gallery" to "गैलरी",
        "photos" to "फ़ोटो",
        "maps" to "मैप्स",
        "play store" to "प्ले स्टोर",
        "spotify" to "स्पॉटिफ़ाई",
        "paytm" to "पेटीएम",
        "phonepe" to "फोनपे",
        "google pay" to "गूगल पे",
        "files" to "फ़ाइलें",
    )

    private val keywords = mapOf(
        "कैमरा" to "camera",
        "सेटिंग" to "settings",
        "सेटिंग्स" to "settings",
        "संदेश" to "messages",
        "संपर्क" to "contacts",
        "घड़ी" to "clock",
        "गैलरी" to "gallery",
        "फ़ोटो" to "photos",
        "कैलकुलेटर" to "calculator",
        "मैप" to "maps",
        "मौसम" to "weather",
        "संगीत" to "music",
        "कैलेंडर" to "calendar",
        "फ़ाइल" to "files",
        "फ़ाइलें" to "files",
        "ब्राउज़र" to "browser",
        "क्रोम" to "chrome",
        "यूट्यूब" to "youtube",
        "व्हाट्सएप" to "whatsapp",
        "ईमेल" to "email",
        "जीमेल" to "gmail",
        "डायलर" to "dialer",
        "फ़ोन" to "phone",
        "बैंक" to "bank",
        "पेटीएम" to "paytm",
        "फोनपे" to "phonepe",
    )

    fun hindiNameFor(label: String, packageName: String): String? {
        val haystack = "$label $packageName".lowercase(Locale.US)
        return appNames.entries.firstOrNull { (english, _) ->
            haystack.contains(english)
        }?.value
    }

    /** Expands a Hindi/Hinglish query into English search terms. */
    fun expand(query: String): List<String> {
        val terms = mutableListOf(query)
        keywords.forEach { (hindi, english) ->
            if (query.contains(hindi)) terms += english
        }
        return terms.distinct()
    }

    fun translateQuery(query: String): String {
        var result = query
        keywords.forEach { (hindi, english) ->
            result = result.replace(hindi, english)
        }
        return result
    }
}
