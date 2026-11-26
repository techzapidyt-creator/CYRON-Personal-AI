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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cyron.CyronCore.AppLanguage
import com.cyron.CyronCore.AssistantStatus
import com.cyron.CyronCore.CyronContainer
import com.cyron.UserInterface.components.CyronTopBar
import com.cyron.UserInterface.components.GhostButton
import com.cyron.UserInterface.components.LabelValueRow
import com.cyron.UserInterface.components.MetricBar
import com.cyron.UserInterface.components.NeonButton
import com.cyron.UserInterface.components.SectionCard
import com.cyron.UserInterface.components.StatusPill
import com.cyron.UserInterface.theme.AmoledBlack
import com.cyron.UserInterface.theme.BorderSubtle
import com.cyron.UserInterface.theme.NeonCyan
import com.cyron.UserInterface.theme.NeonMagenta
import com.cyron.UserInterface.theme.NeonViolet
import com.cyron.UserInterface.theme.SignalGreen
import com.cyron.UserInterface.theme.TextMuted
import com.cyron.UserInterface.theme.TextPrimary
import com.cyron.UserInterface.theme.TextSecondary
import com.cyron.UserInterface.viewmodel.CyronViewModelFactory
import com.cyron.UserInterface.viewmodel.VoiceAssistantViewModel

@Composable
fun VoiceAssistantCenterScreen(container: CyronContainer, onBack: () -> Unit) {
    val viewModel: VoiceAssistantViewModel = viewModel(
        factory = CyronViewModelFactory(container),
        key = "voice_assistant",
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    var pitch by remember(state.pitch) { mutableStateOf(state.pitch) }
    var speed by remember(state.speed) { mutableStateOf(state.speed) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AmoledBlack)
            .verticalScroll(rememberScrollState())
            .systemBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        CyronTopBar(
            title = "Voice Assistant",
            subtitle = "Offline ASR · Indian English, Hindi and Hinglish",
            onBack = onBack,
            trailing = { StatusPill(if (state.micOn) AssistantStatus.LISTENING else AssistantStatus.OFFLINE) },
        )

        Spacer(Modifier.height(8.dp))

        SectionCard(title = "Language", accent = NeonCyan) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AppLanguage.entries.forEach { language ->
                    FilterChip(
                        selected = state.language == language,
                        onClick = { viewModel.setLanguage(language) },
                        label = { Text(language.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NeonCyan.copy(alpha = 0.20f),
                            selectedLabelColor = NeonCyan,
                            labelColor = TextSecondary,
                        ),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = when (state.language) {
                    AppLanguage.ENGLISH -> "Replies use en-IN TTS. Pick an English ASR model for recognition."
                    AppLanguage.HINDI -> "Replies use hi-IN TTS. Pick a Hindi-capable ASR model."
                    AppLanguage.HINGLISH -> "Mixed Hindi/English is recognised with a multilingual model and spoken in en-IN."
                },
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
            )
        }

        Spacer(Modifier.height(14.dp))

        SectionCard(title = "Recognition", accent = NeonViolet) {
            LabelValueRow(
                label = "ASR model",
                value = state.asrModelLabel.ifBlank { "None imported" },
                valueColor = if (state.asrModelReady) SignalGreen else NeonMagenta,
            )
            LabelValueRow(label = "Wake word backend", value = state.backendLabel.ifBlank { "Idle" })
            LabelValueRow(
                label = "Session",
                value = when {
                    !state.micOn -> "Microphone off"
                    state.isListening -> "Listening"
                    else -> "Armed"
                },
            )
            Spacer(Modifier.height(10.dp))
            MetricBar(
                label = "Input energy",
                valueText = "${"%.3f".format(state.energy)}",
                progress = (state.energy * 6f).coerceIn(0.02f, 1f),
                accent = NeonViolet,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NeonButton(
                    text = if (state.micOn) "Mic OFF" else "Mic ON",
                    onClick = viewModel::toggleMic,
                    icon = if (state.micOn) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                    accent = if (state.micOn) NeonMagenta else NeonCyan,
                )
                GhostButton(
                    text = "Listen now",
                    onClick = viewModel::listenNow,
                    enabled = state.asrModelReady,
                    icon = Icons.Rounded.GraphicEq,
                    accent = NeonViolet,
                )
            }
            if (!state.asrModelReady) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Import an ASR model in Model Manager to transcribe your voice.",
                    style = MaterialTheme.typography.labelSmall,
                    color = NeonMagenta,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        SectionCard(title = "Last turn", accent = SignalGreen) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(AmoledBlack)
                    .padding(14.dp),
            ) {
                Text("YOU", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text(
                    text = state.lastHeard.ifBlank { "Nothing heard yet" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (state.lastHeard.isBlank()) TextMuted else TextPrimary,
                )
                Spacer(Modifier.height(10.dp))
                Text("CYRON", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text(
                    text = state.reply.ifBlank { "Waiting for a command" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (state.reply.isBlank()) TextMuted else NeonCyan,
                )
            }
            if (state.error != null) {
                Spacer(Modifier.height(8.dp))
                Text(state.error.orEmpty(), style = MaterialTheme.typography.bodySmall, color = NeonMagenta)
            }
        }

        Spacer(Modifier.height(14.dp))

        SectionCard(
            title = "Voice studio",
            subtitle = if (state.ttsModelLabel.isNotBlank()) {
                "Neural voice assigned: ${state.ttsModelLabel}"
            } else {
                "Installed offline Android TTS voices"
            },
            accent = NeonCyan,
        ) {
            if (state.voices.isEmpty()) {
                Text(
                    text = "No offline Android voices detected yet. Install a Hindi or English " +
                        "Text-to-speech engine and reopen this screen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.voices) { voice ->
                        FilterChip(
                            selected = state.voiceName == voice.id,
                            onClick = { viewModel.setVoice(voice.id) },
                            label = { Text(voice.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NeonCyan.copy(alpha = 0.20f),
                                selectedLabelColor = NeonCyan,
                                labelColor = TextSecondary,
                            ),
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Row {
                Text("Pitch", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.weight(1f))
                Text("${"%.2f".format(pitch)}×", color = NeonCyan, style = MaterialTheme.typography.bodySmall)
            }
            Slider(
                value = pitch,
                onValueChange = { pitch = it },
                onValueChangeFinished = { viewModel.setPitch(pitch) },
                valueRange = 0.5f..2f,
                colors = SliderDefaults.colors(
                    thumbColor = NeonCyan,
                    activeTrackColor = NeonCyan,
                    inactiveTrackColor = BorderSubtle,
                ),
            )
            Row {
                Text("Speed", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.weight(1f))
                Text("${"%.2f".format(speed)}×", color = NeonViolet, style = MaterialTheme.typography.bodySmall)
            }
            Slider(
                value = speed,
                onValueChange = { speed = it },
                onValueChangeFinished = { viewModel.setSpeed(speed) },
                valueRange = 0.5f..2f,
                colors = SliderDefaults.colors(
                    thumbColor = NeonViolet,
                    activeTrackColor = NeonViolet,
                    inactiveTrackColor = BorderSubtle,
                ),
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NeonButton(
                    text = "Test voice",
                    onClick = viewModel::testVoice,
                    icon = Icons.Rounded.VolumeUp,
                    accent = NeonCyan,
                )
                GhostButton(
                    text = "Stop",
                    onClick = viewModel::stopSpeaking,
                    icon = Icons.Rounded.Stop,
                    accent = TextSecondary,
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        Text(
            text = "Everything on this screen runs on the phone. The microphone foreground service is the " +
                "only component allowed to capture audio, and it stops instantly from the notification.",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
        )
        Spacer(Modifier.height(30.dp))
    }
}
