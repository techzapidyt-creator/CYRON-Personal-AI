package com.cyron.UserInterface.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyron.CyronCore.CyronContainer
import com.cyron.MemoryEngine.AlarmEntity
import com.cyron.MemoryEngine.CalcHistoryEntity
import com.cyron.MemoryEngine.CalendarEventEntity
import com.cyron.MemoryEngine.ConversationEntity
import com.cyron.MemoryEngine.MemoryFactEntity
import com.cyron.MemoryEngine.NoteEntity
import com.cyron.MemoryEngine.OfflineTranslator
import com.cyron.MemoryEngine.ReminderEntity
import com.cyron.MemoryEngine.TimerEntity
import com.cyron.MemoryEngine.TranslationEntity
import com.cyron.MemoryEngine.VoiceShortcutEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MemoryCenterUiState(
    val facts: List<MemoryFactEntity> = emptyList(),
    val notes: List<NoteEntity> = emptyList(),
    val reminders: List<ReminderEntity> = emptyList(),
    val alarms: List<AlarmEntity> = emptyList(),
    val timers: List<TimerEntity> = emptyList(),
    val events: List<CalendarEventEntity> = emptyList(),
    val calcHistory: List<CalcHistoryEntity> = emptyList(),
    val translations: List<TranslationEntity> = emptyList(),
    val shortcuts: List<VoiceShortcutEntity> = emptyList(),
    val conversation: List<ConversationEntity> = emptyList(),
    val calculatorInput: String = "",
    val calculatorResult: String = "",
    val calculatorError: String? = null,
    val translationInput: String = "",
    val translationOutput: String = "",
    val translationNote: String = "",
    val direction: OfflineTranslator.Direction = OfflineTranslator.Direction.EN_TO_HI,
    val message: String = "",
    val error: String? = null,
)

class MemoryCenterViewModel(private val container: CyronContainer) : ViewModel() {

    private val memory = container.memoryEngine
    private val _state = MutableStateFlow(MemoryCenterUiState())
    val state: StateFlow<MemoryCenterUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch { memory.facts.collect { list -> _state.update { s -> s.copy(facts = list) } } }
        viewModelScope.launch { memory.notes.collect { list -> _state.update { s -> s.copy(notes = list) } } }
        viewModelScope.launch { memory.reminders.collect { list -> _state.update { s -> s.copy(reminders = list) } } }
        viewModelScope.launch { memory.alarms.collect { list -> _state.update { s -> s.copy(alarms = list) } } }
        viewModelScope.launch { memory.timers.collect { list -> _state.update { s -> s.copy(timers = list) } } }
        viewModelScope.launch { memory.calendarEvents.collect { list -> _state.update { s -> s.copy(events = list) } } }
        viewModelScope.launch { memory.calcHistory.collect { list -> _state.update { s -> s.copy(calcHistory = list) } } }
        viewModelScope.launch { memory.translationHistory.collect { list -> _state.update { s -> s.copy(translations = list) } } }
        viewModelScope.launch { memory.voiceShortcuts.collect { list -> _state.update { s -> s.copy(shortcuts = list) } } }
        viewModelScope.launch { memory.conversation.collect { list -> _state.update { s -> s.copy(conversation = list) } } }
    }

    // ------------------------------------------------------------------- facts
    fun rememberFact(key: String, value: String) {
        if (key.isBlank() || value.isBlank()) return
        viewModelScope.launch {
            memory.rememberFact(key, value)
            _state.update { it.copy(message = "Remembered “$key”") }
        }
    }

    fun deleteFact(id: Long) = viewModelScope.launch { memory.deleteFact(id) }

    // ------------------------------------------------------------------- notes
    fun saveNote(title: String, body: String) {
        if (title.isBlank() && body.isBlank()) return
        viewModelScope.launch {
            memory.saveNote(NoteEntity(title = title.ifBlank { "Untitled" }, body = body))
            _state.update { it.copy(message = "Note saved") }
        }
    }

    fun deleteNote(id: Long) = viewModelScope.launch { memory.deleteNote(id) }

    // --------------------------------------------------------------- reminders
    fun addReminder(title: String, minutesFromNow: Int) {
        if (title.isBlank()) return
        viewModelScope.launch {
            memory.addReminder(title, System.currentTimeMillis() + minutesFromNow * 60_000L)
            _state.update { it.copy(message = "Reminder saved") }
        }
    }

    fun toggleReminder(id: Long, completed: Boolean) =
        viewModelScope.launch { memory.completeReminder(id, completed) }

    fun deleteReminder(id: Long) = viewModelScope.launch { memory.deleteReminder(id) }

    // ------------------------------------------------------------------ alarms
    fun addAlarm(label: String, hour: Int, minute: Int) {
        viewModelScope.launch {
            memory.addAlarm(label.ifBlank { "Alarm" }, hour, minute)
            _state.update { it.copy(message = "Alarm saved") }
        }
    }

    fun setAlarmEnabled(id: Long, enabled: Boolean) =
        viewModelScope.launch { memory.setAlarmEnabled(id, enabled) }

    fun deleteAlarm(id: Long) = viewModelScope.launch { memory.deleteAlarm(id) }

    // ------------------------------------------------------------------ timers
    fun addTimer(minutes: Int) {
        viewModelScope.launch {
            memory.addTimer("${minutes}m timer", minutes * 60)
            _state.update { it.copy(message = "Timer saved") }
        }
    }

    fun deleteTimer(id: Long) = viewModelScope.launch { memory.deleteTimer(id) }

    // ---------------------------------------------------------------- calendar
    fun addEvent(title: String, hoursFromNow: Int) {
        if (title.isBlank()) return
        viewModelScope.launch {
            val start = System.currentTimeMillis() + hoursFromNow * 3_600_000L
            memory.addCalendarEvent(title, "", start, start + 3_600_000L)
            _state.update { it.copy(message = "Event saved") }
        }
    }

    fun deleteEvent(id: Long) = viewModelScope.launch { memory.deleteCalendarEvent(id) }

    // ---------------------------------------------------------------- shortcuts
    fun addShortcut(phrase: String, action: String) {
        if (phrase.isBlank() || action.isBlank()) return
        viewModelScope.launch {
            memory.addVoiceShortcut(phrase, action)
            _state.update { it.copy(message = "Voice shortcut saved") }
        }
    }

    fun deleteShortcut(id: Long) = viewModelScope.launch { memory.deleteShortcut(id) }

    // -------------------------------------------------------------- calculator
    fun setCalculatorInput(input: String) {
        _state.update { it.copy(calculatorInput = input) }
    }

    fun calculate() {
        val input = _state.value.calculatorInput
        viewModelScope.launch {
            val result = memory.calculate(input)
            _state.update {
                it.copy(
                    calculatorResult = if (result.value != null) result.formatted else "",
                    calculatorError = result.error,
                )
            }
        }
    }

    fun clearCalcHistory() = viewModelScope.launch { memory.clearCalcHistory() }

    // ------------------------------------------------------------- translation
    fun setTranslationInput(input: String) {
        _state.update { it.copy(translationInput = input) }
    }

    fun toggleDirection() {
        _state.update {
            it.copy(
                direction = if (it.direction == OfflineTranslator.Direction.EN_TO_HI) {
                    OfflineTranslator.Direction.HI_TO_EN
                } else {
                    OfflineTranslator.Direction.EN_TO_HI
                },
                translationOutput = "",
                translationNote = "",
            )
        }
    }

    fun translate() {
        val input = _state.value.translationInput
        if (input.isBlank()) return
        viewModelScope.launch {
            val result = memory.translate(input, _state.value.direction)
            _state.update {
                it.copy(
                    translationOutput = result.output,
                    translationNote = result.note.orEmpty(),
                )
            }
        }
    }

    fun clearTranslationHistory() = viewModelScope.launch { memory.clearTranslationHistory() }

    // ------------------------------------------------------------- conversation
    fun clearConversation() = viewModelScope.launch { memory.clearConversation() }
}
