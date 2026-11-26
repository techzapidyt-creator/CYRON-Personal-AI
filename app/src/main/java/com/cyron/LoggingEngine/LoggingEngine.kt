package com.cyron.LoggingEngine

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** Categories used to filter the on-device activity log. */
enum class LogCategory(val label: String) {
    SYSTEM("System"),
    VOICE("Voice"),
    SECURITY("Security"),
    PRIVACY("Privacy"),
    NETWORK("Network"),
    SETTINGS("Settings"),
}

data class ActivityLogEntry(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val category: LogCategory = LogCategory.SYSTEM,
    val message: String,
) {
    val timeLabel: String
        get() = SimpleDateFormat("dd MMM · HH:mm:ss", Locale.getDefault()).format(Date(timestamp))
}

/**
 * Append-only activity log stored privately in the app sandbox. Nothing leaves
 * the device; the owner can review or clear it from the Security Centre.
 */
class LoggingEngine(context: Context) {

    private val logFile = File(context.applicationContext.filesDir, "cyron_activity_log.jsonl")
    private val _entries = MutableStateFlow<List<ActivityLogEntry>>(emptyList())
    val entries: StateFlow<List<ActivityLogEntry>> = _entries.asStateFlow()

    private val maxEntries = 250

    init {
        _entries.value = runCatching { readFromDisk() }.getOrDefault(emptyList())
    }

    fun log(category: LogCategory, message: String) {
        val entry = ActivityLogEntry(category = category, message = message)
        _entries.value = (listOf(entry) + _entries.value).take(maxEntries)
        appendToDisk(entry)
    }

    fun clear() {
        _entries.value = emptyList()
        runCatching { if (logFile.exists()) logFile.delete() }
    }

    private fun readFromDisk(): List<ActivityLogEntry> {
        if (!logFile.exists()) return emptyList()
        return logFile.readLines()
            .asSequence()
            .mapNotNull { line ->
                runCatching {
                    val json = JSONObject(line)
                    ActivityLogEntry(
                        id = json.optString("id", UUID.randomUUID().toString()),
                        timestamp = json.optLong("timestamp", System.currentTimeMillis()),
                        category = runCatching {
                            LogCategory.valueOf(json.optString("category", LogCategory.SYSTEM.name))
                        }.getOrDefault(LogCategory.SYSTEM),
                        message = json.optString("message"),
                    )
                }.getOrNull()
            }
            .filter { it.message.isNotEmpty() }
            .toList()
            .takeLast(maxEntries)
            .reversed()
    }

    private fun appendToDisk(entry: ActivityLogEntry) {
        runCatching {
            val json = JSONObject().apply {
                put("id", entry.id)
                put("timestamp", entry.timestamp)
                put("category", entry.category.name)
                put("message", entry.message)
            }
            logFile.appendText(json.toString() + "\n")
            trimFileIfNeeded()
        }
    }

    private fun trimFileIfNeeded() {
        val lines = logFile.readLines()
        if (lines.size > maxEntries * 2) {
            logFile.writeText(lines.takeLast(maxEntries).joinToString("\n", postfix = "\n"))
        }
    }
}
