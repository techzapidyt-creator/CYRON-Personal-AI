package com.cyron.UserInterface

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.rememberNavController
import com.cyron.CyronCore.CyronContainer
import com.cyron.CyronCore.VoiceAction
import com.cyron.PrivacyEngine.NetworkApprovalRequest
import com.cyron.SecurityEngine.BiometricGate
import com.cyron.SecurityEngine.SecurityState
import com.cyron.UserInterface.components.DecisionBadge
import com.cyron.UserInterface.components.NeonButton
import com.cyron.UserInterface.navigation.CyronNavGraph
import com.cyron.UserInterface.navigation.CyronRoutes
import com.cyron.UserInterface.theme.AmoledBlack
import com.cyron.UserInterface.theme.BorderSubtle
import com.cyron.UserInterface.theme.NeonCyan
import com.cyron.UserInterface.theme.SignalAmber
import com.cyron.UserInterface.theme.SignalGreen
import com.cyron.UserInterface.theme.SignalRed
import com.cyron.UserInterface.theme.SurfaceElevated
import com.cyron.UserInterface.theme.TextMuted
import com.cyron.UserInterface.theme.TextPrimary
import com.cyron.UserInterface.theme.TextSecondary
import kotlinx.coroutines.delay

@Composable
fun CyronApp(container: CyronContainer, activity: FragmentActivity) {
    val navController = rememberNavController()
    val securityState by container.securityEngine.state.collectAsStateWithLifecycle()
    val pendingRequest by container.privacyEngine.pendingRequest.collectAsStateWithLifecycle()
    val voiceSession by container.voiceRuntime.state.collectAsStateWithLifecycle()

    // Spoken commands navigate the app, exactly like tapping a card.
    LaunchedEffect(navController) {
        container.voiceRuntime.actions.collect { action ->
            val route = when (action) {
                VoiceAction.OPEN_MODELS -> CyronRoutes.MODELS
                VoiceAction.OPEN_WAKE_WORD -> CyronRoutes.WAKE_WORD
                VoiceAction.OPEN_VOICE_IDENTITY -> CyronRoutes.VOICE_IDENTITY
                VoiceAction.OPEN_VOICE_ASSISTANT -> CyronRoutes.VOICE_ASSISTANT
                VoiceAction.OPEN_SETTINGS -> CyronRoutes.SETTINGS
                VoiceAction.OPEN_PRIVACY -> CyronRoutes.PRIVACY
                VoiceAction.OPEN_SECURITY -> CyronRoutes.SECURITY
                else -> null
            }
            route?.let { target ->
                navController.navigate(target) { launchSingleTop = true }
            }
        }
    }

    // Spoken device commands can also open CYRON's own centers.
    LaunchedEffect(navController) {
        container.voiceRuntime.routes.collect { route ->
            navController.navigate(route) { launchSingleTop = true }
        }
    }

    LaunchedEffect(securityState.isLocked) {
        if (securityState.isLocked) container.privacyEngine.resetToOffline()
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(5_000)
            container.securityEngine.enforceSessionTimeout()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(AmoledBlack),
    ) {
        CyronNavGraph(
            container = container,
            activity = activity,
            navController = navController,
        )

        if (securityState.hasPin && securityState.isLocked) {
            LockOverlay(
                securityState = securityState,
                activity = activity,
                onUnlockWithPin = { pin -> container.securityEngine.unlockWithPin(pin) },
                onBiometricSuccess = { container.securityEngine.unlockWithBiometric() },
            )
        }
    }

    pendingRequest?.let { request ->
        NetworkApprovalDialog(
            request = request,
            onApprove = { container.privacyEngine.approvePending() },
            onDeny = { container.privacyEngine.denyPending() },
        )
    }

    if (voiceSession.awaitingBiometric) {
        VoiceBiometricFallbackDialog(
            activity = activity,
            similarity = voiceSession.pendingSimilarity,
            reason = voiceSession.biometricReason,
            onResolved = { approved -> container.voiceRuntime.resolveBiometricFallback(approved) },
        )
    }
}

/**
 * Voice Identity fallback: when a speaker is neither confidently verified nor
 * clearly rejected, CYRON asks for BiometricPrompt instead of guessing.
 */
@Composable
private fun VoiceBiometricFallbackDialog(
    activity: FragmentActivity,
    similarity: Float,
    reason: String,
    onResolved: (Boolean) -> Unit,
) {
    val biometricGate = remember(activity) { BiometricGate(activity) }

    AlertDialog(
        onDismissRequest = { onResolved(false) },
        containerColor = SurfaceElevated,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        icon = { Icon(Icons.Rounded.Fingerprint, contentDescription = null, tint = SignalAmber) },
        title = { Text("Confirm it's you") },
        text = {
            Column {
                Text(
                    text = "The voice does not clearly match the enrolled owner (${"%.2f".format(similarity)}).",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                if (reason.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(reason, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Confirm with BiometricPrompt to continue, or cancel to ignore the command.",
                    style = MaterialTheme.typography.labelSmall,
                    color = NeonCyan,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    biometricGate.authenticate(
                        onSuccess = { onResolved(true) },
                        onFailure = { onResolved(false) },
                    )
                },
            ) {
                Text("Use biometrics", color = SignalGreen)
            }
        },
        dismissButton = {
            TextButton(onClick = { onResolved(false) }) {
                Text("Cancel", color = SignalRed)
            }
        },
    )
}

@Composable
private fun NetworkApprovalDialog(
    request: NetworkApprovalRequest,
    onApprove: () -> Unit,
    onDeny: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDeny,
        containerColor = SurfaceElevated,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        icon = {
            Icon(Icons.Rounded.Shield, contentDescription = null, tint = SignalAmber)
        },
        title = { Text("CYRON wants to use the network") },
        text = {
            Column {
                Text(
                    text = "Owner approval required. Nothing has been sent yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SignalAmber,
                )
                Spacer(Modifier.height(12.dp))
                Text("Host", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text(request.host, color = TextPrimary)
                Spacer(Modifier.height(8.dp))
                Text("URL", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text(request.url, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                Spacer(Modifier.height(8.dp))
                Text("Reason", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text(request.reason, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                Spacer(Modifier.height(8.dp))
                Text("Data disclosed", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text(request.dataDisclosed, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Approving unlocks APPROVED single-session mode until CYRON locks.",
                    style = MaterialTheme.typography.labelSmall,
                    color = NeonCyan,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onApprove) {
                Text("Approve once", color = SignalGreen)
            }
        },
        dismissButton = {
            TextButton(onClick = onDeny) {
                Text("Deny", color = SignalRed)
            }
        },
    )
}

@Composable
private fun LockOverlay(
    securityState: SecurityState,
    activity: FragmentActivity,
    onUnlockWithPin: (String) -> Boolean,
    onBiometricSuccess: () -> Unit,
) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val biometricGate = remember(activity) { BiometricGate(activity) }
    val context = LocalContext.current

    Box(
        Modifier
            .fillMaxSize()
            .background(AmoledBlack.copy(alpha = 0.98f))
            .systemBarsPadding()
            .padding(26.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Box(
                Modifier
                    .size(92.dp)
                    .clip(RoundedCornerShape(50))
                    .background(SurfaceElevated),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = NeonCyan,
                    modifier = Modifier.size(38.dp),
                )
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = "CYRON LOCKED",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Owner verification is required. The firewall has been reset to OFFLINE.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))

            if (securityState.isLockedOut) {
                DecisionBadge(
                    label = "LOCKED OUT · ${securityState.lockoutRemainingSeconds}s",
                    color = SignalAmber,
                )
            } else {
                OutlinedTextField(
                    value = pin,
                    onValueChange = {
                        pin = it.filter(Char::isDigit).take(6)
                        error = null
                    },
                    label = { Text("Owner PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Done,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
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
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "${securityState.attemptsRemaining} attempts remaining before a 60s lockout",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                )
                Spacer(Modifier.height(14.dp))
                NeonButton(
                    text = "Unlock",
                    onClick = {
                        if (onUnlockWithPin(pin)) {
                            pin = ""
                            error = null
                        } else {
                            error = "Incorrect PIN."
                            pin = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (securityState.biometricAvailable && securityState.biometricEnabled) {
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(SurfaceElevated)
                        .clickable {
                            biometricGate.authenticate(
                                onSuccess = onBiometricSuccess,
                                onFailure = { error = it },
                            )
                        }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        Icons.Rounded.Fingerprint,
                        contentDescription = null,
                        tint = SignalGreen,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Use fingerprint",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                }
            }

            if (error != null) {
                Spacer(Modifier.height(10.dp))
                Text(error.orEmpty(), style = MaterialTheme.typography.bodySmall, color = SignalRed)
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = "Session lifetime ${securityState.sessionTimeoutSeconds}s · Keystore-backed",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = context.packageName,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
            )
        }
    }
}
