package com.cyron.UserInterface.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cyron.CyronCore.CyronContainer
import com.cyron.CyronCore.ImportedModel
import com.cyron.LocalAIEngine.PersonaStyle
import com.cyron.UserInterface.components.CyronTopBar
import com.cyron.UserInterface.components.GhostButton
import com.cyron.UserInterface.components.LabelValueRow
import com.cyron.UserInterface.components.NeonButton
import com.cyron.UserInterface.components.SectionCard
import com.cyron.UserInterface.theme.AmoledBlack
import com.cyron.UserInterface.theme.NeonCyan
import com.cyron.UserInterface.theme.NeonMagenta
import com.cyron.UserInterface.theme.NeonViolet
import com.cyron.UserInterface.theme.SignalGreen
import com.cyron.UserInterface.theme.SurfaceElevated
import com.cyron.UserInterface.theme.TextMuted
import com.cyron.UserInterface.theme.TextPrimary
import com.cyron.UserInterface.theme.TextSecondary
import com.cyron.UserInterface.viewmodel.AICenterViewModel
import com.cyron.UserInterface.viewmodel.CyronViewModelFactory
import java.util.Locale

@Composable
fun AICenterScreen(
    container: CyronContainer,
    onBack: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenPersonas: () -> Unit,
    onOpenPlanner: () -> Unit,
) {
    val viewModel: AICenterViewModel = viewModel(
        factory = CyronViewModelFactory(container),
        key = "ai_center",
    )
    val state by viewModel.state.collectAsStateWithLifecycle()

    val ggufPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? -> uri?.let(viewModel::importGguf) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AmoledBlack)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        CyronTopBar(
            title = "AI Intelligence Center",
            subtitle = "llama.cpp · arm64-v8a · offline by design",
            onBack = onBack,
        )
        Spacer(Modifier.height(8.dp))

        SectionCard(
            title = "Local model",
            subtitle = "Quantized 4-bit .gguf files only — never inside the APK.",
            accent = NeonCyan,
        ) {
            LabelValueRow(
                label = "Status",
                value = when {
                    state.llm.loaded -> "Loaded"
                    state.llm.loading -> "Loading…"
                    else -> "Idle (load on demand)"
                },
                valueColor = if (state.llm.loaded) SignalGreen else TextSecondary,
            )
            LabelValueRow(
                label = "llama.cpp",
                value = if (state.llm.nativeAvailable) {
                    "native " + state.llm.nativeVersion
                } else {
                    "native library missing"
                },
                valueColor = if (state.llm.nativeAvailable) TextPrimary else NeonMagenta,
            )
            LabelValueRow(
                label = "Active model",
                value = state.llm.modelLabel.ifBlank { "none" } +
                    if (state.llm.modelSizeMb > 0) " · ${state.llm.modelSizeMb} MB" else "",
            )
            LabelValueRow(
                label = "Last answer",
                value = if (state.llm.lastLatencyMs > 0) {
                    String.format(
                        Locale.US,
                        "%d ms · %.1f tok/s",
                        state.llm.lastLatencyMs,
                        state.llm.lastTokensPerSecond,
                    )
                } else {
                    "no request yet"
                },
            )

            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NeonButton(
                    text = "Import .gguf",
                    onClick = { ggufPicker.launch(arrayOf("*/*")) },
                    enabled = !state.busy,
                    icon = Icons.Rounded.Download,
                )
                GhostButton(
                    text = "From Download",
                    onClick = viewModel::importFromStaging,
                    enabled = !state.busy,
                    accent = NeonViolet,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton(
                    text = if (state.llm.loaded) "Unload now" else "Load now",
                    onClick = { if (state.llm.loaded) viewModel.unload() else viewModel.load() },
                    enabled = !state.busy && state.models.isNotEmpty(),
                    accent = NeonCyan,
                )
            }

            if (state.stagedGguf.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Waiting in /Download/CYRON_Models: ${state.stagedGguf.joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                )
            }
            if (state.message.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(state.message, style = MaterialTheme.typography.bodySmall, color = SignalGreen)
            }
            state.error?.let { message ->
                Spacer(Modifier.height(6.dp))
                Text(message, style = MaterialTheme.typography.bodySmall, color = NeonMagenta)
            }
        }

        Spacer(Modifier.height(14.dp))

        SectionCard(
            title = "Installed local models",
            subtitle = "Only .gguf weights are used for local reasoning.",
            accent = NeonViolet,
        ) {
            if (state.models.isEmpty()) {
                Text(
                    text = "Nothing imported yet. Place a Q4_K_M model in /Download/CYRON_Models " +
                        "and tap “From Download”, or pick a .gguf file directly.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            } else {
                state.models.forEach { model ->
                    ModelEntry(
                        model = model,
                        active = state.llm.modelId == model.id,
                        onSelect = { viewModel.selectModel(model.id) },
                        onDelete = { viewModel.deleteModel(model.id) },
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        SectionCard(
            title = "RAM monitor",
            subtitle = "8 GB device profile · model unloads after " +
                "${state.llm.idleTimeoutSeconds}s idle",
            accent = NeonCyan,
        ) {
            val total = state.llm.ramTotalMb.coerceAtLeast(1)
            val used = (total - state.llm.ramFreeMb).coerceIn(0, total)
            MemoryBar(fraction = used.toFloat() / total)
            Spacer(Modifier.height(8.dp))
            Text(
                text = "${state.llm.ramFreeMb} MB free of ${state.llm.ramTotalMb} MB · " +
                    "${used * 100 / total}% in use",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
            )
        }

        Spacer(Modifier.height(14.dp))

        SectionCard(
            title = "Sampling",
            subtitle = "Context and creativity for local replies.",
            accent = NeonViolet,
        ) {
            SliderRow(
                label = "Temperature",
                value = String.format(Locale.US, "%.2f", state.llm.temperature),
            ) {
                Slider(
                    value = state.llm.temperature,
                    onValueChange = viewModel::previewTemperature,
                    onValueChangeFinished = {
                        viewModel.commitTemperature(state.llm.temperature)
                    },
                    valueRange = 0f..1.5f,
                )
            }
            SliderRow(
                label = "Top P",
                value = String.format(Locale.US, "%.2f", state.llm.topP),
            ) {
                Slider(
                    value = state.llm.topP,
                    onValueChange = viewModel::previewTopP,
                    onValueChangeFinished = { viewModel.commitTopP(state.llm.topP) },
                    valueRange = 0.1f..1f,
                )
            }
            SliderRow(label = "Top K", value = state.llm.topK.toString()) {
                Slider(
                    value = state.llm.topK.toFloat(),
                    onValueChange = { viewModel.setTopK(it.toInt()) },
                    valueRange = 1f..100f,
                )
            }
            Text(
                text = "Context window",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1024, 2048, 4096).forEach { size ->
                    ContextChip(
                        label = "$size",
                        selected = state.llm.contextSize == size,
                        onClick = { viewModel.setContextSize(size) },
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        SectionCard(
            title = "Persona",
            subtitle = state.llm.persona.tagline,
            accent = NeonCyan,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PersonaStyle.entries.take(2).forEach { persona ->
                    ContextChip(
                        label = persona.label,
                        selected = state.llm.persona == persona,
                        onClick = { viewModel.setPersona(persona) },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PersonaStyle.entries.drop(2).forEach { persona ->
                    ContextChip(
                        label = persona.label,
                        selected = state.llm.persona == persona,
                        onClick = { viewModel.setPersona(persona) },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            GhostButton(
                text = "Open persona studio",
                onClick = onOpenPersonas,
                accent = NeonViolet,
            )
        }

        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NeonButton(text = "AI chat tester", onClick = onOpenChat, icon = Icons.Rounded.Psychology)
            GhostButton(text = "Task planner", onClick = onOpenPlanner, accent = NeonCyan)
        }

        Spacer(Modifier.height(26.dp))
        Text(
            text = "All inference happens on this phone. No prompt, model or history is uploaded.",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
        )
        Spacer(Modifier.height(30.dp))
    }
}

@Composable
private fun ModelEntry(
    model: ImportedModel,
    active: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = model.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "${model.sizeLabel} · ${model.fileCount} files" +
                        if (active) " · ACTIVE" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (active) SignalGreen else TextMuted,
                )
            }
            GhostButton(
                text = "Use",
                onClick = onSelect,
                enabled = !active,
                accent = NeonCyan,
            )
            Spacer(Modifier.height(4.dp))
        }
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = model.missingHint ?: "4-bit GGUF ready",
                style = MaterialTheme.typography.labelSmall,
                color = if (model.missingHint == null) SignalGreen else NeonMagenta,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "Delete",
                style = MaterialTheme.typography.labelSmall,
                color = NeonMagenta,
                modifier = Modifier.clickable(onClick = onDelete),
            )
        }
    }
}

@Composable
private fun MemoryBar(fraction: Float) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(SurfaceElevated),
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(8.dp)
                .background(if (fraction > 0.85f) NeonMagenta else NeonCyan),
        )
    }
}

@Composable
private fun SliderRow(label: String, value: String, slider: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Spacer(Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.labelSmall, color = NeonCyan)
    }
    slider()
}

@Composable
private fun ContextChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) NeonCyan.copy(alpha = 0.18f) else SurfaceElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.Memory,
                contentDescription = null,
                tint = if (selected) NeonCyan else TextMuted,
                modifier = Modifier.height(14.dp),
            )
            Spacer(Modifier.padding(horizontal = 3.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) TextPrimary else TextSecondary,
            )
        }
    }
}
