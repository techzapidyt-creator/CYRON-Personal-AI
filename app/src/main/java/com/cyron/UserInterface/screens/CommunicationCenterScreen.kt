package com.cyron.UserInterface.screens

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Phone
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
import com.cyron.CommunicationEngine.ContactEntry
import com.cyron.CommunicationEngine.MessageChannel
import com.cyron.CyronCore.CyronContainer
import com.cyron.NotificationEngine.CyronNotification
import com.cyron.SecurityEngine.BiometricGate
import com.cyron.UserInterface.components.CyronConfirmDialog
import com.cyron.UserInterface.components.CyronTopBar
import com.cyron.UserInterface.components.GhostButton
import com.cyron.UserInterface.components.NeonButton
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
import com.cyron.UserInterface.viewmodel.CommunicationCenterViewModel
import com.cyron.UserInterface.viewmodel.CyronViewModelFactory

@Composable
fun CommunicationCenterScreen(
    container: CyronContainer,
    activity: FragmentActivity,
    onBack: () -> Unit,
) {
    val viewModel: CommunicationCenterViewModel = viewModel(
        factory = CyronViewModelFactory(container),
        key = "communication_center",
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val biometricGate = remember(activity) { BiometricGate(activity) }
    var showSendDialog by remember { mutableStateOf(false) }

    val contactsPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { viewModel.refresh() }
    val callPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }
    val smsPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { viewModel.refresh() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AmoledBlack)
            .verticalScroll(rememberScrollState())
            .systemBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        CyronTopBar(
            title = "Communication",
            subtitle = "Contacts, calls, messages and notifications",
            onBack = onBack,
        )
        Spacer(Modifier.height(8.dp))

        SectionCard(title = "Permissions", accent = NeonCyan) {
            PermissionRow("Contacts", state.contactsPermission) {
                contactsPermission.launch(Manifest.permission.READ_CONTACTS)
            }
            PermissionRow("Phone calls", container.callLauncher.canCallDirectly()) {
                callPermission.launch(Manifest.permission.CALL_PHONE)
            }
            PermissionRow("Send SMS", state.smsPermission) {
                smsPermission.launch(Manifest.permission.SEND_SMS)
            }
            PermissionRow("Notification access", state.notificationsAuthorized) {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
                viewModel.refreshNotificationAccess()
            }
        }

        Spacer(Modifier.height(14.dp))

        SectionCard(
            title = "Contacts",
            subtitle = "Search in English or Hindi",
            accent = NeonViolet,
        ) {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::setQuery,
                label = { Text("Name or number") },
                singleLine = true,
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
            if (!state.contactsPermission) {
                Text(
                    text = "Grant contacts access to search your address book.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
            state.contacts.take(12).forEach { contact ->
                ContactRow(contact, selected = state.selectedContact?.number == contact.number) {
                    viewModel.selectContact(contact)
                }
            }
            if (state.contacts.isEmpty() && state.contactsPermission) {
                Text("No contacts matched.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }

        Spacer(Modifier.height(14.dp))

        state.selectedContact?.let { contact ->
            SectionCard(
                title = contact.name,
                subtitle = "${contact.number} · ${contact.label}",
                accent = SignalGreen,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NeonButton(
                        text = "Call",
                        onClick = viewModel::callSelected,
                        icon = Icons.Rounded.Phone,
                        accent = SignalGreen,
                    )
                    GhostButton(
                        text = "Open dialer",
                        onClick = viewModel::dialSelected,
                        icon = Icons.Rounded.Phone,
                        accent = NeonCyan,
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MessageChannel.entries.forEach { channel ->
                        GhostButton(
                            text = channel.label,
                            onClick = { viewModel.setChannel(channel) },
                            accent = if (state.channel == channel) NeonCyan else TextMuted,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = state.draftBody,
                    onValueChange = viewModel::setDraftBody,
                    label = { Text("Message") },
                    minLines = 3,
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
                Text(
                    text = "Sending always requires BiometricPrompt confirmation. WhatsApp cannot be " +
                        "auto-sent; CYRON opens the chat with your text pre-filled.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NeonButton(
                        text = if (state.sending) "Working…" else "Send with biometrics",
                        onClick = { showSendDialog = true },
                        enabled = state.draftBody.isNotBlank() && !state.sending,
                        icon = Icons.Rounded.Message,
                    )
                    GhostButton(
                        text = "Close",
                        onClick = viewModel::clearSelection,
                        accent = TextSecondary,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        SectionCard(
            title = "Notifications",
            subtitle = if (state.notificationsAuthorized) {
                "${state.notifications.size} captured on device"
            } else {
                "Notification access is off"
            },
            accent = NeonCyan,
        ) {
            if (state.notifications.isEmpty()) {
                Text(
                    text = "Nothing captured yet. CYRON keeps notifications in memory only.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
            state.notifications.take(10).forEach { notification ->
                NotificationRow(notification)
            }
            if (state.notifications.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                GhostButton(
                    text = "Clear feed",
                    onClick = viewModel::clearNotifications,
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

        Spacer(Modifier.height(30.dp))
    }

    if (showSendDialog) {
        val channel = state.channel
        CyronConfirmDialog(
            title = "Confirm with biometrics",
            body = "CYRON will ${if (channel == MessageChannel.SMS) "send this SMS" else "open WhatsApp with this text"} " +
                "for ${state.selectedContact?.name.orEmpty()}. Confirm your fingerprint or face to continue.",
            confirmLabel = "Use biometrics",
            accent = SignalGreen,
            onDismiss = { showSendDialog = false },
            onConfirm = {
                biometricGate.authenticate(
                    onSuccess = { viewModel.sendConfirmed(true) },
                    onFailure = { viewModel.sendConfirmed(false) },
                )
            },
        )
    }
}

@Composable
private fun PermissionRow(label: String, granted: Boolean, onRequest: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            modifier = Modifier.weight(1f),
        )
        if (granted) {
            Text("Granted", style = MaterialTheme.typography.labelSmall, color = SignalGreen)
        } else {
            GhostButton(text = "Allow", onClick = onRequest, accent = NeonMagenta)
        }
    }
}

@Composable
private fun ContactRow(contact: ContactEntry, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) NeonViolet.copy(alpha = 0.12f) else AmoledBlack)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = contact.initials,
            style = MaterialTheme.typography.titleMedium,
            color = NeonCyan,
            modifier = Modifier.width(34.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = contact.name,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                fontWeight = FontWeight.Medium,
            )
            Text(contact.number, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        }
        Icon(Icons.Rounded.Phone, null, tint = TextSecondary, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun NotificationRow(notification: CyronNotification) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.Notifications,
                null,
                tint = NeonCyan,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = notification.appLabel,
                style = MaterialTheme.typography.labelSmall,
                color = NeonCyan,
            )
        }
        Text(
            text = listOf(notification.title, notification.text).filter { it.isNotBlank() }.joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = TextPrimary,
        )
    }
}
