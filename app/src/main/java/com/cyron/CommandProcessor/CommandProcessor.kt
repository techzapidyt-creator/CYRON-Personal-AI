package com.cyron.CommandProcessor

import android.content.Context
import com.cyron.CommunicationEngine.CallLauncher
import com.cyron.CommunicationEngine.ContactRepository
import com.cyron.CommunicationEngine.MessageChannel
import com.cyron.CommunicationEngine.MessageComposer
import com.cyron.CommunicationEngine.MessageDraft
import com.cyron.DeviceControlEngine.AlarmScheduler
import com.cyron.DeviceControlEngine.AppManager
import com.cyron.DeviceControlEngine.DeviceStatsProvider
import com.cyron.DeviceControlEngine.HardwareController
import com.cyron.LocalAIEngine.LocalAIEngine
import com.cyron.LoggingEngine.LogCategory
import com.cyron.LoggingEngine.LoggingEngine
import com.cyron.MemoryEngine.MemoryEngine
import com.cyron.UserInterface.navigation.CyronRoutes
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class CommandTier { INSTANT, LOCAL_AI, PLANNER }

/** Outcome of one owner request, whichever tier answered it. */
data class CommandResult(
    val handled: Boolean,
    val tier: CommandTier,
    val reply: String,
    val route: String? = null,
    val stopListening: Boolean = false,
    val needsBiometric: Boolean = false,
    val draft: MessageDraft? = null,
    val error: String? = null,
)

/**
 * Hybrid two-tier command processor.
 *
 * Tier 1 is a deterministic, 0 ms router for Hindi / English / Hinglish device
 * commands, executed directly through the Step 3 engines. Tier 2 is the local
 * llama.cpp model with RAG memory grounding for chat, reasoning and writing.
 *
 * Every real owner input and every assistant reply is written to the encrypted
 * conversation history in [MemoryEngine].
 */
class CommandProcessor(
    context: Context,
    private val appManager: AppManager,
    private val hardware: HardwareController,
    private val stats: DeviceStatsProvider,
    private val contacts: ContactRepository,
    private val calls: CallLauncher,
    private val messages: MessageComposer,
    private val memory: MemoryEngine,
    private val localAI: LocalAIEngine,
    private val logging: LoggingEngine,
    private val alarms: AlarmScheduler = AlarmScheduler(context.applicationContext),
) {

    suspend fun handle(raw: String, source: String = "text"): CommandResult {
        val text = raw.trim()
        if (text.isEmpty()) {
            return CommandResult(false, CommandTier.INSTANT, "I did not catch that, sir.")
        }
        val instant = handleInstant(text)
        val result = instant ?: handleLocalAI(text)
        memory.recordTurn("user", text)
        if (result.reply.isNotBlank()) memory.recordTurn("assistant", result.reply)
        logging.log(
            LogCategory.VOICE,
            "Command ($source, tier=${result.tier.name}): “${text.take(80)}”",
        )
        return result
    }

    /**
     * Tier 1. Returns null when the text is not a device command, so the caller
     * can fall through to the local model.
     */
    suspend fun handleInstant(raw: String): CommandResult? {
        val text = raw.trim()
        val lower = text.lowercase(Locale.US)
        if (text.isEmpty()) return null

        fun has(vararg needles: String) = needles.any { lower.contains(it) }
        fun saysOff() = has(" off", "off ", "band", "बंद", "बन्द")

        // ---------------------------------------------------------- stop
        if (has("stop listening", "band karo", "बंद करो", "ruko", "रुको")) {
            return CommandResult(true, CommandTier.INSTANT, "Stopping the microphone.", stopListening = true)
        }

        // ------------------------------------------------------ navigation
        navigationRoute(lower)?.let { (route, spoken) ->
            return CommandResult(true, CommandTier.INSTANT, "Opening $spoken.", route = route)
        }

        // ------------------------------------------------------ flashlight
        if (has("flashlight", "torch", "टॉर्च", "फ्लैशलाइट")) {
            val enabled = !saysOff()
            val ok = hardware.setFlashlight(enabled)
            return CommandResult(
                true,
                CommandTier.INSTANT,
                if (ok) {
                    if (enabled) "Flashlight on." else "Flashlight off."
                } else {
                    "I could not reach the torch on this device."
                },
                error = if (ok) null else "torch unavailable",
            )
        }

        // ---------------------------------------------------- radios/panels
        if (has("wifi", "wi-fi", "वाई-फाई", "वाईफाई")) {
            hardware.openWifiSettings()
            return CommandResult(
                true,
                CommandTier.INSTANT,
                "Opening the Wi-Fi panel — Android only lets apps toggle Wi-Fi from this screen.",
                route = null,
            )
        }
        if (has("bluetooth", "ब्लूटूथ")) {
            hardware.openBluetoothSettings()
            return CommandResult(
                true,
                CommandTier.INSTANT,
                "Opening the Bluetooth panel so you can switch it.",
            )
        }

        // ------------------------------------------------------------ volume
        if (has("volume", "आवाज़", "आवाज", "awaz")) {
            val current = hardware.mediaVolume()
            val max = hardware.maxMediaVolume()
            val updated = when {
                has("mute", "silent", "शांत") -> 0
                has("max", "full", "पूरा") -> max
                has("up", "badhao", "बढ़ाओ", "increase") -> hardware.adjustMediaVolume(max / 5 + 1)
                has("down", "kam", "कम", "decrease", "ghatao") -> hardware.adjustMediaVolume(-(max / 5 + 1))
                else -> current
            }
            return CommandResult(
                true,
                CommandTier.INSTANT,
                "Volume ${updated * 100 / max.coerceAtLeast(1)} percent.",
            )
        }

        // -------------------------------------------------------- brightness
        val brightness = Regex("(?:brightness|ब्राइटनेस)\\s*(\\d{1,3})", RegexOption.IGNORE_CASE)
            .find(lower)?.groupValues?.get(1)?.toIntOrNull()
        if (brightness != null) {
            val ok = hardware.setBrightness(brightness * 255 / 100)
            return CommandResult(
                true,
                CommandTier.INSTANT,
                if (ok) "Brightness set to $brightness percent." else
                    "I need the “Modify system settings” permission to change brightness.",
                error = if (ok) null else "WRITE_SETTINGS missing",
            )
        }

        // ----------------------------------------------------------- alarms
        if (has("alarm", "अलार्म")) {
            val full = Regex("(\\d{1,2})\\s*[:.]\\s*(\\d{2})").find(text)
            val bare = Regex("(\\d{1,2})\\s*(?:baje|बजे|o'clock|oclock)", RegexOption.IGNORE_CASE).find(lower)
            val hour = full?.groupValues?.get(1)?.toIntOrNull() ?: bare?.groupValues?.get(1)?.toIntOrNull()
            val minute = full?.groupValues?.get(2)?.toIntOrNull() ?: 0
            if (hour != null && hour in 0..23) {
                memory.addAlarm("CYRON alarm", hour, minute)
                return CommandResult(
                    true,
                    CommandTier.INSTANT,
                    "Alarm set for %02d:%02d. It will ring through AlarmManager.".format(hour, minute),
                )
            }
            if (!alarms.canScheduleExact) {
                return CommandResult(
                    true,
                    CommandTier.INSTANT,
                    "Tell me a time, for example “set alarm 7:30”. Android also needs “Alarms & reminders” allowed for exact ringing.",
                )
            }
        }

        // ----------------------------------------------------------- timers
        if (has("timer", "टाइमर")) {
            val match = Regex(
                "(\\d+)\\s*(minute|minutes|min|मिनट|second|seconds|sec|सेकंड)",
                RegexOption.IGNORE_CASE,
            ).find(lower)
            val amount = match?.groupValues?.get(1)?.toIntOrNull()
            if (amount != null) {
                val unit = match.groupValues[2]
                val seconds = if (unit.startsWith("m") || unit.startsWith("म")) amount * 60 else amount
                memory.addTimer("CYRON timer", seconds)
                return CommandResult(
                    true,
                    CommandTier.INSTANT,
                    "Timer set for $amount ${if (seconds >= 60) "minute(s)" else "second(s)"}.",
                )
            }
        }

        // ------------------------------------------------------------ stats
        if (has("battery", "बैटरी")) {
            val snapshot = stats.snapshot()
            return CommandResult(
                true,
                CommandTier.INSTANT,
                "Battery ${snapshot.batteryPercent} percent" +
                    (if (snapshot.isCharging) ", charging on ${snapshot.chargingSource}." else "."),
            )
        }
        if (has("ram", "memory usage", "रैम")) {
            val snapshot = stats.snapshot()
            return CommandResult(
                true,
                CommandTier.INSTANT,
                "RAM ${snapshot.ramUsedMb} of ${snapshot.ramTotalMb} MB used (${(snapshot.ramPercent * 100).toInt()}%).",
            )
        }
        if (has("storage", "स्टोरेज")) {
            val snapshot = stats.snapshot()
            return CommandResult(
                true,
                CommandTier.INSTANT,
                "Storage: ${snapshot.storageFreeMb} MB free of ${snapshot.storageTotalMb} MB.",
            )
        }

        // ------------------------------------------------------- date / time
        if (has("what time", "time kya", "समय क्या", "kitne baje")) {
            val now = SimpleDateFormat("h:mm a", Locale.US).format(Date())
            return CommandResult(true, CommandTier.INSTANT, "It is $now.")
        }
        if (has("what date", "today's date", "आज की तारीख", "aaj ki tareekh")) {
            val today = SimpleDateFormat("EEEE, d MMMM yyyy", Locale.US).format(Date())
            return CommandResult(true, CommandTier.INSTANT, "Today is $today.")
        }

        // ------------------------------------------------------------ memory
        rememberCommand(text)?.let { (key, value) ->
            memory.rememberFact(key, value)
            return CommandResult(true, CommandTier.INSTANT, "Saved: $key is $value.")
        }
        recallCommand(lower)?.let { key ->
            val facts = memory.searchFacts(key)
            return if (facts.isEmpty()) {
                CommandResult(true, CommandTier.INSTANT, "I do not have anything saved about $key yet.")
            } else {
                CommandResult(
                    true,
                    CommandTier.INSTANT,
                    facts.take(3).joinToString("; ") { "${it.key} is ${it.value}" },
                )
            }
        }

        // ------------------------------------------------------------- calls
        if (has("call ", "ko call", "को कॉल", "phone karo", "फोन करो")) {
            val name = extractAfter(text, listOf("call", "ko call", "को कॉल", "phone karo", "फोन करो"))
            if (name.isNotBlank()) {
                val contact = contacts.search(name).firstOrNull()
                val number = contact?.number ?: name.filter { it.isDigit() || it == '+' }.ifBlank { null }
                if (number != null) {
                    val placed = calls.call(number)
                    return CommandResult(
                        true,
                        CommandTier.INSTANT,
                        if (placed) {
                            "Calling ${contact?.name ?: number}."
                        } else {
                            "I could not start the call. Check the phone permission."
                        },
                        error = if (placed) null else "call failed",
                    )
                }
                return CommandResult(true, CommandTier.INSTANT, "I could not find “$name” in contacts.")
            }
        }

        // --------------------------------------------------- message drafts
        messageDraft(text, lower)?.let { draft ->
            return CommandResult(
                handled = true,
                tier = CommandTier.INSTANT,
                reply = "Draft ready for ${draft.recipientName.ifBlank { draft.recipientNumber }} on " +
                    "${draft.channel.label}. Confirm with your fingerprint to send it.",
                needsBiometric = true,
                draft = draft,
            )
        }

        // ----------------------------------------------------------- open app
        openAppCommand(text, lower)?.let { query ->
            val app = appManager.search(query).firstOrNull()
            if (app != null) {
                val launched = appManager.launch(app.packageName)
                return CommandResult(
                    true,
                    CommandTier.INSTANT,
                    if (launched) "Opening ${app.label}." else "I found ${app.label} but could not open it.",
                    error = if (launched) null else "launch failed",
                )
            }
        }

        // -------------------------------------------------------------- maths
        if (looksLikeMath(text)) {
            val calculation = memory.calculate(text)
            if (calculation.value != null) {
                return CommandResult(
                    true,
                    CommandTier.INSTANT,
                    "${calculation.expression} = ${calculation.formatted}",
                )
            }
        }

        return null
    }

    // ------------------------------------------------------------------ tier 2

    private suspend fun handleLocalAI(text: String): CommandResult {
        val response = localAI.reply(text)
        if (response.ok) {
            return CommandResult(true, CommandTier.LOCAL_AI, response.text)
        }
        val reason = response.error.orEmpty()
        val hint = when {
            reason.contains("gguf", ignoreCase = true) ->
                "Import a quantized .gguf model in the AI Intelligence Center and I can think locally."
            reason.contains("RAM", ignoreCase = true) -> reason
            reason.contains("native", ignoreCase = true) -> reason
            else -> "The local model is not ready: ${reason.ifBlank { "no model loaded" }}"
        }
        return CommandResult(false, CommandTier.LOCAL_AI, hint, error = reason.ifBlank { "local AI unavailable" })
    }

    // ---------------------------------------------------------------- helpers

    private fun navigationRoute(lower: String): Pair<String, String>? {
        fun has(vararg needles: String) = needles.any { lower.contains(it) }
        return when {
            has("ai center", "ai centre", "intelligence center", "ai चालू") ->
                CyronRoutes.AI_CENTER to "the AI Intelligence Center"

            has("ai chat", "chat with ai", "local ai chat") ->
                CyronRoutes.AI_CHAT to "AI chat"

            has("persona", "personality") ->
                CyronRoutes.AI_PERSONAS to "persona styles"

            has("task planner", "planner", "plan karo") ->
                CyronRoutes.AI_PLANNER to "the task planner"

            has("device center", "device centre", "device kholo") ->
                CyronRoutes.DEVICE_CENTER to "the Device Control Center"

            has("communication center", "contacts kholo", "messages kholo") ->
                CyronRoutes.COMMUNICATION to "the Communication Center"

            has("file manager", "files kholo", "फाइल") ->
                CyronRoutes.FILES to "the file manager"

            has("memory center", "memory kholo", "याददाश्त") ->
                CyronRoutes.MEMORY to "the Memory Center"

            has("model manager", "models kholo", "model center") ->
                CyronRoutes.MODELS to "the Model Manager"

            has("wake word", "hotword") -> CyronRoutes.WAKE_WORD to "the Wake Word Center"
            has("voice identity", "voice print") -> CyronRoutes.VOICE_IDENTITY to "Voice Identity"
            has("voice center", "voice assistant") -> CyronRoutes.VOICE_ASSISTANT to "the Voice Assistant Center"
            has("privacy", "firewall") -> CyronRoutes.PRIVACY to "Privacy and Firewall"
            has("security", "biometric") -> CyronRoutes.SECURITY to "Security"
            has("diagnostics", "diagnostic") -> CyronRoutes.DIAGNOSTICS to "Diagnostics"
            has("settings", "सेटिंग") -> CyronRoutes.SETTINGS to "Settings"
            else -> null
        }
    }

    private fun openAppCommand(text: String, lower: String): String? {
        val verbs = listOf(
            "open", "launch", "start", "kholo", "khol do", "khol", "chalu karo",
            "खोलो", "खोल दो", "चालू करो", "चालू", "शुरू करो",
        )
        val hit = verbs.firstOrNull { lower.contains(it) } ?: return null
        // Navigation phrases are handled earlier; do not treat them as apps.
        if (navigationRoute(lower) != null) return null
        val cleaned = lower.replace(hit, " ")
            .replace(" app", " ")
            .replace("ऐप", " ")
            .trim()
        if (cleaned.length < 2) return null
        return cleaned
    }

    private fun rememberCommand(text: String): Pair<String, String>? {
        val lower = text.lowercase(Locale.US)
        val prefixes = listOf("remember that ", "remember ", "yaad rakho ki ", "yaad rakho ", "याद रखो कि ", "याद रखो ")
        val prefix = prefixes.firstOrNull { lower.startsWith(it) } ?: return null
        val body = text.substring(prefix.length).trim()
        if (body.isEmpty()) return null
        val separators = listOf(" is ", " = ", " hai ", " हैं ", " means ")
        val separator = separators.firstOrNull { body.contains(it, ignoreCase = true) } ?: return null
        val index = body.indexOf(separator, ignoreCase = true)
        val key = body.substring(0, index).trim()
        val value = body.substring(index + separator.length).trim()
        if (key.isEmpty() || value.isEmpty()) return null
        return key to value
    }

    private fun recallCommand(lower: String): String? {
        val patterns = listOf(
            "what is my ",
            "what's my ",
            "mera ",
            "meri ",
            "मेरा ",
            "मेरी ",
        )
        val prefix = patterns.firstOrNull { lower.startsWith(it) } ?: return null
        val key = lower.removePrefix(prefix)
            .replace("?", " ")
            .replace("kya hai", " ")
            .replace("क्या है", " ")
            .trim()
        return key.ifBlank { null }
    }

    private fun messageDraft(text: String, lower: String): MessageDraft? {
        val isWhatsApp = lower.contains("whatsapp") || lower.contains("व्हाट्सएप")
        val isSms = lower.contains("sms") || lower.contains("message") || lower.contains("संदेश") ||
            lower.contains("msg")
        if (!isWhatsApp && !isSms) return null
        if (!lower.contains("send") && !lower.contains("bhejo") && !lower.contains("भेजो") &&
            !lower.contains("draft") && !lower.contains("likho")
        ) {
            return null
        }

        val channel = if (isWhatsApp) MessageChannel.WHATSAPP else MessageChannel.SMS
        val source = extractAfter(
            text,
            listOf("send whatsapp to", "whatsapp to", "send message to", "message to", "send sms to", "sms to"),
        )
        if (source.isBlank()) return null

        val splitWords = listOf(" saying ", " that says ", " bol do ", " keh do ", " likh do ", " message ")
        val split = splitWords.firstOrNull { source.contains(it, ignoreCase = true) }
        val splitIndex = split?.let { source.indexOf(it, ignoreCase = true) } ?: -1
        val recipient = if (splitIndex >= 0) source.substring(0, splitIndex).trim() else source.trim()
        val body = if (split != null && splitIndex >= 0) {
            source.substring(splitIndex + split.length).trim()
        } else {
            ""
        }
        if (recipient.isBlank()) return null

        val contact = contacts.search(recipient).firstOrNull()
        val number = contact?.number ?: recipient.filter { it.isDigit() || it == '+' }.ifBlank { return null }
        if (body.isBlank()) return null

        return MessageDraft(
            recipientName = contact?.name.orEmpty(),
            recipientNumber = number,
            body = body,
            channel = channel,
        )
    }

    private fun extractAfter(text: String, needles: List<String>): String {
        val lower = text.lowercase(Locale.US)
        val hit = needles.firstOrNull { lower.contains(it) } ?: return ""
        val index = lower.indexOf(hit)
        return text.substring(index + hit.length)
            .trim()
            .trim('.', ',', '?', '!')
    }

    private fun looksLikeMath(text: String): Boolean {
        if (!text.any(Char::isDigit)) return false
        return text.any { it in "+-*/x×÷%" } &&
            text.count { it.isDigit() } >= 1 &&
            !text.contains("alarm", true) && !text.contains("timer", true)
    }
}
