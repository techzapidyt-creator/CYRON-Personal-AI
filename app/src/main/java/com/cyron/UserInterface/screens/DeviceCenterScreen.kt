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
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cyron.AndroidActionEngine.ScreenAction
import com.cyron.AndroidActionEngine.ScrollDirection
import com.cyron.CyronCore.CyronContainer
import com.cyron.DeviceControlEngine.InstalledApp
import com.cyron.UserInterface.components.CyronTopBar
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
import com.cyron.UserInterface.theme.SignalGreen
import com.cyron.UserInterface.theme.SurfaceElevated
import com.cyron.UserInterface.theme.TextMuted
import com.cyron.UserInterface.theme.TextPrimary
import com.cyron.UserInterface.theme.TextSecondary
import com.cyron.UserInterface.viewmodel.CyronViewModelFactory
import com.cyron.UserInterface.viewmodel.DeviceCenterViewModel

@Composable
fun DeviceCenterScreen(container: CyronContainer, onBack: () -> Unit) {
    val viewModel: DeviceCenterViewModel = viewModel(
        factory = CyronViewModelFactory(container),
        key = "device_center",
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var typingConsent by remember { mutableStateOf(false) }
    var volume by remember(state.volume) { mutableStateOf(state.volume.toFloat()) }
    var brightness by remember(state.brightness) { mutableStateOf(state.brightness.toFloat()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AmoledBlack)
            .verticalScroll(rememberScrollState())
            .systemBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        CyronTopBar(
            title = "Device Control",
            subtitle = "Screen control, apps and hardware",
            onBack = onBack,
        )
        Spacer(Modifier.height(8.dp))

        // ------------------------------------------------------ screen control
        SectionCard(title = "Screen control", accent = NeonCyan) {
            LabelValueRow(
                label = "Accessibility service",
                value = if (state.accessibilityConnected) "Connected" else "Not enabled",
                valueColor = if (state.accessibilityConnected) SignalGreen else NeonMagenta,
            )
            if (!state.accessibilityConnected) {
                Spacer(Modifier.height(8.dp))
                GhostButton(
                    text = "Enable Screen Control",
                    onClick = { container.hardwareController.openAccessibilitySettings() },
                    icon = Icons.Rounded.Settings,
                    accent = NeonMagenta,
                )
            }
            Spacer(Modifier.height(12.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SCREEN_ACTIONS) { action ->
                    GhostButton(
                        text = action.label,
                        onClick = { viewModel.screenAction(action) },
                        enabled = state.accessibilityConnected,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("Scroll", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScrollButton(Icons.Rounded.KeyboardArrowLeft, "Left", state.accessibilityConnected) {
                    viewModel.scroll(ScrollDirection.LEFT)
                }
                ScrollButton(Icons.Rounded.KeyboardArrowRight, "Right", state.accessibilityConnected) {
                    viewModel.scroll(ScrollDirection.RIGHT)
                }
                ScrollButton(Icons.Rounded.KeyboardArrowUp, "Up", state.accessibilityConnected) {
                    viewModel.scroll(ScrollDirection.UP)
                }
                ScrollButton(Icons.Rounded.KeyboardArrowDown, "Down", state.accessibilityConnected) {
                    viewModel.scroll(ScrollDirection.DOWN)
                }
            }

            Spacer(Modifier.height(14.dp))
            CyronField(
                value = state.tapQuery,
                onValueChange = viewModel::setTapQuery,
                label = "Tap a visible label",
                hint = "For example “Wi-Fi” or “Send”",
            )
            Spacer(Modifier.height(8.dp))
            GhostButton(
                text = "Tap by label",
                onClick = viewModel::tapByLabel,
                enabled = state.accessibilityConnected,
                icon = Icons.Rounded.Search,
                accent = NeonCyan,
            )

            Spacer(Modifier.height(14.dp))
            CyronField(
                value = state.typeText,
                onValueChange = viewModel::setTypeText,
                label = "Type into the focused field",
                hint = "CYRON types only where your cursor already is",
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "I consent to CYRON typing this text",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = typingConsent,
                    onCheckedChange = { typingConsent = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = AmoledBlack,
                        checkedTrackColor = NeonCyan,
                        uncheckedTrackColor = BorderSubtle,
                    ),
                )
            }
            Spacer(Modifier.height(8.dp))
            GhostButton(
                text = "Type text",
                onClick = { viewModel.typeIntoFocusedField(typingConsent) },
                enabled = state.accessibilityConnected && typingConsent && state.typeText.isNotBlank(),
                accent = NeonViolet,
            )
        }

        Spacer(Modifier.height(14.dp))

        // ----------------------------------------------------------- hardware
        SectionCard(title = "Hardware", accent = SignalGreen) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.FlashlightOn,
                    contentDescription = null,
                    tint = if (state.flashlightOn) SignalGreen else TextMuted,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Flashlight",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = state.flashlightOn,
                    onCheckedChange = { viewModel.toggleFlashlight() },
                    enabled = state.flashlightAvailable,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = AmoledBlack,
                        checkedTrackColor = SignalGreen,
                        uncheckedTrackColor = BorderSubtle,
                    ),
                )
            }

            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.VolumeUp, null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("Media volume", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Spacer(Modifier.weight(1f))
                Text("${state.volume}/${state.maxVolume}", color = NeonCyan, style = MaterialTheme.typography.bodySmall)
            }
            Slider(
                value = volume,
                onValueChange = { volume = it },
                onValueChangeFinished = { viewModel.setVolume(volume.toInt()) },
                valueRange = 0f..state.maxVolume.toFloat().coerceAtLeast(1f),
                colors = SliderDefaults.colors(
                    thumbColor = NeonCyan,
                    activeTrackColor = NeonCyan,
                    inactiveTrackColor = BorderSubtle,
                ),
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.BrightnessMedium, null, tint = NeonViolet, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("Brightness", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Spacer(Modifier.weight(1f))
                Text("${state.brightness}/255", color = NeonViolet, style = MaterialTheme.typography.bodySmall)
            }
            Slider(
                value = brightness,
                onValueChange = { brightness = it },
                onValueChangeFinished = { viewModel.setBrightness(brightness.toInt()) },
                valueRange = 1f..255f,
                colors = SliderDefaults.colors(
                    thumbColor = NeonViolet,
                    activeTrackColor = NeonViolet,
                    inactiveTrackColor = BorderSubtle,
                ),
            )
            if (!state.canWriteSettings) {
                GhostButton(
                    text = "Allow brightness control",
                    onClick = { viewModel.openWriteSettings() },
                    accent = NeonMagenta,
                )
                Spacer(Modifier.height(8.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton(
                    text = "Wi-Fi",
                    onClick = { viewModel.openWifi() },
                    icon = Icons.Rounded.Wifi,
                    accent = NeonCyan,
                )
                GhostButton(
                    text = "Bluetooth",
                    onClick = { viewModel.openBluetooth() },
                    icon = Icons.Rounded.Bluetooth,
                    accent = NeonViolet,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // --------------------------------------------------------------- stats
        SectionCard(title = "Device health", accent = NeonCyan) {
            MetricBar(
                label = "Battery ${state.stats.batteryPercent}% · ${state.stats.batteryHealth.label}",
                valueText = "${"%.1f".format(state.stats.temperatureC)}°C",
                progress = state.stats.batteryPercent / 100f,
                accent = SignalGreen,
            )
            Spacer(Modifier.height(12.dp))
            MetricBar(
                label = "RAM",
                valueText = "${state.stats.ramUsedMb} / ${state.stats.ramTotalMb} MB",
                progress = state.stats.ramPercent.coerceIn(0.02f, 1f),
                accent = NeonCyan,
            )
            Spacer(Modifier.height(12.dp))
            MetricBar(
                label = "Storage",
                valueText = "${state.stats.storageFreeMb} MB free",
                progress = state.stats.storagePercent.coerceIn(0.02f, 1f),
                accent = NeonViolet,
            )
            Spacer(Modifier.height(10.dp))
            LabelValueRow(
                label = "Power",
                value = if (state.stats.isCharging) "Charging · ${state.stats.chargingSource}" else "On battery",
                valueColor = if (state.stats.isCharging) SignalGreen else TextPrimary,
            )
            Spacer(Modifier.height(6.dp))
            GhostButton(text = "Refresh stats", onClick = viewModel::refresh, accent = TextSecondary)
        }

        Spacer(Modifier.height(14.dp))

        // ---------------------------------------------------------------- apps
        SectionCard(
            title = "Applications",
            subtitle = "${state.apps.size} launchable apps · search in English or Hindi",
            accent = NeonViolet,
        ) {
            CyronField(
                value = state.appQuery,
                onValueChange = viewModel::setAppQuery,
                label = "Search apps",
                hint = "कैमरा · settings · WhatsApp",
                trailing = {
                    GhostButton(
                        text = "Search",
                        onClick = viewModel::searchApps,
                        icon = Icons.Rounded.Search,
                        accent = NeonViolet,
                    )
                },
            )
            Spacer(Modifier.height(10.dp))
            val shown = state.visibleApps.take(20)
            shown.forEach { app ->
                AppRow(app) { viewModel.launchApp(app.packageName) }
            }
            if (state.visibleApps.size > shown.size) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Showing ${shown.size} of ${state.visibleApps.size} — refine the search",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                )
            }
            if (state.visibleApps.isEmpty()) {
                Text(
                    text = "No matching apps.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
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
}

@Composable
private fun ScrollButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceElevated)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = label, tint = if (enabled) NeonCyan else TextMuted)
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
    }
}

@Composable
private fun CyronField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    hint: String,
    trailing: (@Composable () -> Unit)? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text(hint, color = TextMuted) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        trailingIcon = trailing,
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
}

@Composable
private fun AppRow(app: InstalledApp, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Apps, null, tint = NeonViolet, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = app.label,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = listOfNotNull(app.hindiLabel, app.packageName).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
            )
        }
        Icon(Icons.Rounded.KeyboardArrowRight, null, tint = TextSecondary, modifier = Modifier.size(18.dp))
    }
}

private val SCREEN_ACTIONS = listOf(
    ScreenAction.BACK,
    ScreenAction.HOME,
    ScreenAction.RECENTS,
    ScreenAction.NOTIFICATIONS,
    ScreenAction.QUICK_SETTINGS,
)
