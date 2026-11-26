package com.cyron.UserInterface.screens

import android.Manifest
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cyron.CyronCore.CyronContainer
import com.cyron.SecurityEngine.BiometricGate
import com.cyron.SecurityEngine.PermissionCatalog
import com.cyron.UserInterface.components.CyronTopBar
import com.cyron.UserInterface.components.DecisionBadge
import com.cyron.UserInterface.components.GhostButton
import com.cyron.UserInterface.components.LabelValueRow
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
import com.cyron.UserInterface.viewmodel.SecurityViewModel
import kotlin.math.roundToInt

@Composable
fun SecurityScreen(
    container: CyronContainer,
    activity: FragmentActivity,
    onBack: () -> Unit,
) {
    val viewModel: SecurityViewModel = viewModel(
        factory = CyronViewModelFactory(container),
        key = "security",
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val security = state.security
    val context = LocalContext.current
    val biometricGate = remember(activity) { BiometricGate(activity) }

    var pinDraft by remember { mutableStateOf("") }
    var pinConfirm by remember { mutableStateOf("") }
    var currentPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }
    var permissionEpoch by remember { mutableIntStateOf(0) }
    var timeoutValue by remember(security.sessionTimeoutSeconds) {
        mutableStateOf(security.sessionTimeoutSeconds.toFloat())
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { permissionEpoch++ }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AmoledBlack)
            .verticalScroll(rememberScrollState())
            .systemBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        CyronTopBar(
            title = "Security centre",
            subtitle = "Keystore · biometrics · permissions · activity logs",
            onBack = onBack,
        )
        Spacer(Modifier.height(6.dp))

        SectionCard(
            title = if (security.hasPin) "Owner lock" else "Create owner PIN",
            subtitle = if (security.hasPin) {
                "PIN hash lives in the Android Keystore-encrypted vault."
            } else {
                "A 4–6 digit PIN protects CYRON and resets the firewall on lock."
            },
            accent = if (security.hasPin) SignalGreen else NeonCyan,
        ) {
            if (!security.hasPin) {
                OutlinedTextField(
                    value = pinDraft,
                    onValueChange = { pinDraft = it.filter(Char::isDigit).take(6) },
                    label = { Text("New PIN (4–6 digits)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Next,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    colors = cyronFieldColors(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = pinConfirm,
                    onValueChange = { pinConfirm = it.filter(Char::isDigit).take(6) },
                    label = { Text("Confirm PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Done,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    colors = cyronFieldColors(),
                )
                Spacer(Modifier.height(12.dp))
                NeonButton(
                    text = "Save PIN",
                    onClick = {
                        pinError = if (pinDraft.length < 4) {
                            "PIN must be at least 4 digits."
                        } else if (pinDraft != pinConfirm) {
                            "PINs do not match."
                        } else {
                            viewModel.createPin(pinDraft)
                            pinDraft = ""
                            pinConfirm = ""
                            null
                        }
                    },
                    icon = Icons.Rounded.Lock,
                )
            } else {
                LabelValueRow(
                    label = "State",
                    value = if (security.isLocked) "LOCKED" else "UNLOCKED",
                    valueColor = if (security.isLocked) SignalRed else SignalGreen,
                )
                LabelValueRow(
                    label = "Session timeout",
                    value = "${security.sessionTimeoutSeconds}s",
                )
                LabelValueRow(
                    label = "Failed attempts",
                    value = "${security.failedAttempts} / ${com.cyron.SecurityEngine.SecurityState.MAX_ATTEMPTS}",
                    valueColor = if (security.failedAttempts > 0) SignalAmber else TextPrimary,
                )
                LabelValueRow(
                    label = "Biometrics",
                    value = when {
                        !security.biometricAvailable -> "Not available"
                        security.biometricEnabled -> "Enabled"
                        else -> "Disabled"
                    },
                    valueColor = if (security.biometricAvailable) TextPrimary else TextMuted,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NeonButton(
                        text = if (security.isLocked) "Unlock with biometrics" else "Lock CYRON",
                        onClick = {
                            if (security.isLocked) {
                                biometricGate.authenticate(
                                    onSuccess = { viewModel.biometricUnlocked() },
                                    onFailure = { },
                                )
                            } else {
                                viewModel.lock()
                            }
                        },
                        icon = if (security.isLocked) Icons.Rounded.Fingerprint else Icons.Rounded.Lock,
                        accent = if (security.isLocked) SignalGreen else NeonCyan,
                    )
                    GhostButton(
                        text = "Remove PIN",
                        onClick = viewModel::removePin,
                        icon = Icons.Rounded.DeleteOutline,
                        accent = SignalRed,
                    )
                }
            }

            if (pinError != null) {
                Spacer(Modifier.height(8.dp))
                Text(pinError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = SignalRed)
            }
            if (security.isLockedOut) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Locked out for ${security.lockoutRemainingSeconds}s after repeated failures.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SignalAmber,
                )
            }
        }

        if (security.hasPin) {
            Spacer(Modifier.height(14.dp))
            SectionCard(title = "Change PIN", accent = NeonViolet) {
                OutlinedTextField(
                    value = currentPin,
                    onValueChange = { currentPin = it.filter(Char::isDigit).take(6) },
                    label = { Text("Current PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth(),
                    colors = cyronFieldColors(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { newPin = it.filter(Char::isDigit).take(6) },
                    label = { Text("New PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth(),
                    colors = cyronFieldColors(),
                )
                Spacer(Modifier.height(12.dp))
                GhostButton(
                    text = "Update PIN",
                    onClick = {
                        if (newPin.length >= 4) {
                            viewModel.changePin(currentPin, newPin)
                            currentPin = ""
                            newPin = ""
                        }
                    },
                    icon = Icons.Rounded.Shield,
                    accent = NeonViolet,
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        SectionCard(title = "Session & biometrics", accent = NeonCyan) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "BiometricPrompt unlock",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                    Text(
                        "Fingerprint or face, backed by the device keystore.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
                Switch(
                    checked = security.biometricEnabled && security.biometricAvailable,
                    onCheckedChange = viewModel::setBiometricEnabled,
                    enabled = security.biometricAvailable,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = AmoledBlack,
                        checkedTrackColor = SignalGreen,
                        uncheckedThumbColor = TextSecondary,
                        uncheckedTrackColor = SurfaceElevated,
                        uncheckedBorderColor = BorderSubtle,
                    ),
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Session timeout · ${timeoutValue.roundToInt()}s",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
            Slider(
                value = timeoutValue,
                onValueChange = { timeoutValue = it },
                onValueChangeFinished = { viewModel.setSessionTimeout(timeoutValue.roundToInt()) },
                valueRange = 30f..300f,
                steps = 8,
                colors = SliderDefaults.colors(
                    thumbColor = NeonCyan,
                    activeTrackColor = NeonCyan,
                    inactiveTrackColor = BorderSubtle,
                ),
            )
            Text(
                text = "CYRON locks itself once the session lifetime expires and forces the firewall back to OFFLINE.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )
        }

        Spacer(Modifier.height(14.dp))
        SectionCard(title = "Runtime permissions", accent = SignalGreen) {
            PermissionCatalog.runtimePermissions.forEach { managed ->
                val granted = remember(permissionEpoch, managed.permission) {
                    viewModel.hasPermission(managed.permission)
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(managed.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text(managed.rationale, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    Spacer(Modifier.width(8.dp))
                    DecisionBadge(
                        label = if (granted) "GRANTED" else "NEEDED",
                        color = if (granted) SignalGreen else SignalAmber,
                    )
                    Spacer(Modifier.width(8.dp))
                    GhostButton(
                        text = "Manage",
                        onClick = { permissionLauncher.launch(managed.permission) },
                        accent = if (granted) TextSecondary else NeonCyan,
                    )
                }
                HorizontalDivider(color = BorderSubtle, modifier = Modifier.padding(vertical = 4.dp))
            }
            GhostButton(
                text = "Open system app settings",
                onClick = {
                    runCatching {
                        context.startActivity(container.diagnosticsEngine.appDetailsIntent())
                    }
                },
                accent = TextSecondary,
            )
        }

        Spacer(Modifier.height(14.dp))
        SectionCard(
            title = "Activity log",
            subtitle = "Private, local, capped at 250 entries.",
            accent = NeonMagenta,
        ) {
            if (state.logs.isEmpty()) {
                Text(
                    text = "No entries yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
            } else {
                state.logs.take(40).forEach { entry ->
                    Column(Modifier.padding(vertical = 6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = entry.category.label.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonCyan,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = entry.timeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted,
                            )
                        }
                        Text(
                            text = entry.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                GhostButton(
                    text = "Clear log",
                    onClick = viewModel::clearLogs,
                    icon = Icons.Rounded.DeleteOutline,
                    accent = TextSecondary,
                )
            }
        }

        if (state.banner != null) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = state.banner.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = SignalGreen,
            )
        }

        Spacer(Modifier.height(26.dp))
    }
}

@Suppress("unused")
private val unusedSecurityIcon = Icons.Rounded.LockOpen
