package com.cyron.MemoryEngine

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow
import net.sqlcipher.database.SupportFactory

@Entity(tableName = "memory_facts")
data class MemoryFactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val key: String,
    val value: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val body: String,
    val pinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val dueAt: Long,
    val completed: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "alarms")
data class AlarmEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val hour: Int,
    val minute: Int,
    val enabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "timers")
data class TimerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val durationSeconds: Int,
    val startedAt: Long = System.currentTimeMillis(),
    val running: Boolean = false,
)

@Entity(tableName = "calendar_events")
data class CalendarEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val location: String = "",
    val startAt: Long,
    val endAt: Long,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "calc_history")
data class CalcHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val expression: String,
    val result: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "translation_history")
data class TranslationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceText: String,
    val translatedText: String,
    val sourceLang: String,
    val targetLang: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "voice_shortcuts")
data class VoiceShortcutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val phrase: String,
    val action: String,
    val payload: String = "",
    val enabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "conversation_turns")
data class ConversationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String,
    val text: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Dao
interface MemoryDao {

    // ------------------------------------------------------------------ facts
    @Query("SELECT * FROM memory_facts ORDER BY updatedAt DESC")
    fun facts(): Flow<List<MemoryFactEntity>>

    @Query("SELECT * FROM memory_facts WHERE `key` LIKE '%' || :query || '%' OR value LIKE '%' || :query || '%' ORDER BY updatedAt DESC")
    suspend fun searchFacts(query: String): List<MemoryFactEntity>

    @Query("SELECT * FROM memory_facts ORDER BY updatedAt DESC LIMIT :limit")
    suspend fun recentFacts(limit: Int): List<MemoryFactEntity>

    @Insert
    suspend fun insertFact(fact: MemoryFactEntity): Long

    @Query("UPDATE memory_facts SET value = :value, updatedAt = :now WHERE id = :id")
    suspend fun updateFact(id: Long, value: String, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM memory_facts WHERE id = :id")
    suspend fun deleteFact(id: Long)

    // ------------------------------------------------------------------ notes
    @Query("SELECT * FROM notes ORDER BY pinned DESC, updatedAt DESC")
    fun notes(): Flow<List<NoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNote(note: NoteEntity): Long

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteNote(id: Long)

    // -------------------------------------------------------------- reminders
    @Query("SELECT * FROM reminders ORDER BY completed ASC, dueAt ASC")
    fun reminders(): Flow<List<ReminderEntity>>

    @Insert
    suspend fun insertReminder(reminder: ReminderEntity): Long

    @Query("UPDATE reminders SET completed = :completed WHERE id = :id")
    suspend fun setReminderCompleted(id: Long, completed: Boolean)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteReminder(id: Long)

    // ----------------------------------------------------------------- alarms
    @Query("SELECT * FROM alarms ORDER BY hour ASC, minute ASC")
    fun alarms(): Flow<List<AlarmEntity>>

    @Insert
    suspend fun insertAlarm(alarm: AlarmEntity): Long

    @Query("SELECT * FROM alarms WHERE id = :id")
    suspend fun alarm(id: Long): AlarmEntity?

    @Query("SELECT * FROM alarms WHERE enabled = 1")
    suspend fun enabledAlarms(): List<AlarmEntity>

    @Query("UPDATE alarms SET enabled = :enabled WHERE id = :id")
    suspend fun setAlarmEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM alarms WHERE id = :id")
    suspend fun deleteAlarm(id: Long)

    // ----------------------------------------------------------------- timers
    @Query("SELECT * FROM timers ORDER BY startedAt DESC")
    fun timers(): Flow<List<TimerEntity>>

    @Insert
    suspend fun insertTimer(timer: TimerEntity): Long

    @Query("SELECT * FROM timers WHERE id = :id")
    suspend fun timer(id: Long): TimerEntity?

    @Query("SELECT * FROM timers WHERE running = 1")
    suspend fun runningTimers(): List<TimerEntity>

    @Query("UPDATE timers SET running = :running WHERE id = :id")
    suspend fun setTimerRunning(id: Long, running: Boolean)

    @Query("DELETE FROM timers WHERE id = :id")
    suspend fun deleteTimer(id: Long)

    // ---------------------------------------------------------------- calendar
    @Query("SELECT * FROM calendar_events ORDER BY startAt ASC")
    fun calendarEvents(): Flow<List<CalendarEventEntity>>

    @Insert
    suspend fun insertCalendarEvent(event: CalendarEventEntity): Long

    @Query("DELETE FROM calendar_events WHERE id = :id")
    suspend fun deleteCalendarEvent(id: Long)

    // ------------------------------------------------------------ calculators
    @Query("SELECT * FROM calc_history ORDER BY createdAt DESC LIMIT 60")
    fun calcHistory(): Flow<List<CalcHistoryEntity>>

    @Insert
    suspend fun insertCalc(entry: CalcHistoryEntity): Long

    @Query("DELETE FROM calc_history")
    suspend fun clearCalcHistory()

    // ------------------------------------------------------------- translation
    @Query("SELECT * FROM translation_history ORDER BY createdAt DESC LIMIT 60")
    fun translationHistory(): Flow<List<TranslationEntity>>

    @Insert
    suspend fun insertTranslation(entry: TranslationEntity): Long

    @Query("DELETE FROM translation_history")
    suspend fun clearTranslationHistory()

    // --------------------------------------------------------------- shortcuts
    @Query("SELECT * FROM voice_shortcuts ORDER BY createdAt DESC")
    fun voiceShortcuts(): Flow<List<VoiceShortcutEntity>>

    @Insert
    suspend fun insertShortcut(shortcut: VoiceShortcutEntity): Long

    @Query("UPDATE voice_shortcuts SET enabled = :enabled WHERE id = :id")
    suspend fun setShortcutEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM voice_shortcuts WHERE id = :id")
    suspend fun deleteShortcut(id: Long)

    // ------------------------------------------------------------- conversation
    @Query("SELECT * FROM conversation_turns ORDER BY createdAt DESC LIMIT 200")
    fun conversation(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversation_turns ORDER BY createdAt DESC LIMIT :limit")
    suspend fun recentTurns(limit: Int): List<ConversationEntity>

    @Insert
    suspend fun insertConversationTurn(turn: ConversationEntity): Long

    @Query("DELETE FROM conversation_turns")
    suspend fun clearConversation()
}

/**
 * Room database opened over SQLCipher. The passphrase is 32 random bytes
 * generated once and wrapped by the Android Keystore (see
 * [com.cyron.SecurityEngine.KeystoreVault]), so the database file is unreadable
 * outside this app even with root access to the raw bytes.
 */
@Database(
    entities = [
        MemoryFactEntity::class,
        NoteEntity::class,
        ReminderEntity::class,
        AlarmEntity::class,
        TimerEntity::class,
        CalendarEventEntity::class,
        CalcHistoryEntity::class,
        TranslationEntity::class,
        VoiceShortcutEntity::class,
        ConversationEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class CyronMemoryDatabase : RoomDatabase() {

    abstract fun dao(): MemoryDao

    companion object {
        fun build(context: Context, passphrase: ByteArray): CyronMemoryDatabase {
            runCatching { System.loadLibrary("sqlcipher") }
            val factory = SupportFactory(passphrase)
            return Room.databaseBuilder(
                context.applicationContext,
                CyronMemoryDatabase::class.java,
                "cyron_memory.db",
            )
                .openHelperFactory(factory)
                .fallbackToDestructiveMigration()
                .build()
        }
    }
}
