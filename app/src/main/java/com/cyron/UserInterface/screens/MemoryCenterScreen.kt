package com.cyron.UserInterface.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cyron.CyronCore.CyronContainer
import com.cyron.MemoryEngine.OfflineTranslator
import com.cyron.UserInterface.components.CyronConfirmDialog
import com.cyron.UserInterface.components.CyronTextInputDialog
import com.cyron.UserInterface.components.CyronTopBar
import com.cyron.UserInterface.components.CyronTwoFieldDialog
import com.cyron.UserInterface.components.GhostButton
import com.cyron.UserInterface.components.NeonButton
import com.cyron.UserInterface.components.SectionCard
import com.cyron.UserInterface.theme.AmoledBlack
import com.cyron.UserInterface.theme.BorderSubtle
import com.cyron.UserInterface.theme.NeonCyan
import com.cyron.UserInterface.theme.NeonMagenta
import com.cyron.UserInterface.theme.NeonViolet
import com.cyron.UserInterface.theme.SignalGreen
import com.cyron.UserInterface.theme.SurfaceElevated
import com.cyron.UserInterface.theme.TextMuted
import com.cyron.UserInterface.theme.TextPrimary
import com.cyron.UserInterface.theme.TextSecondary
import com.cyron.UserInterface.viewmodel.CyronViewModelFactory
import com.cyron.UserInterface.viewmodel.MemoryCenterViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class MemoryDialog { FACT, NOTE, REMINDER, ALARM, TIMER, EVENT, SHORTCUT }

@Composable
fun MemoryCenterScreen(container: CyronContainer, onBack: () -> Unit) {
    val viewModel: MemoryCenterViewModel = viewModel(
        factory = CyronViewModelFactory(container),
        key = "memory_center",
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<MemoryDialog?>(null) }
    var showClearConversation by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AmoledBlack)
            .verticalScroll(rememberScrollState())
            .systemBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        CyronTopBar(
            title = "Memory Center",
            subtitle = "SQLCipher-encrypted · key wrapped by the Android Keystore",
            onBack = onBack,
        )
        Spacer(Modifier.height(8.dp))

        // ------------------------------------------------------------ calculator
        SectionCard(title = "Offline calculator", accent = NeonCyan) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Calculate, null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(
                    text = "Works with + − × ÷ % ^ and brackets",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                )
            }
            Spacer(Modifier.height(8.dp))
            MemoryField(
                value = state.calculatorInput,
                onValueChange = viewModel::setCalculatorInput,
                label = "Expression",
                hint = "(120 * 3) / 4",
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NeonButton(text = "Calculate", onClick = viewModel::calculate)
                GhostButton(
                    text = "Clear history",
                    onClick = viewModel::clearCalcHistory,
                    icon = Icons.Rounded.Delete,
                    accent = TextSecondary,
                )
            }
            if (state.calculatorResult.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "= ${state.calculatorResult}",
                    style = MaterialTheme.typography.headlineSmall,
                    color = SignalGreen,
                )
            }
            if (state.calculatorError != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = state.calculatorError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = NeonMagenta,
                )
            }
            state.calcHistory.take(5).forEach { entry ->
                Text(
                    text = "${entry.expression} = ${entry.result}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // ----------------------------------------------------------- translation
        SectionCard(title = "Offline translation", accent = NeonViolet) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Translate, null, tint = NeonViolet, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(
                    text = if (state.direction == OfflineTranslator.Direction.EN_TO_HI) "English → Hindi" else "Hindi → English",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.weight(1f),
                )
                GhostButton(text = "Swap", onClick = viewModel::toggleDirection, accent = NeonViolet)
            }
            Spacer(Modifier.height(8.dp))
            MemoryField(
                value = state.translationInput,
                onValueChange = viewModel::setTranslationInput,
                label = "Text",
                hint = "good morning",
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NeonButton(text = "Translate", onClick = viewModel::translate, accent = NeonViolet)
                GhostButton(
                    text = "Clear history",
                    onClick = viewModel::clearTranslationHistory,
                    accent = TextSecondary,
                )
            }
            if (state.translationOutput.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = state.translationOutput,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                )
                if (state.translationNote.isNotBlank()) {
                    Text(state.translationNote, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                }
            }
            state.translations.take(4).forEach { entry ->
                Text(
                    text = "${entry.sourceText} → ${entry.translatedText}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // ------------------------------------------------------- personal memory
        SectionCard(title = "Personal memory", accent = SignalGreen) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton(
                    text = "Remember a fact",
                    onClick = { dialog = MemoryDialog.FACT },
                    accent = NeonCyan,
                )
            }
            Spacer(Modifier.height(8.dp))
            if (state.facts.isEmpty()) {
                Text("No saved facts yet.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
            state.facts.take(12).forEach { fact ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(fact.key, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                        Text(fact.value, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                    IconButton(onClick = { viewModel.deleteFact(fact.id) }) {
                        Icon(Icons.Rounded.Delete, "Delete", tint = NeonMagenta, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        SectionCard(title = "Notes", accent = NeonCyan) {
            GhostButton(text = "New note", onClick = { dialog = MemoryDialog.NOTE }, accent = NeonCyan)
            Spacer(Modifier.height(8.dp))
            if (state.notes.isEmpty()) {
                Text("No notes yet.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
            state.notes.take(8).forEach { note ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(note.title, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                        Text(
                            note.body,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                            maxLines = 2,
                        )
                    }
                    IconButton(onClick = { viewModel.deleteNote(note.id) }) {
                        Icon(Icons.Rounded.Delete, "Delete", tint = NeonMagenta, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        SectionCard(title = "Reminders, alarms and timers", accent = NeonViolet) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostButton(text = "Reminder", onClick = { dialog = MemoryDialog.REMINDER }, accent = NeonViolet)
                GhostButton(text = "Alarm", onClick = { dialog = MemoryDialog.ALARM }, accent = NeonCyan)
                GhostButton(text = "Timer", onClick = { dialog = MemoryDialog.TIMER }, accent = SignalGreen)
            }
            Spacer(Modifier.height(10.dp))
            state.reminders.take(6).forEach { reminder ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(reminder.title, color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "${formatTime(reminder.dueAt)}${if (reminder.completed) " · done" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (reminder.completed) SignalGreen else TextMuted,
                        )
                    }
                    IconButton(onClick = { viewModel.toggleReminder(reminder.id, !reminder.completed) }) {
                        Text(
                            text = if (reminder.completed) "Undo" else "Done",
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonCyan,
                        )
                    }
                    IconButton(onClick = { viewModel.deleteReminder(reminder.id) }) {
                        Icon(Icons.Rounded.Delete, "Delete", tint = NeonMagenta, modifier = Modifier.size(16.dp))
                    }
                }
            }
            state.alarms.take(6).forEach { alarm ->
                Text(
                    text = "Alarm ${"%02d:%02d".format(alarm.hour, alarm.minute)} · ${alarm.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
            state.timers.take(6).forEach { timer ->
                Text(
                    text = "Timer ${timer.durationSeconds / 60}m · ${timer.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        SectionCard(title = "Calendar", accent = NeonCyan) {
            GhostButton(text = "New event", onClick = { dialog = MemoryDialog.EVENT }, accent = NeonCyan)
            Spacer(Modifier.height(8.dp))
            if (state.events.isEmpty()) {
                Text("No events yet.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
            state.events.take(8).forEach { event ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(event.title, color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                        Text(formatTime(event.startAt), style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                    IconButton(onClick = { viewModel.deleteEvent(event.id) }) {
                        Icon(Icons.Rounded.Delete, "Delete", tint = NeonMagenta, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        SectionCard(title = "Voice shortcuts", accent = SignalGreen) {
            GhostButton(text = "New shortcut", onClick = { dialog = MemoryDialog.SHORTCUT }, accent = SignalGreen)
            Spacer(Modifier.height(8.dp))
            if (state.shortcuts.isEmpty()) {
                Text(
                    "No custom shortcuts yet. For example: “sunset” → open Camera.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
            state.shortcuts.take(8).forEach { shortcut ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("“${shortcut.phrase}”", color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                        Text(shortcut.action, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                    IconButton(onClick = { viewModel.deleteShortcut(shortcut.id) }) {
                        Icon(Icons.Rounded.Delete, "Delete", tint = NeonMagenta, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        SectionCard(
            title = "Conversation history",
            subtitle = "${state.conversation.size} turns stored encrypted on device",
            accent = NeonViolet,
        ) {
            state.conversation.take(8).forEach { turn ->
                Text(
                    text = "${turn.role.uppercase()}: ${turn.text}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (turn.role == "owner") TextPrimary else NeonCyan,
                )
            }
            Spacer(Modifier.height(8.dp))
            GhostButton(
                text = "Clear history",
                onClick = { showClearConversation = true },
                icon = Icons.Rounded.Delete,
                accent = NeonMagenta,
            )
        }

        if (state.message.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(state.message, style = MaterialTheme.typography.bodySmall, color = SignalGreen)
        }
        if (state.error != null) {
            Spacer(Modifier.height(6.dp))
            Text(state.error.orEmpty(), style = MaterialTheme.typography.bodySmall, color = NeonMagenta)
        }

        Spacer(Modifier.height(30.dp))
    }

    when (dialog) {
        MemoryDialog.FACT -> CyronTwoFieldDialog(
            title = "Remember a fact",
            firstLabel = "Key",
            secondLabel = "Value",
            onDismiss = { dialog = null },
            onConfirm = viewModel::rememberFact,
        )

        MemoryDialog.NOTE -> CyronTwoFieldDialog(
            title = "New note",
            firstLabel = "Title",
            secondLabel = "Body",
            onDismiss = { dialog = null },
            onConfirm = viewModel::saveNote,
        )

        MemoryDialog.REMINDER -> CyronTwoFieldDialog(
            title = "New reminder",
            firstLabel = "What should I remember?",
            secondLabel = "Minutes from now",
            onDismiss = { dialog = null },
            onConfirm = { title, minutes ->
                viewModel.addReminder(title, minutes.toIntOrNull() ?: 60)
            },
        )

        MemoryDialog.ALARM -> CyronTextInputDialog(
            title = "New alarm",
            label = "Time as HH:mm",
            initialValue = "07:00",
            supportingText = "Stored offline; CYRON does not create a system alarm clock entry.",
            onDismiss = { dialog = null },
            onConfirm = { value ->
                val parts = value.split(':')
                val hour = parts.getOrNull(0)?.toIntOrNull()
                val minute = parts.getOrNull(1)?.toIntOrNull()
                if (hour != null && minute != null) {
                    viewModel.addAlarm("CYRON alarm", hour.coerceIn(0, 23), minute.coerceIn(0, 59))
                }
            },
        )

        MemoryDialog.TIMER -> CyronTextInputDialog(
            title = "New timer",
            label = "Minutes",
            initialValue = "10",
            onDismiss = { dialog = null },
            onConfirm = { value -> viewModel.addTimer(value.toIntOrNull() ?: 10) },
        )

        MemoryDialog.EVENT -> CyronTextInputDialog(
            title = "New calendar event",
            label = "Title",
            supportingText = "Saved for one hour from now, inside the encrypted memory database.",
            onDismiss = { dialog = null },
            onConfirm = { title -> viewModel.addEvent(title, 1) },
        )

        MemoryDialog.SHORTCUT -> CyronTwoFieldDialog(
            title = "New voice shortcut",
            firstLabel = "Say this phrase",
            secondLabel = "Action (for example: open camera)",
            onDismiss = { dialog = null },
            onConfirm = viewModel::addShortcut,
        )

        null -> Unit
    }

    if (showClearConversation) {
        CyronConfirmDialog(
            title = "Clear conversation history?",
            body = "This permanently deletes every stored turn from the encrypted database.",
            confirmLabel = "Clear",
            accent = NeonMagenta,
            onDismiss = { showClearConversation = false },
            onConfirm = viewModel::clearConversation,
        )
    }
}

@Composable
private fun MemoryField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    hint: String,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text(hint, color = TextMuted) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = NeonCyan,
            unfocusedBorderColor = BorderSubtle,
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            cursorColor = NeonCyan,
            focusedLabelColor = NeonCyan,
            unfocusedLabelColor = TextSecondary,
            focusedContainerColor = SurfaceElevated,
            unfocusedContainerColor = SurfaceElevated,
        ),
    )
}

private fun formatTime(timestamp: Long): String =
    SimpleDateFormat("dd MMM · HH:mm", Locale.getDefault()).format(Date(timestamp))
