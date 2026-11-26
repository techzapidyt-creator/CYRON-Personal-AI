package com.cyron.UserInterface.screens

import android.Manifest
import android.content.Intent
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cyron.CyronCore.CyronContainer
import com.cyron.DiagnosticsEngine.DiagnosticAction
import com.cyron.DiagnosticsEngine.DiagnosticCheck
import com.cyron.DiagnosticsEngine.DiagnosticStatus
import com.cyron.DiagnosticsEngine.HotwordSupport
import com.cyron.UserInterface.components.CyronTopBar
import com.cyron.UserInterface.components.GhostButton
import com.cyron.UserInterface.components.LabelValueRow
import com.cyron.UserInterface.components.NeonButton
import com.cyron.UserInterface.components.SectionCard
import com.cyron.UserInterface.components.WarningColor
import com.cyron.UserInterface.theme.AmoledBlack
import com.cyron.UserInterface.theme.BorderSubtle
import com.cyron.UserInterface.theme.NeonCyan
import com.cyron.UserInterface.theme.NeonViolet
import com.cyron.UserInterface.theme.SignalGreen
import com.cyron.UserInterface.theme.SurfaceBlack
import com.cyron.UserInterface.theme.SurfaceElevated
import com.cyron.UserInterface.theme.TextMuted
import com.cyron.UserInterface.theme.TextPrimary
import com.cyron.UserInterface.theme.TextSecondary
import com.cyron.UserInterface.viewmodel.CyronViewModelFactory
import com.cyron.UserInterface.viewmodel.DiagnosticsViewModel

@Composable
fun DiagnosticsScreen(
    container: CyronContainer,
    onBack: () -> Unit,
    onContinue: () -> Unit,
) {
    val viewModel: DiagnosticsViewModel = viewModel(
        factory = CyronViewModelFactory(container),
        key = "diagnostics",
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> viewModel.notePermissionResult(Manifest.permission.RECORD_AUDIO, granted) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> viewModel.notePermissionResult(Manifest.permission.POST_NOTIFICATIONS, granted) }

    val intentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { viewModel.refresh() }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun launchIntent(intent: Intent) {
        runCatching { intentLauncher.launch(intent) }
            .onFailure { runCatching { context.startActivity(viewModel.appDetailsIntent()) } }
    }

    fun handleAction(check: DiagnosticCheck) {
        when (check.action) {
            DiagnosticAction.REQUEST_RECORD_AUDIO ->
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)

            DiagnosticAction.REQUEST_NOTIFICATIONS ->
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)

            DiagnosticAction.ASSISTANT_ROLE -> {
                val intent = viewModel.assistantRoleIntent()
                if (intent != null) launchIntent(intent) else launchIntent(viewModel.appDetailsIntent())
            }

            DiagnosticAction.BATTERY_OPTIMIZATION ->
                launchIntent(viewModel.batteryIntent())

            DiagnosticAction.ACCESSIBILITY_SETTINGS ->
                launchIntent(viewModel.accessibilityIntent())

            DiagnosticAction.APP_DETAILS -> launchIntent(viewModel.appDetailsIntent())

            DiagnosticAction.NONE -> viewModel.refresh()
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
        CyronTopBar(
            title = "First-boot diagnostics",
            subtitle = "Android 14 · OPPO ColorOS readiness check",
            onBack = onBack,
            trailing = {
                GhostButton(
                    text = "Rescan",
                    onClick = viewModel::refresh,
                    icon = Icons.Rounded.Refresh,
                )
            },
        )

        Spacer(Modifier.height(8.dp))

        val report = state.report
        SectionCard(
            title = "Readiness",
            subtitle = report?.deviceSummary ?: "Scanning this device…",
            accent = NeonCyan,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.isScanning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = NeonCyan,
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = report?.let { "${it.readyCount} / ${it.totalCount} checks ready" }
                            ?: "Running checks",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                    )
                    Text(
                        text = report?.hotwordSupport?.label ?: "Detecting hotword engine",
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonViolet,
                    )
                }
                if (report != null && report.actionRequiredCount == 0) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = SignalGreen,
                        modifier = Modifier.size(26.dp),
                    )
                } else if (report != null) {
                    Icon(
                        Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = WarningColor,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Every fix below opens the exact Android 14 / ColorOS setting. CYRON never reads screen content and never sends diagnostics off-device.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }

        Spacer(Modifier.height(14.dp))

        report?.checks?.forEach { check ->
            CheckCard(check = check, onAction = { handleAction(check) })
            Spacer(Modifier.height(10.dp))
        }

        if (report != null) {
            SectionCard(
                title = "Hotword capability",
                subtitle = report.hotwordSupport.label,
                accent = if (report.hotwordSupport == HotwordSupport.HARDWARE) SignalGreen else NeonViolet,
            ) {
                Text(
                    text = report.hotwordSupport.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(10.dp))
                LabelValueRow(
                    label = "Accent color",
                    value = if (report.hotwordSupport == HotwordSupport.HARDWARE) {
                        "Dedicated DSP available"
                    } else {
                        "Software listener"
                    },
                )
                Text(
                    text = "ColorOS may still restrict background microphone access. Keep CYRON exempt from battery optimization for a reliable wake word.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
            }
            Spacer(Modifier.height(16.dp))
        }

        NeonButton(
            text = "Continue to dashboard",
            onClick = {
                viewModel.completeOnboarding()
                onContinue()
            },
            modifier = Modifier.fillMaxWidth(),
            icon = Icons.Rounded.ArrowForward,
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun CheckCard(check: DiagnosticCheck, onAction: () -> Unit) {
    val accent = when (check.status) {
        DiagnosticStatus.READY -> SignalGreen
        DiagnosticStatus.ACTION_REQUIRED -> WarningColor
        DiagnosticStatus.UNSUPPORTED -> TextMuted
    }
    SectionCard(accent = accent) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(accent),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = check.title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = check.status.label,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(accent.copy(alpha = 0.10f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = check.detail,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
        )
        if (check.status != DiagnosticStatus.READY) {
            Spacer(Modifier.height(12.dp))
            GhostButton(
                text = actionLabel(check.action),
                onClick = onAction,
                accent = accent,
            )
        }
    }
}

private fun actionLabel(action: DiagnosticAction): String = when (action) {
    DiagnosticAction.REQUEST_RECORD_AUDIO -> "Grant microphone access"
    DiagnosticAction.REQUEST_NOTIFICATIONS -> "Allow notifications"
    DiagnosticAction.ASSISTANT_ROLE -> "Open Assistant role settings"
    DiagnosticAction.BATTERY_OPTIMIZATION -> "Exempt from battery optimization"
    DiagnosticAction.ACCESSIBILITY_SETTINGS -> "Open accessibility settings"
    DiagnosticAction.APP_DETAILS -> "Open app settings"
    DiagnosticAction.NONE -> "Recheck"
}

@Suppress("unused")
private val diagnosticCardSurface: Color = SurfaceElevated
