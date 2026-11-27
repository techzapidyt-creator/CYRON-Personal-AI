package com.cyron.UserInterface.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cyron.CyronCore.AssistantStatus
import com.cyron.CyronCore.CyronContainer
import com.cyron.CyronCore.LocalizedCopy
import com.cyron.PrivacyEngine.NetworkMode
import com.cyron.UserInterface.components.GhostButton
import com.cyron.UserInterface.components.LabelValueRow
import com.cyron.UserInterface.components.MetricBar
import com.cyron.UserInterface.components.QuickChip
import com.cyron.UserInterface.components.SectionCard
import com.cyron.UserInterface.components.StatusPill
import com.cyron.UserInterface.components.VoiceOrb
import com.cyron.UserInterface.theme.AmoledBlack
import com.cyron.UserInterface.theme.NeonCyan
import com.cyron.UserInterface.theme.NeonMagenta
import com.cyron.UserInterface.theme.NeonViolet
import com.cyron.UserInterface.theme.SignalGreen
import com.cyron.UserInterface.theme.SurfaceElevated
import com.cyron.UserInterface.theme.TextMuted
import com.cyron.UserInterface.theme.TextPrimary
import com.cyron.UserInterface.theme.TextSecondary
import com.cyron.UserInterface.viewmodel.CyronViewModelFactory
import com.cyron.UserInterface.viewmodel.DashboardViewModel

@Composable
fun DashboardScreen(
    container: CyronContainer,
    onOpenSettings: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenSecurity: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenWakeWord: () -> Unit,
    onOpenVoiceIdentity: () -> Unit,
    onOpenVoiceAssistant: () -> Unit,
    onOpenDeviceCenter: () -> Unit,
    onOpenCommunication: () -> Unit,
    onOpenFiles: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenAICenter: () -> Unit,
    onOpenAIChat: () -> Unit,
    onOpenAIPersonas: () -> Unit,
    onOpenAIPlanner: () -> Unit,
) {
    val viewModel: DashboardViewModel = viewModel(
        factory = CyronViewModelFactory(container),
        key = "dashboard",
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> if (granted) viewModel.toggleListening() }

    fun onOrbTap() {
        val granted = androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.toggleListening()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AmoledBlack)
            .verticalScroll(rememberScrollState())
            .systemBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = state.assistantName,
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "WAKE WORD · ${state.wakeWord.uppercase()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = NeonCyan,
                )
            }
            StatusPill(state.status)
        }

        Spacer(Modifier.height(20.dp))

        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            VoiceOrb(status = state.status, onClick = ::onOrbTap)
        }

        Spacer(Modifier.height(12.dp))
        Text(
            text = state.greeting,
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = LocalizedCopy.offline(state.language),
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
        ) {
            StatusPill(AssistantStatus.VOICE_VERIFIED)
            Spacer(Modifier.width(8.dp))
            StatusPill(AssistantStatus.EXECUTING)
        }

        Spacer(Modifier.height(22.dp))

        SectionCard(
            title = LocalizedCopy.transcript(state.language),
            subtitle = if (state.isListening) {
                LocalizedCopy.listening(state.language)
            } else {
                LocalizedCopy.speakerHint(state.language)
            },
            accent = if (state.isListening) NeonCyan else NeonViolet,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(AmoledBlack)
                    .padding(14.dp),
            ) {
                Text(
                    text = state.displayTranscript.ifBlank {
                        "Say “${state.wakeWord}” or tap the orb to begin. Everything is transcribed on device."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (state.displayTranscript.isBlank()) TextMuted else TextPrimary,
                )
            }
            if (state.error != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = state.error.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = NeonMagenta,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton(
                    text = "Clear",
                    onClick = viewModel::clearTranscript,
                    icon = Icons.Rounded.DeleteSweep,
                    accent = TextSecondary,
                )
                GhostButton(
                    text = "Speak status",
                    onClick = viewModel::speakStatus,
                    icon = Icons.Rounded.GraphicEq,
                    accent = NeonCyan,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        SectionCard(title = "Device pulse", accent = SignalGreen) {
            MetricBar(
                label = "RAM used",
                valueText = "${state.stats.ramUsedMb} / ${state.stats.ramTotalMb} MB",
                progress = state.stats.ramPercent,
                accent = NeonCyan,
            )
            Spacer(Modifier.height(14.dp))
            MetricBar(
                label = "Battery",
                valueText = "${state.stats.batteryPercent}%" + if (state.stats.isCharging) " · charging" else "",
                progress = state.stats.batteryPercent / 100f,
                accent = SignalGreen,
            )
            Spacer(Modifier.height(12.dp))
            LabelValueRow(label = "Hotword engine", value = state.hotwordSupport.label, valueColor = NeonViolet)
            LabelValueRow(label = "Network posture", value = NetworkMode.OFFLINE.title, valueColor = NeonCyan)
            LabelValueRow(label = "Device", value = state.deviceName.ifBlank { "Detecting…" })
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.Memory,
                    contentDescription = null,
                    tint = NeonCyan,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Refreshes every 3 seconds",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                )
                Spacer(Modifier.weight(1f))
                Icon(
                    Icons.Rounded.BatteryChargingFull,
                    contentDescription = null,
                    tint = SignalGreen,
                    modifier = Modifier.size(14.dp),
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        Text(
            text = LocalizedCopy.quickActions(state.language).uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
        )
        Spacer(Modifier.height(10.dp))
        val quickActions = listOf(
            QuickAction("Diagnostics", Icons.Rounded.Science, NeonCyan, onOpenDiagnostics),
            QuickAction("Voice studio", Icons.Rounded.Settings, NeonViolet, onOpenSettings),
            QuickAction("Firewall", Icons.Rounded.NetworkCheck, SignalGreen, onOpenPrivacy),
            QuickAction("Security", Icons.Rounded.Shield, NeonMagenta, onOpenSecurity),
            QuickAction("Lock CYRON", Icons.Rounded.Lock, TextSecondary, onOpenSecurity),
            QuickAction("Models", Icons.Rounded.FolderOpen, NeonCyan, onOpenModels),
            QuickAction("Wake word", Icons.Rounded.Mic, NeonViolet, onOpenWakeWord),
            QuickAction("Voice ID", Icons.Rounded.Fingerprint, SignalGreen, onOpenVoiceIdentity),
            QuickAction("Assistant", Icons.Rounded.GraphicEq, NeonMagenta, onOpenVoiceAssistant),
            QuickAction("Device", Icons.Rounded.PhoneAndroid, NeonCyan, onOpenDeviceCenter),
            QuickAction("Comms", Icons.Rounded.Message, SignalGreen, onOpenCommunication),
            QuickAction("Files", Icons.Rounded.Folder, NeonViolet, onOpenFiles),
            QuickAction("Memory", Icons.Rounded.Psychology, NeonMagenta, onOpenMemory),
            QuickAction("AI core", Icons.Rounded.AutoAwesome, NeonCyan, onOpenAICenter),
            QuickAction("AI chat", Icons.Rounded.Chat, NeonViolet, onOpenAIChat),
            QuickAction("Persona", Icons.Rounded.Psychology, SignalGreen, onOpenAIPersonas),
            QuickAction("Planner", Icons.Rounded.List, NeonMagenta, onOpenAIPlanner),
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(quickActions) { action ->
                QuickChip(
                    icon = action.icon,
                    label = action.label,
                    accent = action.accent,
                    onClick = action.onClick,
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SurfaceElevated)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Shield, contentDescription = null, tint = SignalGreen, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                text = "Offline-first: no OkHttp request leaves this phone until you approve it.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
        Spacer(Modifier.height(26.dp))
    }
}

private data class QuickAction(
    val label: String,
    val icon: ImageVector,
    val accent: androidx.compose.ui.graphics.Color,
    val onClick: () -> Unit,
)
