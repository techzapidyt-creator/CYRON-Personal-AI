package com.cyron.UserInterface.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyron.AndroidActionEngine.ActionResult
import com.cyron.AndroidActionEngine.ScreenAction
import com.cyron.AndroidActionEngine.ScreenController
import com.cyron.AndroidActionEngine.ScrollDirection
import com.cyron.CyronCore.CyronAccessibilityService
import com.cyron.CyronCore.CyronContainer
import com.cyron.DeviceControlEngine.DeviceSnapshot
import com.cyron.DeviceControlEngine.InstalledApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DeviceCenterUiState(
    val accessibilityConnected: Boolean = false,
    val flashlightAvailable: Boolean = false,
    val flashlightOn: Boolean = false,
    val volume: Int = 0,
    val maxVolume: Int = 15,
    val brightness: Int = 128,
    val canWriteSettings: Boolean = false,
    val stats: DeviceSnapshot = DeviceSnapshot(),
    val apps: List<InstalledApp> = emptyList(),
    val visibleApps: List<InstalledApp> = emptyList(),
    val appQuery: String = "",
    val tapQuery: String = "",
    val typeText: String = "",
    val message: String = "",
    val error: String? = null,
)

class DeviceCenterViewModel(private val container: CyronContainer) : ViewModel() {

    private val _state = MutableStateFlow(DeviceCenterUiState())
    val state: StateFlow<DeviceCenterUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            CyronAccessibilityService.connected.collect { connected ->
                _state.update { it.copy(accessibilityConnected = connected) }
            }
        }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val stats = withContext(Dispatchers.IO) { container.deviceStatsProvider.snapshot() }
            val apps = withContext(Dispatchers.IO) { container.appManager.installedApps() }
            val hardware = container.hardwareController
            _state.update {
                it.copy(
                    stats = stats,
                    apps = apps,
                    visibleApps = apps.take(60),
                    flashlightAvailable = hardware.hasFlashlight(),
                    flashlightOn = hardware.isFlashlightOn(),
                    volume = hardware.mediaVolume(),
                    maxVolume = hardware.maxMediaVolume(),
                    brightness = hardware.brightness(),
                    canWriteSettings = hardware.canWriteSettings(),
                )
            }
        }
    }

    // ---------------------------------------------------------- screen control

    fun screenAction(action: ScreenAction) = report(ScreenController.perform(action))

    fun scroll(direction: ScrollDirection) = report(ScreenController.scroll(direction))

    fun setTapQuery(query: String) {
        _state.update { it.copy(tapQuery = query) }
    }

    fun tapByLabel() {
        val query = _state.value.tapQuery
        if (query.isBlank()) {
            _state.update { it.copy(error = "Enter a visible label to tap") }
            return
        }
        report(ScreenController.clickByLabel(query))
    }

    fun setTypeText(text: String) {
        _state.update { it.copy(typeText = text) }
    }

    fun typeIntoFocusedField(consentGranted: Boolean) {
        report(ScreenController.typeText(_state.value.typeText, consentGranted))
    }

    fun pressEnter() = report(ScreenController.pressEnter())

    // ----------------------------------------------------------------- hardware

    fun toggleFlashlight() {
        val on = container.hardwareController.toggleFlashlight()
        _state.update {
            it.copy(
                flashlightOn = on,
                error = if (on || !it.flashlightAvailable) null else "The flashlight could not be toggled",
            )
        }
    }

    fun setVolume(value: Int) {
        container.hardwareController.setMediaVolume(value)
        _state.update { it.copy(volume = container.hardwareController.mediaVolume()) }
    }

    fun setBrightness(value: Int) {
        val updated = container.hardwareController.setBrightness(value)
        _state.update {
            it.copy(
                brightness = container.hardwareController.brightness(),
                error = if (updated) null else "Grant “Modify system settings” to change brightness",
            )
        }
    }

    fun openWifi() = container.hardwareController.openWifiSettings()

    fun openBluetooth() = container.hardwareController.openBluetoothSettings()

    fun openAccessibilitySettings() = container.hardwareController.openAccessibilitySettings()

    fun openWriteSettings() = container.hardwareController.startWriteSettingsPermission()

    // --------------------------------------------------------------------- apps

    fun setAppQuery(query: String) {
        _state.update { it.copy(appQuery = query) }
    }

    fun searchApps() {
        val query = _state.value.appQuery
        viewModelScope.launch {
            val results = withContext(Dispatchers.IO) { container.appManager.search(query) }
            _state.update { it.copy(visibleApps = results, error = null) }
        }
    }

    fun launchApp(packageName: String) {
        val launched = container.appManager.launch(packageName)
        _state.update {
            it.copy(
                message = if (launched) "Opened app" else "",
                error = if (launched) null else "That app could not be opened",
            )
        }
    }

    private fun report(result: ActionResult) {
        _state.update {
            it.copy(message = result.message, error = if (result.success) null else result.message)
        }
    }
}
