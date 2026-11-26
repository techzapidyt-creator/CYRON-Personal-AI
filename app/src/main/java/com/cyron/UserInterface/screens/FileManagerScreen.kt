package com.cyron.UserInterface.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cyron.CyronCore.CyronContainer
import com.cyron.FileManagementEngine.FileItem
import com.cyron.SecurityEngine.BiometricGate
import com.cyron.UserInterface.components.CyronConfirmDialog
import com.cyron.UserInterface.components.CyronTextInputDialog
import com.cyron.UserInterface.components.CyronTopBar
import com.cyron.UserInterface.components.GhostButton
import com.cyron.UserInterface.components.LabelValueRow
import com.cyron.UserInterface.components.SectionCard
import com.cyron.UserInterface.theme.AmoledBlack
import com.cyron.UserInterface.theme.BorderSubtle
import com.cyron.UserInterface.theme.NeonCyan
import com.cyron.UserInterface.theme.NeonMagenta
import com.cyron.UserInterface.theme.NeonViolet
import com.cyron.UserInterface.theme.SignalGreen
import com.cyron.UserInterface.theme.SurfaceElevated
import com.cyron.UserInterface.theme.TextMuted
import com.cyron.UserInterface.theme.TextPrimary
import com.cyron.UserInterface.theme.TextSecondary
import com.cyron.UserInterface.viewmodel.CyronViewModelFactory
import com.cyron.UserInterface.viewmodel.FileManagerViewModel

@Composable
fun FileManagerScreen(
    container: CyronContainer,
    activity: FragmentActivity,
    onBack: () -> Unit,
) {
    val viewModel: FileManagerViewModel = viewModel(
        factory = CyronViewModelFactory(container),
        key = "file_manager",
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val biometricGate = remember(activity) { BiometricGate(activity) }

    var selected by remember { mutableStateOf<FileItem?>(null) }
    var showNewFolder by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<FileItem?>(null) }
    var deleteTarget by remember { mutableStateOf<FileItem?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AmoledBlack)
            .verticalScroll(rememberScrollState())
            .systemBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        CyronTopBar(
            title = "File Manager",
            subtitle = state.currentPath.ifBlank { "Choose a folder" },
            onBack = onBack,
            trailing = {
                GhostButton(
                    text = "Refresh",
                    onClick = viewModel::refresh,
                    icon = Icons.Rounded.Refresh,
                    accent = NeonCyan,
                )
            },
        )
        Spacer(Modifier.height(8.dp))

        SectionCard(title = "Locations", accent = NeonViolet) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.roots) { root ->
                    GhostButton(
                        text = root.label,
                        onClick = { viewModel.open(root.path) },
                        accent = if (state.currentPath == root.path) NeonCyan else TextMuted,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostButton(
                    text = "Up",
                    onClick = viewModel::up,
                    icon = Icons.Rounded.ArrowBack,
                    accent = TextSecondary,
                )
                GhostButton(
                    text = "New folder",
                    onClick = { showNewFolder = true },
                    icon = Icons.Rounded.CreateNewFolder,
                    accent = NeonCyan,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        SectionCard(title = "Browse", accent = NeonCyan) {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::setQuery,
                label = { Text("Search this folder") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = TextSecondary) },
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NeonCyan,
                    unfocusedBorderColor = BorderSubtle,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    cursorColor = NeonCyan,
                    focusedLabelColor = NeonCyan,
                    unfocusedLabelColor = TextSecondary,
                    focusedContainerColor = SurfaceElevated,
                    unfocusedContainerColor = SurfaceElevated,
                ),
            )
            Spacer(Modifier.height(10.dp))

            val listing = if (state.query.isBlank()) state.items else state.searchResults
            if (listing.isEmpty()) {
                Text(
                    text = if (state.busy) "Loading…" else "This folder is empty or unreadable.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
            listing.take(60).forEach { item ->
                FileRow(
                    item = item,
                    selected = selected?.path == item.path,
                    onClick = {
                        selected = item
                        if (item.isDirectory) viewModel.open(item.path)
                    },
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        selected?.let { item ->
            SectionCard(title = item.name, subtitle = item.sizeLabel, accent = SignalGreen) {
                LabelValueRow(label = "Path", value = item.path)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton(
                        text = "Open",
                        onClick = {
                            if (item.isDirectory) {
                                viewModel.open(item.path)
                            } else {
                                val intent = viewModel.openIntent(item.path)
                                if (intent != null) {
                                    runCatching { context.startActivity(intent) }
                                }
                            }
                        },
                        accent = NeonCyan,
                    )
                    GhostButton(
                        text = "Rename",
                        onClick = { renameTarget = item },
                        icon = Icons.Rounded.Edit,
                        accent = NeonViolet,
                    )
                    GhostButton(
                        text = "Copy here",
                        onClick = { viewModel.copy(item.path) },
                        icon = Icons.Rounded.ContentCopy,
                        accent = NeonViolet,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton(
                        text = "Move here",
                        onClick = { viewModel.move(item.path) },
                        icon = Icons.Rounded.DriveFileMove,
                        accent = NeonCyan,
                    )
                    GhostButton(
                        text = "Delete",
                        onClick = { deleteTarget = item },
                        icon = Icons.Rounded.Delete,
                        accent = NeonMagenta,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Deleting requires an explicit dialog and BiometricPrompt confirmation.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                )
            }
            Spacer(Modifier.height(14.dp))
        }

        if (state.message.isNotBlank()) {
            Text(state.message, style = MaterialTheme.typography.bodySmall, color = SignalGreen)
        }
        if (state.error != null) {
            Spacer(Modifier.height(6.dp))
            Text(state.error.orEmpty(), style = MaterialTheme.typography.bodySmall, color = NeonMagenta)
        }

        Spacer(Modifier.height(30.dp))
    }

    if (showNewFolder) {
        CyronTextInputDialog(
            title = "New folder",
            label = "Folder name",
            confirmLabel = "Create",
            onDismiss = { showNewFolder = false },
            onConfirm = viewModel::createFolder,
        )
    }

    renameTarget?.let { target ->
        CyronTextInputDialog(
            title = "Rename",
            label = "New name",
            initialValue = target.name,
            confirmLabel = "Rename",
            onDismiss = { renameTarget = null },
            onConfirm = { newName -> viewModel.rename(target.path, newName) },
        )
    }

    deleteTarget?.let { target ->
        CyronConfirmDialog(
            title = "Delete ${target.name}?",
            body = "This removes the item from storage. CYRON asks for your fingerprint or face first " +
                "and only then deletes it.",
            confirmLabel = "Confirm with biometrics",
            accent = NeonMagenta,
            onDismiss = { deleteTarget = null },
            onConfirm = {
                biometricGate.authenticate(
                    onSuccess = {
                        viewModel.delete(target.path, true)
                        selected = null
                    },
                    onFailure = { viewModel.delete(target.path, false) },
                )
            },
        )
    }
}

@Composable
private fun FileRow(item: FileItem, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) NeonCyan.copy(alpha = 0.10f) else AmoledBlack)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (item.isDirectory) Icons.Rounded.Folder else Icons.Rounded.InsertDriveFile,
            contentDescription = null,
            tint = if (item.isDirectory) NeonViolet else NeonCyan,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                fontWeight = FontWeight.Medium,
            )
            Text(item.sizeLabel, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        }
    }
}
