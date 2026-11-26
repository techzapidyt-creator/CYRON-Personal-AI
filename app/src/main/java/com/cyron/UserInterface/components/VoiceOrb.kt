package com.cyron.UserInterface.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.cyron.CyronCore.AssistantStatus
import com.cyron.UserInterface.theme.AmoledBlack
import com.cyron.UserInterface.theme.NeonCyan
import com.cyron.UserInterface.theme.NeonViolet
import com.cyron.UserInterface.theme.SignalGreen
import com.cyron.UserInterface.theme.TextSecondary

/**
 * Pulsing, gradient voice orb. Its colour and animation intensity react to the
 * live assistant status.
 */
@Composable
fun VoiceOrb(
    status: AssistantStatus,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 240.dp,
) {
    val accent = when (status) {
        AssistantStatus.LISTENING -> NeonCyan
        AssistantStatus.VOICE_VERIFIED -> SignalGreen
        AssistantStatus.EXECUTING -> NeonViolet
        AssistantStatus.OFFLINE -> TextSecondary
    }
    val isActive = status != AssistantStatus.OFFLINE

    val transition = rememberInfiniteTransition(label = "orb")
    val pulse by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = if (isActive) 1.10f else 1.02f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isActive) 900 else 2600),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "orb-pulse",
    )
    val ringSweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isActive) 2400 else 6000),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orb-ring",
    )

    Box(
        modifier = modifier
            .size(size)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size)) {
            val radius = this.size.minDimension / 2f
            val coreCenter = Offset(this.size.width / 2f, this.size.height / 2f)
            val outer = radius * 0.94f * pulse

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.30f),
                        accent.copy(alpha = 0.10f),
                        Color.Transparent,
                    ),
                    center = coreCenter,
                    radius = outer,
                ),
                radius = outer,
                center = coreCenter,
            )

            drawCircle(
                color = accent.copy(alpha = 0.55f),
                radius = outer * 0.72f,
                center = coreCenter,
                style = Stroke(width = 1.5.dp.toPx()),
            )

            val orbitRadius = outer * 0.86f
            val angle = Math.toRadians(ringSweep.toDouble())
            drawCircle(
                color = accent,
                radius = 3.5.dp.toPx() * pulse,
                center = Offset(
                    x = coreCenter.x + (orbitRadius * Math.cos(angle)).toFloat(),
                    y = coreCenter.y + (orbitRadius * Math.sin(angle)).toFloat(),
                ),
            )

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.95f),
                        accent.copy(alpha = 0.85f),
                        accent.copy(alpha = 0.15f),
                    ),
                    center = coreCenter,
                    radius = outer * 0.48f,
                ),
                radius = outer * 0.48f,
                center = coreCenter,
            )

            drawCircle(
                color = AmoledBlack,
                radius = outer * 0.34f,
                center = coreCenter,
            )

            drawCircle(
                color = accent.copy(alpha = 0.8f),
                radius = outer * 0.34f,
                center = coreCenter,
                style = Stroke(width = 1.dp.toPx()),
            )
        }

        Icon(
            imageVector = if (status == AssistantStatus.LISTENING) Icons.Rounded.Stop else Icons.Rounded.Mic,
            contentDescription = if (status == AssistantStatus.LISTENING) "Stop listening" else "Start listening",
            tint = accent,
            modifier = Modifier.size(34.dp),
        )
    }
}
