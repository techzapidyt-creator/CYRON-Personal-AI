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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cyron.CyronCore.CyronContainer
import com.cyron.PrivacyEngine.AuditDecision
import com.cyron.PrivacyEngine.NetworkAuditEntry
import com.cyron.PrivacyEngine.NetworkMode
import com.cyron.UserInterface.components.CyronTopBar
import com.cyron.UserInterface.components.DecisionBadge
import com.cyron.UserInterface.components.GhostButton
import com.cyron.UserInterface.components.NeonButton
import com.cyron.UserInterface.components.SectionCard
import com.cyron.UserInterface.theme.AmoledBlack
import com.cyron.UserInterface.theme.BorderSubtle
import com.cyron.UserInterface.theme.NeonCyan
import com.cyron.UserInterface.theme.NeonMagenta
import com.cyron.UserInterface.theme.NeonViolet
import com.cyron.UserInterface.theme.SignalAmber
import com.cyron.UserInterface.theme.SignalGreen
import com.cyron.UserInterface.theme.SignalRed
import com.cyron.UserInterface.theme.SurfaceElevated
import com.cyron.UserInterface.theme.TextMuted
import com.cyron.UserInterface.theme.TextPrimary
import com.cyron.UserInterface.theme.TextSecondary
import com.cyron.UserInterface.viewmodel.CyronViewModelFactory
import com.cyron.UserInterface.viewmodel.PrivacyViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PrivacyScreen(container: CyronContainer, onBack: () -> Unit) {
    val viewModel: PrivacyViewModel = viewModel(
        factory = CyronViewModelFactory(container),
        key = "privacy",
    )
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AmoledBlack)
            .verticalScroll(rememberScrollState())
            .systemBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        CyronTopBar(
            title = "Privacy firewall",
            subtitle = "Option B · offline by default, owner-approved requests",
            onBack = onBack,
        )
        Spacer(Modifier.height(6.dp))

        SectionCard(
            title = "Current posture",
            accent = modeAccent(state.mode),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (state.mode == NetworkMode.OFFLINE) Icons.Rounded.WifiOff else Icons.Rounded.NetworkCheck,
                    contentDescription = null,
                    tint = modeAccent(state.mode),
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = state.mode.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = state.mode.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Text("FIREWALL MODES", style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Spacer(Modifier.height(8.dp))

        NetworkMode.entries.forEach { mode ->
            ModeCard(
                mode = mode,
                selected = state.mode == mode,
                onClick = { viewModel.setMode(mode) },
            )
            Spacer(Modifier.height(10.dp))
        }

        Spacer(Modifier.height(4.dp))
        SectionCard(title = "Connection probe", accent = NeonCyan) {
            Text(
                text = "Sends one HTTPS GET to example.com through OkHttp. In OFFLINE mode the firewall rejects it before a socket opens.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                NeonButton(
                    text = "Test outbound request",
                    onClick = viewModel::runProbe,
                    enabled = !state.isProbing,
                    icon = Icons.Rounded.NetworkCheck,
                )
                if (state.isProbing) {
                    Spacer(Modifier.width(12.dp))
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = NeonCyan,
                        strokeWidth = 2.dp,
                    )
                }
            }
            if (state.probeMessage != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = state.probeMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = when {
                        state.probeMessage?.contains("Reached") == true -> SignalGreen
                        state.probeMessage?.contains("Blocked") == true -> SignalAmber
                        else -> NeonMagenta
                    },
                )
            }
        }

        if (state.pending != null) {
            Spacer(Modifier.height(14.dp))
            SectionCard(
                title = "Approval waiting",
                subtitle = "Disclosed to the owner before any data moves.",
                accent = NeonViolet,
            ) {
                val pending = state.pending ?: return@SectionCard
                Text(pending.host, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(Modifier.height(6.dp))
                Text(pending.url, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Spacer(Modifier.height(6.dp))
                Text("Reason: ${pending.reason}", style = MaterialTheme.typography.bodySmall, color = NeonCyan)
                Text("Data: ${pending.dataDisclosed}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NeonButton(text = "Approve", onClick = viewModel::approve, accent = SignalGreen)
                    GhostButton(text = "Deny", onClick = viewModel::deny, accent = SignalRed)
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "NETWORK ACTIVITY AUDIT",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                modifier = Modifier.weight(1f),
            )
            if (state.auditLog.isNotEmpty()) {
                GhostButton(
                    text = "Clear",
                    onClick = viewModel::clearLog,
                    icon = Icons.Rounded.DeleteOutline,
                    accent = TextSecondary,
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        if (state.auditLog.isEmpty()) {
            SectionCard(accent = BorderSubtle) {
                Text(
                    text = "No network activity recorded. That is the expected OFFLINE behaviour.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
        } else {
            state.auditLog.forEach { entry ->
                AuditRow(entry)
                Spacer(Modifier.height(8.dp))
            }
        }

        Spacer(Modifier.height(16.dp))
        Text(
            text = "CYRON never uses WebView, analytics SDKs or background sync. Only the audited OkHttp client can reach the network, and only with your approval.",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
        )
        Spacer(Modifier.height(26.dp))
    }
}

@Composable
private fun ModeCard(mode: NetworkMode, selected: Boolean, onClick: () -> Unit) {
    val accent = modeAccent(mode)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) accent.copy(alpha = 0.08f) else SurfaceElevated)
            .border(1.dp, if (selected) accent.copy(alpha = 0.6f) else BorderSubtle, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(18.dp)
                .clip(CircleShape)
                .border(1.5.dp, accent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accent),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(mode.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text(mode.summary, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
    }
}

@Composable
private fun AuditRow(entry: NetworkAuditEntry) {
    val color = decisionColor(entry.decision)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceElevated)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = entry.host,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                modifier = Modifier.weight(1f),
            )
            DecisionBadge(entry.decision.label, color)
        }
        Spacer(Modifier.height(4.dp))
        Text(entry.url, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        Spacer(Modifier.height(2.dp))
        Text(
            text = "${formatTime(entry.timestamp)} · ${entry.dataDisclosed}",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
        )
    }
}

private fun modeAccent(mode: NetworkMode): Color = when (mode) {
    NetworkMode.OFFLINE -> SignalGreen
    NetworkMode.REQUEST -> NeonCyan
    NetworkMode.APPROVED -> SignalAmber
}

private fun decisionColor(decision: AuditDecision): Color = when (decision) {
    AuditDecision.APPROVED_OWNER, AuditDecision.ALLOWED_SESSION -> SignalGreen
    AuditDecision.DENIED_OWNER, AuditDecision.BLOCKED_OFFLINE -> SignalRed
    AuditDecision.TIMED_OUT -> SignalAmber
}

private fun formatTime(timestamp: Long): String =
    SimpleDateFormat("dd MMM · HH:mm:ss", Locale.getDefault()).format(Date(timestamp))
