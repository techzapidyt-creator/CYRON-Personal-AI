package com.cyron.UserInterface.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cyron.CyronCore.AssistantStatus
import com.cyron.CyronCore.CyronContainer
import com.cyron.UserInterface.components.GhostButton
import com.cyron.UserInterface.components.NeonButton
import com.cyron.UserInterface.components.StatusPill
import com.cyron.UserInterface.theme.AmoledBlack
import com.cyron.UserInterface.theme.NeonCyan
import com.cyron.UserInterface.theme.NeonViolet
import com.cyron.UserInterface.theme.SurfaceBlack
import com.cyron.UserInterface.theme.TextMuted
import com.cyron.UserInterface.theme.TextPrimary
import com.cyron.UserInterface.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

@Composable
fun SplashScreen(
    container: CyronContainer,
    onEnterDashboard: () -> Unit,
    onOpenDiagnostics: () -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "splash")
    val sweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(4200), RepeatMode.Restart),
        label = "sweep",
    )
    val glow by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(tween(1600), RepeatMode.Reverse),
        label = "glow",
    )

    LaunchedEffect(Unit) {
        val settings = container.settingsRepository.settings.first()
        delay(1900)
        if (settings.onboardingCompleted) onEnterDashboard() else onOpenDiagnostics()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(AmoledBlack, SurfaceBlack, AmoledBlack)))
            .systemBarsPadding()
            .padding(horizontal = 26.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(Modifier.size(190.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(190.dp)) {
                    val radius = size.minDimension / 2f
                    val centerPoint = Offset(size.width / 2f, size.height / 2f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(NeonCyan.copy(alpha = 0.22f * glow), Color.Transparent),
                            center = centerPoint,
                            radius = radius,
                        ),
                        radius = radius,
                        center = centerPoint,
                    )
                    drawCircle(
                        color = NeonCyan.copy(alpha = 0.5f),
                        radius = radius * 0.62f,
                        center = centerPoint,
                        style = Stroke(width = 1.2.dp.toPx()),
                    )
                    drawCircle(
                        color = NeonViolet.copy(alpha = 0.35f),
                        radius = radius * 0.82f,
                        center = centerPoint,
                        style = Stroke(width = 0.8.dp.toPx()),
                    )
                    val angle = Math.toRadians(sweep.toDouble())
                    drawCircle(
                        color = NeonCyan,
                        radius = 3.5.dp.toPx(),
                        center = Offset(
                            x = centerPoint.x + (radius * 0.82f * Math.cos(angle)).toFloat(),
                            y = centerPoint.y + (radius * 0.82f * Math.sin(angle)).toFloat(),
                        ),
                    )
                    drawCircle(
                        color = NeonCyan.copy(alpha = 0.9f),
                        radius = radius * 0.22f,
                        center = centerPoint,
                    )
                    drawCircle(
                        color = AmoledBlack,
                        radius = radius * 0.13f,
                        center = centerPoint,
                    )
                }
            }

            Spacer(Modifier.height(26.dp))
            Text(
                text = "CYRON",
                style = MaterialTheme.typography.displaySmall,
                color = TextPrimary,
                fontSize = 42.sp,
                fontWeight = FontWeight.Light,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "PRIVATE · OFFLINE · YOURS",
                style = MaterialTheme.typography.labelSmall,
                color = NeonCyan,
            )
            Spacer(Modifier.height(22.dp))
            Row(horizontalArrangement = Arrangement.Center) {
                StatusPill(AssistantStatus.OFFLINE)
                Spacer(Modifier.width(8.dp))
                StatusPill(AssistantStatus.VOICE_VERIFIED)
            }
            Spacer(Modifier.height(18.dp))
            Text(
                text = "An owner-controlled assistant that runs entirely on this phone.\nNo cloud account. No telemetry. No silent network.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(36.dp))
            NeonButton(
                text = "Run first-boot diagnostics",
                onClick = onOpenDiagnostics,
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Rounded.Science,
            )
            Spacer(Modifier.height(12.dp))
            GhostButton(
                text = "Enter dashboard",
                onClick = onEnterDashboard,
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Rounded.ArrowForward,
            )
            Spacer(Modifier.height(28.dp))
            Text(
                text = "STEP 1 · CORE SHELL · OPPO RENO 8 5G · ANDROID 14",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                textAlign = TextAlign.Center,
            )
        }
    }
}
