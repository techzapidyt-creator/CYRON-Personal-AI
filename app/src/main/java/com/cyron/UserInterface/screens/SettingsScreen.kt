package com.cyron.UserInterface.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cyron.CyronCore.AppLanguage
import com.cyron.CyronCore.CyronContainer
import com.cyron.UserInterface.components.CyronTopBar
import com.cyron.UserInterface.components.NeonButton
import com.cyron.UserInterface.components.SectionCard
import com.cyron.UserInterface.theme.AmoledBlack
import com.cyron.UserInterface.theme.BorderSubtle
import com.cyron.UserInterface.theme.NeonCyan
import com.cyron.UserInterface.theme.NeonViolet
import com.cyron.UserInterface.theme.SignalAmber
import com.cyron.UserInterface.theme.SignalGreen
import com.cyron.UserInterface.theme.TextMuted
import com.cyron.UserInterface.theme.TextPrimary
import com.cyron.UserInterface.theme.TextSecondary
import com.cyron.UserInterface.viewmodel.CyronViewModelFactory
import com.cyron.UserInterface.viewmodel.SettingsViewModel
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(container: CyronContainer, onBack: () -> Unit) {
    val viewModel: SettingsViewModel = viewModel(
        factory = CyronViewModelFactory(container),
        key = "settings",
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings = state.settings

    var nameDraft by remember(settings.assistantName) { mutableStateOf(settings.assistantName) }
    var wakeDraft by remember(settings.wakeWord) { mutableStateOf(settings.wakeWord) }
    var pitch by remember(settings.pitch) { mutableFloatStateOf(settings.pitch) }
    var speed by remember(settings.speed) { mutableFloatStateOf(settings.speed) }
    var voiceMenuOpen by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AmoledBlack)
            .verticalScroll(rememberScrollState())
            .systemBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        CyronTopBar(
            title = "Settings",
            subtitle = "Customization centre · stored on device",
            onBack = onBack,
        )
        Spacer(Modifier.height(6.dp))

        SectionCard(
            title = "Assistant identity",
            subtitle = "How CYRON introduces itself and wakes up.",
            accent = NeonCyan,
        ) {
            OutlinedTextField(
                value = nameDraft,
                onValueChange = { nameDraft = it.take(18) },
                label = { Text("Assistant name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = cyronFieldColors(),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { viewModel.setAssistantName(nameDraft) }),
                trailingIcon = {
                    IconButton(onClick = { viewModel.setAssistantName(nameDraft) }) {
                        Icon(Icons.Rounded.Check, contentDescription = "Save name", tint = NeonCyan)
                    }
                },
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = wakeDraft,
                onValueChange = { wakeDraft = it.take(20) },
                label = { Text("Custom wake word") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = cyronFieldColors(),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { viewModel.setWakeWord(wakeDraft) }),
                trailingIcon = {
                    IconButton(onClick = { viewModel.setWakeWord(wakeDraft) }) {
                        Icon(Icons.Rounded.Check, contentDescription = "Save wake word", tint = NeonCyan)
                    }
                },
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Default: CYRON · Saved locally with DataStore",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
            )
        }

        Spacer(Modifier.height(14.dp))

        SectionCard(
            title = "TTS Voice Studio",
            subtitle = if (state.ttsReady) {
                "${state.voices.size} installed offline voices detected"
            } else {
                "Loading installed offline voices…"
            },
            accent = NeonViolet,
        ) {
            val selectedVoice = state.voices.firstOrNull { it.id == settings.voiceName }
            Box(Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { voiceMenuOpen = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    enabled = state.voices.isNotEmpty(),
                ) {
                    Icon(
                        Icons.Rounded.RecordVoiceOver,
                        contentDescription = null,
                        tint = NeonViolet,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = selectedVoice?.label ?: "No offline voice installed",
                        color = TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = TextSecondary)
                }
                DropdownMenu(
                    expanded = voiceMenuOpen,
                    onDismissRequest = { voiceMenuOpen = false },
                ) {
                    state.voices.forEach { voice ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(voice.label, color = TextPrimary)
                                    Text(
                                        text = "${voice.localeLabel} · offline",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted,
                                    )
                                }
                            },
                            onClick = {
                                viewModel.setVoice(voice.id)
                                voiceMenuOpen = false
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Only voices that work without a network connection are listed.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )

            Spacer(Modifier.height(16.dp))
            SliderRow(
                label = "Pitch",
                valueLabel = String.format("%.2fx", pitch),
                value = pitch,
                range = 0.5f..2.0f,
                steps = 14,
                onValueChange = { pitch = it },
                onFinished = { viewModel.setPitch(pitch) },
            )
            SliderRow(
                label = "Speed",
                valueLabel = String.format("%.2fx", speed),
                value = speed,
                range = 0.5f..2.0f,
                steps = 14,
                onValueChange = { speed = it },
                onFinished = { viewModel.setSpeed(speed) },
            )

            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NeonButton(
                    text = if (state.isSpeaking) "Speaking…" else "Test voice",
                    onClick = viewModel::testVoice,
                    icon = Icons.Rounded.PlayArrow,
                    accent = NeonViolet,
                )
                OutlinedButton(
                    onClick = viewModel::stopVoice,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(48.dp),
                ) {
                    Icon(
                        Icons.Rounded.Stop,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Stop", color = TextSecondary)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "\"${container.ttsController.samplePhrase(settings.assistantName, settings.language)}\"",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }

        Spacer(Modifier.height(14.dp))

        SectionCard(
            title = "Language",
            subtitle = "Speech recognition plus assistant replies.",
            accent = SignalGreen,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppLanguage.entries.forEach { language ->
                    LanguageChip(
                        language = language,
                        selected = settings.language == language,
                        onClick = { viewModel.setLanguage(language) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.Language,
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Hinglish uses the English speech model with Devanagari-free replies.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        SectionCard(title = "Voice parameters", accent = NeonCyan) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = NeonCyan,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Pitch ${(settings.pitch * 100).roundToInt()}% · Speed ${(settings.speed * 100).roundToInt()}%",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                    )
                    Text(
                        text = "Applied to every CYRON reply on this device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
        }

        if (state.message != null) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = state.message.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = SignalAmber,
            )
        }

        Spacer(Modifier.height(26.dp))
    }
}

@Composable
private fun SliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit,
    onFinished: () -> Unit,
) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Text(valueLabel, style = MaterialTheme.typography.bodySmall, color = NeonCyan)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onFinished,
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = NeonCyan,
                activeTrackColor = NeonCyan,
                inactiveTrackColor = BorderSubtle,
            ),
        )
    }
}

@Composable
private fun LanguageChip(
    language: AppLanguage,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = if (selected) NeonCyan else TextSecondary
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) NeonCyan.copy(alpha = 0.10f) else Color.Transparent)
            .border(1.dp, if (selected) NeonCyan.copy(alpha = 0.6f) else BorderSubtle, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = language.label,
            style = MaterialTheme.typography.titleMedium,
            color = if (selected) TextPrimary else TextSecondary,
        )
        Text(
            text = when (language) {
                AppLanguage.ENGLISH -> "EN"
                AppLanguage.HINDI -> "हिं"
                AppLanguage.HINGLISH -> "HI/EN"
            },
            style = MaterialTheme.typography.labelSmall,
            color = accent,
        )
    }
}

@Composable
fun cyronFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = NeonCyan,
    unfocusedBorderColor = BorderSubtle,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    cursorColor = NeonCyan,
    focusedLabelColor = NeonCyan,
    unfocusedLabelColor = TextSecondary,
    focusedContainerColor = AmoledBlack,
    unfocusedContainerColor = AmoledBlack,
)
