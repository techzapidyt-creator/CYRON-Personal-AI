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
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import com.cyron.CyronCore.CyronConstants
import com.cyron.CyronCore.CyronContainer
import com.cyron.UserInterface.components.CyronTopBar
import com.cyron.UserInterface.components.DecisionBadge
import com.cyron.UserInterface.components.GhostButton
import com.cyron.UserInterface.components.LabelValueRow
import com.cyron.UserInterface.components.MetricBar
import com.cyron.UserInterface.components.NeonButton
import com.cyron.UserInterface.components.SectionCard
import com.cyron.UserInterface.theme.AmoledBlack
import com.cyron.UserInterface.theme.BorderSubtle
import com.cyron.UserInterface.theme.NeonCyan
import com.cyron.UserInterface.theme.NeonMagenta
import com.cyron.UserInterface.theme.NeonViolet
import com.cyron.UserInterface.theme.SignalAmber
import com.cyron.UserInterface.theme.SignalGreen
import com.cyron.UserInterface.theme.TextMuted
import com.cyron.UserInterface.theme.TextPrimary
import com.cyron.UserInterface.theme.TextSecondary
import com.cyron.UserInterface.viewmodel.CyronViewModelFactory
import com.cyron.UserInterface.viewmodel.VoiceIdentityViewModel

@Composable
fun VoiceIdentityScreen(container: CyronContainer, onBack: () -> Unit) {
    val viewModel: VoiceIdentityViewModel = viewModel(
        factory = CyronViewModelFactory(container),
        key = "voice_identity",
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    var threshold by remember(state.threshold) { mutableStateOf(state.threshold) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AmoledBlack)
            .verticalScroll(rememberScrollState())
            .systemBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        CyronTopBar(
            title = "Voice Identity",
            subtitle = "Owner voiceprint · encrypted with the Android Keystore",
            onBack = onBack,
            trailing = {
                if (state.hasProfile) {
                    DecisionBadge("ENROLLED", SignalGreen)
                } else {
                    DecisionBadge("NOT ENROLLED", SignalAmber)
                }
            },
        )

        Spacer(Modifier.height(8.dp))

        if (!state.modelReady) {
            SectionCard(title = "Speaker model required", accent = NeonMagenta) {
                Text(
                    text = "Import a speaker-embedding model (3D-Speaker ERes2Net or similar) in the " +
                        "Model Manager. CYRON never downloads models on its own.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
            Spacer(Modifier.height(14.dp))
        }

        SectionCard(title = "Enrolment", accent = NeonCyan) {
            LabelValueRow(
                label = "Samples captured",
                value = "${state.sampleCount} / ${state.requiredSamples}",
                valueColor = if (state.sampleCount >= state.requiredSamples) SignalGreen else NeonCyan,
            )
            LabelValueRow(
                label = "Profile",
                value = if (state.hasProfile) "Encrypted embeddings on device" else "Not enrolled",
                valueColor = if (state.hasProfile) SignalGreen else TextPrimary,
            )
            Spacer(Modifier.height(10.dp))
            MetricBar(
                label = "Enrolment progress",
                valueText = "${(state.sampleCount.toFloat() / state.requiredSamples * 100).toInt()}%",
                progress = (state.sampleCount.toFloat() / state.requiredSamples).coerceIn(0.02f, 1f),
                accent = NeonCyan,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NeonButton(
                    text = if (state.isRecording) "Recording…" else "Record sample",
                    onClick = viewModel::recordSample,
                    enabled = !state.isRecording && state.modelReady,
                    icon = Icons.Rounded.RecordVoiceOver,
                )
                GhostButton(
                    text = "Finish enrolment",
                    onClick = viewModel::completeEnrollment,
                    enabled = state.sampleCount >= state.requiredSamples && !state.isEnrolling,
                    icon = Icons.Rounded.Verified,
                    accent = SignalGreen,
                )
            }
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
            if (state.livenessNotes.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                state.livenessNotes.forEach { note ->
                    Text(
                        text = "· $note",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        SectionCard(
            title = "Verification",
            subtitle = "Cosine similarity against your encrypted voiceprint, with a liveness screen.",
            accent = NeonViolet,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Match threshold", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${"%.2f".format(threshold)}",
                    color = NeonViolet,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Slider(
                value = threshold,
                onValueChange = { threshold = it },
                onValueChangeFinished = { viewModel.setThreshold(threshold) },
                valueRange = CyronConstants.MIN_SPEAKER_THRESHOLD..CyronConstants.MAX_SPEAKER_THRESHOLD,
                colors = SliderDefaults.colors(
                    thumbColor = NeonViolet,
                    activeTrackColor = NeonViolet,
                    inactiveTrackColor = BorderSubtle,
                ),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Below ${"%.2f".format(threshold - 0.08f)} the speaker is rejected. Between that and " +
                    "${"%.2f".format(threshold)} CYRON asks for BiometricPrompt instead of guessing.",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
            )
            Spacer(Modifier.height(12.dp))
            if (state.isRecording) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = NeonCyan,
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.size(10.dp))
                    Text("Listening for your test phrase…", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton(
                        text = "Test my voice",
                        onClick = viewModel::verifyTest,
                        enabled = state.hasProfile,
                        icon = Icons.Rounded.Fingerprint,
                        accent = NeonCyan,
                    )
                    GhostButton(
                        text = "Delete profile",
                        onClick = viewModel::resetProfile,
                        enabled = state.hasProfile,
                        icon = Icons.Rounded.Delete,
                        accent = NeonMagenta,
                    )
                }
            }
            if (state.lastVerdict.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = NeonCyan,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = state.lastVerdict,
                        style = MaterialTheme.typography.titleMedium,
                        color = when {
                            state.lastVerdict.startsWith("OWNER") -> SignalGreen
                            state.lastVerdict.startsWith("UNCERTAIN") -> SignalAmber
                            else -> NeonMagenta
                        },
                    )
                }
                state.lastSimilarity?.let { similarity ->
                    Spacer(Modifier.height(8.dp))
                    MetricBar(
                        label = "Similarity",
                        valueText = "${"%.3f".format(similarity)}",
                        progress = similarity.coerceIn(0.02f, 1f),
                        accent = if (similarity >= threshold) SignalGreen else SignalAmber,
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        SectionCard(title = "Privacy of your voiceprint", accent = SignalGreen) {
            Text(
                text = "Samples are processed in memory. Only averaged speaker embeddings are kept, " +
                    "AES-GCM encrypted with a non-exportable Android Keystore key. Raw audio is never " +
                    "written to disk or transmitted.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
            Spacer(Modifier.height(8.dp))
            LabelValueRow(label = "Storage", value = "Keystore-encrypted preferences")
            LabelValueRow(label = "Network", value = "None · fully offline", valueColor = NeonCyan)
        }

        Spacer(Modifier.height(30.dp))
    }
}
