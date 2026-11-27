package com.cyron.UserInterface.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cyron.CyronCore.CyronContainer
import com.cyron.CyronCore.ImportedModel
import com.cyron.CyronCore.ModelKind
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
import com.cyron.UserInterface.theme.TextMuted
import com.cyron.UserInterface.theme.TextPrimary
import com.cyron.UserInterface.theme.TextSecondary
import com.cyron.UserInterface.viewmodel.CyronViewModelFactory
import com.cyron.UserInterface.viewmodel.ModelManagerViewModel

@Composable
fun ModelManagerScreen(container: CyronContainer, onBack: () -> Unit) {
    val viewModel: ModelManagerViewModel = viewModel(
        factory = CyronViewModelFactory(container),
        key = "model_manager",
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri: Uri? -> uri?.let(viewModel::importTree) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AmoledBlack)
            .verticalScroll(rememberScrollState())
            .systemBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        CyronTopBar(
            title = "Model Manager",
            subtitle = "Offline voice models · never bundled in the APK",
            onBack = onBack,
            trailing = {
                if (state.busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = NeonCyan,
                        strokeWidth = 2.dp,
                    )
                } else {
                    IconButton(onClick = viewModel::refresh) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Rescan", tint = NeonCyan)
                    }
                }
            },
        )

        Spacer(Modifier.height(8.dp))

        SectionCard(
            title = "Staging folder",
            subtitle = "Copy model folders here, then import them into private storage.",
            accent = NeonCyan,
        ) {
            Text(
                text = state.stagingPath.ifBlank { "/Download/CYRON_Models" },
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Folder names decide the engine: asr · kws · speaker · tts · vad",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
            )
            Spacer(Modifier.height(10.dp))
            LabelValueRow(
                label = "Direct folder access",
                value = if (state.hasStagingAccess) "Granted" else "Not granted",
                valueColor = if (state.hasStagingAccess) SignalGreen else NeonMagenta,
            )
            LabelValueRow(
                label = "Model folders found",
                value = if (state.candidates.isEmpty()) "None" else state.candidates.joinToString(", "),
            )

            if (state.candidates.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.candidates) { name ->
                        Text(
                            text = name,
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonCyan,
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NeonButton(
                    text = "Import from Download",
                    onClick = viewModel::importFromStaging,
                    enabled = state.hasStagingAccess && !state.busy,
                    icon = Icons.Rounded.Download,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton(
                    text = "Pick folder (SAF)",
                    onClick = { folderPicker.launch(null) },
                    enabled = !state.busy,
                    icon = Icons.Rounded.FolderOpen,
                    accent = NeonViolet,
                )
                if (!state.hasStagingAccess && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    GhostButton(
                        text = "Allow all files",
                        onClick = {
                            val intent = Intent(
                                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                Uri.parse("package:${context.packageName}"),
                            )
                            runCatching { context.startActivity(intent) }
                        },
                        accent = NeonMagenta,
                    )
                }
            }
            if (state.message.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(state.message, style = MaterialTheme.typography.bodySmall, color = SignalGreen)
            }
            if (state.error != null) {
                Spacer(Modifier.height(6.dp))
                Text(state.error.orEmpty(), style = MaterialTheme.typography.bodySmall, color = NeonMagenta)
            }
        }

        Spacer(Modifier.height(14.dp))

        state.installed.groupBy { it.kind }.forEach { (kind, models) ->
            SectionCard(title = kind.label, subtitle = kind.requirements, accent = NeonViolet) {
                models.forEach { model ->
                    ModelRow(
                        model = model,
                        assigned = when (kind) {
                            ModelKind.ASR -> state.asrModelId == model.id
                            ModelKind.KEYWORD_SPOTTER -> state.kwsModelId == model.id
                            ModelKind.TTS -> state.ttsModelId == model.id
                            ModelKind.SPEAKER -> state.speakerModelId == model.id
                            ModelKind.VAD -> false
                            ModelKind.LLM -> state.llmModelId == model.id
                        },
                        onAssign = { viewModel.assign(kind, model) },
                        onDelete = { viewModel.delete(model) },
                    )
                    Spacer(Modifier.height(10.dp))
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        if (state.installed.isEmpty()) {
            SectionCard(title = "No models installed", accent = NeonCyan) {
                Text(
                    text = "CYRON ships with zero model binaries so the APK stays small. " +
                        "Download Sherpa-ONNX models for Hindi/English (for example zipformer, " +
                        "SenseVoice or Piper VITS) and place them in /Download/CYRON_Models.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        Text(
            text = "Models are copied into app-private storage and never uploaded.",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
        )
        Spacer(Modifier.height(30.dp))
    }
}

@Composable
private fun ModelRow(
    model: ImportedModel,
    assigned: Boolean,
    onAssign: () -> Unit,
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
                        if (assigned) " · ACTIVE" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (assigned) SignalGreen else TextMuted,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = "Delete model",
                    tint = NeonMagenta,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            GhostButton(
                text = if (assigned) "In use" else "Assign",
                onClick = onAssign,
                enabled = model.isUsable && !assigned,
                accent = if (model.isUsable) NeonCyan else TextMuted,
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = model.missingHint ?: "Ready",
                style = MaterialTheme.typography.labelSmall,
                color = if (model.missingHint == null) SignalGreen else NeonMagenta,
            )
        }
    }
}
