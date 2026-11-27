package com.cyron.DeviceControlEngine

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import java.text.Normalizer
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
            .let(::dedupeByPackage)
            .sortedBy { it.label.lowercase(Locale.US) }
        return cache
    }

    /**
     * A package can expose more than one launcher activity, so the resolver
     * returns the same app several times. Keep exactly one entry per package
     * (case-insensitively) so nothing is ever double-counted.
     */
    private fun dedupeByPackage(apps: List<InstalledApp>): List<InstalledApp> {
        val unique = LinkedHashMap<String, InstalledApp>()
        apps.forEach { app ->
            val key = app.packageName.lowercase(Locale.US)
            val existing = unique[key]
            if (existing == null || (existing.hindiLabel == null && app.hindiLabel != null)) {
                unique[key] = app
            }
        }
        return unique.values.toList()
    }

    fun search(query: String, limit: Int = 40): List<InstalledApp> {
        val apps = installedApps()
        val needle = query.trim()
        if (needle.isEmpty()) return apps.take(limit)

        return apps.asSequence()
            .filter { app -> AppNameMatcher.matches(app, needle) }
            .take(limit)
            .toList()
            .let(::dedupeByPackage)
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

/**
 * Whole-word matcher used by [AppManager.search].
 *
 * An app matches only when the query is a whole word of its English label, a
 * segment of its package name, or an exact match of the app's Hindi alias (the
 * alias produced for it, or the glossary translation of a Hindi query).
 *
 * Substring tests are intentionally gone: the old filter compared the raw
 * Hindi needle with `hindiLabel.contains(...)`, so any alias sharing a
 * fragment (e.g. "फ़ोन" inside "फ़ोनपे") pulled unrelated apps in.
 */
object AppNameMatcher {

    private val wordSeparators = Regex("[^\\p{L}\\p{M}\\p{N}]+")

    fun matches(app: InstalledApp, query: String): Boolean {
        val english = mutableSetOf<String>()
        val hindi = mutableSetOf<String>()
        HindiGlossary.expand(query.trim()).forEach { term ->
            val normalized = HindiGlossary.normalize(term)
            if (normalized.isEmpty()) return@forEach
            if (HindiGlossary.isHindi(normalized)) hindi += normalized else english += normalized
        }
        if (english.isEmpty() && hindi.isEmpty()) return false

        val labelWords = words(app.label)
        val packageWords = words(app.packageName)
        if (english.any { term -> labelWords.contains(term) || packageWords.contains(term) }) {
            return true
        }

        val alias = app.hindiLabel?.let(HindiGlossary::normalize) ?: return false
        if (alias.isEmpty()) return false
        val aliasWords = words(alias)
        return hindi.any { term -> alias == term || aliasWords.contains(term) }
    }

    private fun words(text: String): Set<String> =
        HindiGlossary.normalize(text)
            .split(wordSeparators)
            .filter { it.isNotEmpty() }
            .toSet()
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

    private val nonWord = Regex("[^\\p{L}\\p{M}\\p{N}]+")
    private val devanagari = Regex("[\\u0900-\\u097F]")

    fun isHindi(text: String): Boolean = devanagari.containsMatchIn(text)

    /**
     * Case-folds and strips nukta/joiner marks so "फोन" and "फ़ोन" compare
     * equal, keeping comparisons consistent across keyboards.
     */
    fun normalize(text: String): String {
        val stripped = Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace("\u093C", "")
            .replace("\u200C", "")
            .replace("\u200D", "")
        return Normalizer.normalize(stripped, Normalizer.Form.NFC)
            .lowercase(Locale.US)
            .trim()
    }

    fun hindiNameFor(label: String, packageName: String): String? {
        val labelText = normalize(label).replace(nonWord, " ")
        val packageText = normalize(packageName).replace(nonWord, " ")
        val haystack = " $labelText $packageText "
        return appNames.entries.firstOrNull { (english, _) ->
            haystack.contains(" $english ")
        }?.value
    }

    /** Expands a Hindi/Hinglish query into English search terms. */
    fun expand(query: String): List<String> {
        val terms = mutableListOf(query)
        val normalizedQuery = normalize(query)
        keywords.forEach { (hindi, english) ->
            if (normalizedQuery.contains(normalize(hindi))) terms += english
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
