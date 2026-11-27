package com.cyron.MemoryEngine

import android.content.Context
import android.util.Base64
import com.cyron.DeviceControlEngine.AlarmScheduler
import com.cyron.LoggingEngine.LogCategory
import com.cyron.LoggingEngine.LoggingEngine
import com.cyron.SecurityEngine.KeystoreVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.security.SecureRandom

/**
 * The 32-byte SQLCipher passphrase is generated once on-device and stored
 * encrypted by the Android Keystore. Losing the Keystore entry (for example
 * after a factory reset) makes the database unreadable, by design.
 */
class MemoryKeyProvider(private val vault: KeystoreVault) {

    fun passphrase(): ByteArray {
        val stored = vault.getString(KEY)
        if (stored != null) {
            val decoded = runCatching { Base64.decode(stored, Base64.NO_WRAP) }.getOrNull()
            if (decoded != null && decoded.size == PASSPHRASE_BYTES) return decoded
        }
        val fresh = ByteArray(PASSPHRASE_BYTES).also { SecureRandom().nextBytes(it) }
        vault.putString(KEY, Base64.encodeToString(fresh, Base64.NO_WRAP))
        return fresh
    }

    private companion object {
        const val KEY = "cyron_memory_db_key_v1"
        const val PASSPHRASE_BYTES = 32
    }
}

/**
 * CYRON Memory Center: encrypted local Room database for personal facts, notes,
 * reminders, alarms, timers, calendar events, calculator and translation
 * history, custom voice shortcuts and conversation history.
 */
class MemoryEngine(
    context: Context,
    vault: KeystoreVault,
    private val loggingEngine: LoggingEngine,
    private val alarmScheduler: AlarmScheduler = AlarmScheduler(context.applicationContext),
) {

    private val appContext = context.applicationContext
    private val keyProvider = MemoryKeyProvider(vault)

    val calculator = OfflineCalculator()
    val translator = OfflineTranslator()

    @Volatile
    private var database: CyronMemoryDatabase? = null

    private fun db(): CyronMemoryDatabase = synchronized(this) {
        database ?: CyronMemoryDatabase.build(appContext, keyProvider.passphrase()).also { opened ->
            database = opened
            loggingEngine.log(LogCategory.SYSTEM, "Encrypted memory database opened (SQLCipher)")
        }
    }

    private val dao: MemoryDao get() = db().dao()

    // ------------------------------------------------------------------ flows
    val facts: Flow<List<MemoryFactEntity>> get() = dao.facts()
    val notes: Flow<List<NoteEntity>> get() = dao.notes()
    val reminders: Flow<List<ReminderEntity>> get() = dao.reminders()
    val alarms: Flow<List<AlarmEntity>> get() = dao.alarms()
    val timers: Flow<List<TimerEntity>> get() = dao.timers()
    val calendarEvents: Flow<List<CalendarEventEntity>> get() = dao.calendarEvents()
    val calcHistory: Flow<List<CalcHistoryEntity>> get() = dao.calcHistory()
    val translationHistory: Flow<List<TranslationEntity>> get() = dao.translationHistory()
    val voiceShortcuts: Flow<List<VoiceShortcutEntity>> get() = dao.voiceShortcuts()
    val conversation: Flow<List<ConversationEntity>> get() = dao.conversation()

    // ------------------------------------------------------------------ facts
    suspend fun rememberFact(key: String, value: String): Long = io {
        val id = dao.insertFact(MemoryFactEntity(key = key.trim(), value = value.trim()))
        loggingEngine.log(LogCategory.SETTINGS, "Memory fact stored: ${key.trim()}")
        id
    }

    suspend fun searchFacts(query: String): List<MemoryFactEntity> = io { dao.searchFacts(query) }

    /** Newest facts, used to ground local AI replies without a keyword hit. */
    suspend fun recentFacts(limit: Int = 12): List<MemoryFactEntity> = io { dao.recentFacts(limit) }

    suspend fun deleteFact(id: Long) = io { dao.deleteFact(id) }

    // ------------------------------------------------------------------ notes
    suspend fun saveNote(note: NoteEntity): Long = io {
        dao.upsertNote(note.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteNote(id: Long) = io { dao.deleteNote(id) }

    // -------------------------------------------------------------- reminders
    suspend fun addReminder(title: String, dueAt: Long): Long = io {
        dao.insertReminder(ReminderEntity(title = title.trim(), dueAt = dueAt))
    }

    suspend fun completeReminder(id: Long, completed: Boolean) = io {
        dao.setReminderCompleted(id, completed)
    }

    suspend fun deleteReminder(id: Long) = io { dao.deleteReminder(id) }

    // ----------------------------------------------------------------- alarms
    suspend fun addAlarm(label: String, hour: Int, minute: Int): Long = io {
        val id = dao.insertAlarm(AlarmEntity(label = label.trim(), hour = hour, minute = minute))
        alarmScheduler.scheduleAlarm(id, label.trim(), hour, minute)
        loggingEngine.log(
            LogCategory.SYSTEM,
            "Alarm scheduled with AlarmManager (%02d:%02d)".format(hour, minute),
        )
        id
    }

    suspend fun setAlarmEnabled(id: Long, enabled: Boolean) = io {
        dao.setAlarmEnabled(id, enabled)
        val alarm = dao.alarm(id)
        if (enabled && alarm != null) {
            alarmScheduler.scheduleAlarm(alarm.id, alarm.label, alarm.hour, alarm.minute)
        } else {
            alarmScheduler.cancelAlarm(id)
        }
    }

    suspend fun deleteAlarm(id: Long) = io {
        alarmScheduler.cancelAlarm(id)
        dao.deleteAlarm(id)
    }

    // ----------------------------------------------------------------- timers
    suspend fun addTimer(label: String, durationSeconds: Int): Long = io {
        val id = dao.insertTimer(
            TimerEntity(
                label = label.trim(),
                durationSeconds = durationSeconds,
                running = true,
            ),
        )
        alarmScheduler.scheduleTimer(id, label.trim(), durationSeconds)
        loggingEngine.log(LogCategory.SYSTEM, "Timer scheduled with AlarmManager (${durationSeconds}s)")
        id
    }

    suspend fun setTimerRunning(id: Long, running: Boolean) = io {
        dao.setTimerRunning(id, running)
        val timer = dao.timer(id)
        if (running && timer != null) {
            val elapsed = (System.currentTimeMillis() - timer.startedAt) / 1000
            val remaining = (timer.durationSeconds - elapsed).toInt().coerceAtLeast(1)
            alarmScheduler.scheduleTimer(id, timer.label, remaining)
        } else {
            alarmScheduler.cancelTimer(id)
        }
    }

    suspend fun deleteTimer(id: Long) = io {
        alarmScheduler.cancelTimer(id)
        dao.deleteTimer(id)
    }

    /** Called when an AlarmManager timer actually rings, so the UI stops showing it as running. */
    suspend fun markTimerFired(id: Long) = io {
        dao.setTimerRunning(id, false)
        loggingEngine.log(LogCategory.SYSTEM, "Timer $id fired and was marked stopped")
    }

    /**
     * Re-arms everything Android forgot across a reboot: enabled alarms are
     * scheduled for their next occurrence, running timers keep only their
     * remaining time, and timers whose deadline passed while the phone was off
     * are marked stopped instead of ringing immediately.
     *
     * Returns how many events were re-armed.
     */
    suspend fun reschedulePendingEvents(): Int = io {
        val alarms = dao.enabledAlarms()
        alarms.forEach { alarm ->
            alarmScheduler.scheduleAlarm(alarm.id, alarm.label, alarm.hour, alarm.minute)
        }

        val timers = dao.runningTimers()
        var restoredTimers = 0
        timers.forEach { timer ->
            val elapsedSeconds = (System.currentTimeMillis() - timer.startedAt) / 1000
            val remaining = timer.durationSeconds - elapsedSeconds
            if (remaining > 0) {
                alarmScheduler.scheduleTimer(timer.id, timer.label, remaining.toInt())
                restoredTimers++
            } else {
                dao.setTimerRunning(timer.id, false)
            }
        }

        val total = alarms.size + restoredTimers
        if (total > 0 || timers.isNotEmpty()) {
            loggingEngine.log(
                LogCategory.SYSTEM,
                "AlarmManager restored after boot: ${alarms.size} alarm(s), $restoredTimers timer(s)",
            )
        }
        total
    }

    // ---------------------------------------------------------------- calendar
    suspend fun addCalendarEvent(
        title: String,
        location: String,
        startAt: Long,
        endAt: Long,
        notes: String = "",
    ): Long = io {
        dao.insertCalendarEvent(
            CalendarEventEntity(
                title = title.trim(),
                location = location.trim(),
                startAt = startAt,
                endAt = endAt,
                notes = notes.trim(),
            ),
        )
    }

    suspend fun deleteCalendarEvent(id: Long) = io { dao.deleteCalendarEvent(id) }

    // ------------------------------------------------------------- calculator
    suspend fun calculate(expression: String): OfflineCalculator.Result {
        val result = calculator.evaluate(expression)
        if (result.value != null) {
            io { dao.insertCalc(CalcHistoryEntity(expression = result.expression, result = result.formatted)) }
        }
        return result
    }

    suspend fun clearCalcHistory() = io { dao.clearCalcHistory() }

    // ------------------------------------------------------------ translation
    suspend fun translate(text: String, direction: OfflineTranslator.Direction): OfflineTranslator.Result {
        val result = translator.translate(text, direction)
        if (result.output.isNotBlank() && result.output != result.input) {
            io {
                dao.insertTranslation(
                    TranslationEntity(
                        sourceText = result.input,
                        translatedText = result.output,
                        sourceLang = direction.sourceLang,
                        targetLang = direction.targetLang,
                    ),
                )
            }
        }
        return result
    }

    suspend fun clearTranslationHistory() = io { dao.clearTranslationHistory() }

    // --------------------------------------------------------------- shortcuts
    suspend fun addVoiceShortcut(phrase: String, action: String, payload: String = ""): Long = io {
        dao.insertShortcut(
            VoiceShortcutEntity(
                phrase = phrase.trim(),
                action = action,
                payload = payload.trim(),
            ),
        )
    }

    suspend fun setShortcutEnabled(id: Long, enabled: Boolean) = io { dao.setShortcutEnabled(id, enabled) }

    suspend fun deleteShortcut(id: Long) = io { dao.deleteShortcut(id) }

    // ------------------------------------------------------------- conversation
    suspend fun recordTurn(role: String, text: String) = io {
        dao.insertConversationTurn(ConversationEntity(role = role, text = text.trim()))
    }

    /** Oldest-first turns for prompt grounding (the DAO returns newest first). */
    suspend fun recentTurns(limit: Int = 12): List<ConversationEntity> =
        io { dao.recentTurns(limit).asReversed() }

    suspend fun clearConversation() = io { dao.clearConversation() }

    fun close() {
        synchronized(this) {
            database?.close()
            database = null
        }
    }

    private suspend fun <T> io(block: suspend () -> T): T = withContext(Dispatchers.IO) { block() }
}
