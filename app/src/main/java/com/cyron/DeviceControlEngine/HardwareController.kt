package com.cyron.DeviceControlEngine

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.Settings

/**
 * Direct hardware control: torch, media volume, screen brightness and the
 * system settings panels for Wi-Fi and Bluetooth.
 */
class HardwareController(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val cameraManager = appContext.getSystemService(Context.CAMERA_SERVICE) as CameraManager

    private var torchEnabled = false

    // ------------------------------------------------------------- flashlight

    fun hasFlashlight(): Boolean = backCameraId() != null

    fun isFlashlightOn(): Boolean = torchEnabled

    fun setFlashlight(enabled: Boolean): Boolean {
        val cameraId = backCameraId() ?: return false
        return runCatching {
            cameraManager.setTorchMode(cameraId, enabled)
            torchEnabled = enabled
            true
        }.getOrDefault(false)
    }

    fun toggleFlashlight(): Boolean = setFlashlight(!torchEnabled)

    private fun backCameraId(): String? = runCatching {
        cameraManager.cameraIdList.firstOrNull { id ->
            val characteristics = cameraManager.getCameraCharacteristics(id)
            val hasFlash = characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            val facing = characteristics.get(CameraCharacteristics.LENS_FACING)
            hasFlash && facing == CameraCharacteristics.LENS_FACING_BACK
        } ?: cameraManager.cameraIdList.firstOrNull { id ->
            cameraManager.getCameraCharacteristics(id)
                .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
    }.getOrNull()

    // ----------------------------------------------------------------- volume

    fun mediaVolume(): Int = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)

    fun maxMediaVolume(): Int = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)

    fun setMediaVolume(value: Int): Boolean = runCatching {
        audioManager.setStreamVolume(
            AudioManager.STREAM_MUSIC,
            value.coerceIn(0, maxMediaVolume()),
            0,
        )
        true
    }.getOrDefault(false)

    fun adjustMediaVolume(delta: Int): Int {
        val target = (mediaVolume() + delta).coerceIn(0, maxMediaVolume())
        setMediaVolume(target)
        return target
    }

    // ------------------------------------------------------------- brightness

    fun brightness(): Int = runCatching {
        Settings.System.getInt(appContext.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
    }.getOrDefault(128)

    fun maxBrightness(): Int = 255

    fun canWriteSettings(): Boolean = Settings.System.canWrite(appContext)

    fun settingsWriteIntent(): Intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${appContext.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    } else {
        Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun startWriteSettingsPermission(): Boolean = start(settingsWriteIntent())

    fun setBrightness(value: Int): Boolean {
        if (!canWriteSettings()) return false
        return runCatching {
            Settings.System.putInt(
                appContext.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS,
                value.coerceIn(1, maxBrightness()),
            )
        }.getOrDefault(false)
    }

    // ---------------------------------------------------------------- panels

    fun openWifiSettings(): Boolean = start(Intent(Settings.ACTION_WIFI_SETTINGS))

    fun openBluetoothSettings(): Boolean = start(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))

    fun openDisplaySettings(): Boolean = start(Intent(Settings.ACTION_DISPLAY_SETTINGS))

    fun openSoundSettings(): Boolean = start(Intent(Settings.ACTION_SOUND_SETTINGS))

    fun openAppDetails(packageName: String): Boolean =
        start(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName"),
            ),
        )

    fun openAccessibilitySettings(): Boolean = start(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

    private fun start(intent: Intent): Boolean = runCatching {
        appContext.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)
}
