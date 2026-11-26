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
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import com.cyron.UserInterface.viewmodel.WakeWordViewModel

@Composable
fun WakeWordCenterScreen(
    container: CyronContainer,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val viewModel: WakeWordViewModel = viewModel(
        factory = CyronViewModelFactory(container),
        key = "wake_word",
    )
    val state by viewModel.state.collectAsStateWithLifecycle()

    var sensitivity by remember(state.sensitivity) { mutableStateOf(state.sensitivity) }
    var cooldown by remember(state.cooldownMs) { mutableStateOf(state.cooldownMs.toFloat()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AmoledBlack)
            .verticalScroll(rememberScrollState())
            .systemBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        CyronTopBar(
            title = "Wake Word Center",
            subtitle = "Dynamic offline wake-word spotting",
            onBack = onBack,
            trailing = {
                StatusPill(if (state.armed) AssistantStatus.LISTENING else AssistantStatus.OFFLINE)
            },
        )

        Spacer(Modifier.height(8.dp))

        SectionCard(title = "Spotter", accent = NeonCyan) {
            LabelValueRow(label = "Wake word", value = state.wakeWord, valueColor = NeonCyan)
            LabelValueRow(label = "Backend", value = state.backend.label, valueColor = NeonViolet)
            LabelValueRow(label = "Armed", value = if (state.armed) "Yes" else "No")
            LabelValueRow(
                label = "False activations filtered",
                value = state.rejected.toString(),
                valueColor = if (state.rejected == 0) TextPrimary else NeonMagenta,
            )
            LabelValueRow(label = "Detections", value = state.detections.toString(), valueColor = SignalGreen)
            Spacer(Modifier.height(10.dp))
            MetricBar(
                label = "Microphone energy",
                valueText = "${"%.3f".format(state.energy)}",
                progress = (state.energy * 6f).coerceIn(0.02f, 1f),
                accent = SignalGreen,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = state.message,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
            if (state.error != null) {
                Spacer(Modifier.height(6.dp))
                Text(state.error.orEmpty(), style = MaterialTheme.typography.bodySmall, color = NeonMagenta)
            }
            if (state.batteryPaused) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Battery rule active: wake word pauses with the screen off unless charging.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        SectionCard(title = "Sensitivity", subtitle = "Higher values catch softer speech and may add false triggers.", accent = NeonViolet) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Sensitivity", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${(sensitivity * 100).toInt()}%",
                    color = NeonCyan,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Slider(
                value = sensitivity,
                onValueChange = { sensitivity = it },
                onValueChangeFinished = { viewModel.setSensitivity(sensitivity) },
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = NeonCyan,
                    activeTrackColor = NeonCyan,
                    inactiveTrackColor = BorderSubtle,
                ),
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Cooldown", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${(cooldown / 1000f)}s",
                    color = NeonViolet,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Slider(
                value = cooldown,
                onValueChange = { cooldown = it },
                onValueChangeFinished = { viewModel.setCooldown(cooldown.toInt()) },
                valueRange = 500f..5000f,
                colors = SliderDefaults.colors(
                    thumbColor = NeonViolet,
                    activeTrackColor = NeonViolet,
                    inactiveTrackColor = BorderSubtle,
                ),
            )
        }

        Spacer(Modifier.height(14.dp))

        SectionCard(title = "Always-on microphone", accent = SignalGreen) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (state.micOn) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                    contentDescription = null,
                    tint = if (state.micOn) SignalGreen else TextMuted,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.size(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = if (state.micOn) "Microphone session active" else "Microphone session off",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                    Text(
                        text = "Runs as a microphone foreground service with a live notification.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                    )
                }
                Switch(
                    checked = state.micOn,
                    onCheckedChange = { viewModel.toggleMic() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = AmoledBlack,
                        checkedTrackColor = SignalGreen,
                        uncheckedTrackColor = BorderSubtle,
                    ),
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Wake word enabled",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = state.enabled,
                    onCheckedChange = viewModel::setEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = AmoledBlack,
                        checkedTrackColor = NeonCyan,
                        uncheckedTrackColor = BorderSubtle,
                    ),
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton(
                    text = "Reset stats",
                    onClick = viewModel::resetStats,
                    icon = Icons.Rounded.RestartAlt,
                    accent = TextSecondary,
                )
                GhostButton(
                    text = "Edit wake word",
                    onClick = onOpenSettings,
                    icon = Icons.Rounded.Settings,
                    accent = NeonCyan,
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        SectionCard(title = "How it works", accent = NeonCyan) {
            Text(
                text = "1 · A Sherpa-ONNX keyword spotter streams 100 ms audio chunks entirely on device " +
                    "and fires the moment your custom wake word appears.\n\n" +
                    "2 · Without a KWS model, CYRON falls back to on-device speech matching on short " +
                    "utterances and fuzzy-compares them with your wake word.\n\n" +
                    "3 · A false-activation filter applies the sensitivity threshold, a cooldown window " +
                    "and a minimum gap so one utterance cannot trigger twice.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }

        Spacer(Modifier.height(20.dp))
        NeonButton(
            text = if (state.micOn) "Stop microphone" else "Start microphone",
            onClick = viewModel::toggleMic,
            icon = if (state.micOn) Icons.Rounded.MicOff else Icons.Rounded.Mic,
            accent = if (state.micOn) NeonMagenta else NeonCyan,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(30.dp))
    }
}
