package com.cyron.DeviceControlEngine

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs

enum class BatteryHealth(val label: String) {
    GOOD("Good"),
    OVERHEAT("Overheating"),
    DEAD("Replace soon"),
    OVER_VOLTAGE("Over voltage"),
    COLD("Too cold"),
    FAILURE("Failure"),
    UNKNOWN("Unknown"),
}

data class DeviceSnapshot(
    val batteryPercent: Int = 0,
    val batteryHealth: BatteryHealth = BatteryHealth.UNKNOWN,
    val temperatureC: Float = 0f,
    val isCharging: Boolean = false,
    val chargingSource: String = "Battery",
    val ramUsedMb: Int = 0,
    val ramTotalMb: Int = 0,
    val storageUsedMb: Int = 0,
    val storageTotalMb: Int = 0,
    val storageFreeMb: Int = 0,
) {
    val ramPercent: Float
        get() = if (ramTotalMb <= 0) 0f else ramUsedMb.toFloat() / ramTotalMb

    val storagePercent: Float
        get() = if (storageTotalMb <= 0) 0f else storageUsedMb.toFloat() / storageTotalMb
}

/** Live battery, memory and storage telemetry for the Device Control Center. */
class DeviceStatsProvider(context: Context) {

    private val appContext = context.applicationContext

    fun snapshot(): DeviceSnapshot {
        val battery = batterySnapshot()
        val activityManager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo()
        runCatching { activityManager?.getMemoryInfo(memoryInfo) }

        val totalMb = (memoryInfo.totalMem / MB).toInt()
        val availableMb = (memoryInfo.availMem / MB).toInt()

        val stat = runCatching { StatFs(Environment.getDataDirectory().absolutePath) }.getOrNull()
        val storageTotalMb = if (stat != null) (stat.blockCountLong * stat.blockSizeLong / MB).toInt() else 0
        val storageFreeMb = if (stat != null) (stat.availableBlocksLong * stat.blockSizeLong / MB).toInt() else 0

        return battery.copy(
            ramUsedMb = (totalMb - availableMb).coerceAtLeast(0),
            ramTotalMb = totalMb,
            storageUsedMb = (storageTotalMb - storageFreeMb).coerceAtLeast(0),
            storageTotalMb = storageTotalMb,
            storageFreeMb = storageFreeMb,
        )
    }

    private fun batterySnapshot(): DeviceSnapshot {
        val intent = runCatching {
            appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull() ?: return DeviceSnapshot()

        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val percent = (level * 100 / scale).coerceIn(0, 100)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val temperature = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
        val health = when (intent.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> BatteryHealth.GOOD
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> BatteryHealth.OVERHEAT
            BatteryManager.BATTERY_HEALTH_DEAD -> BatteryHealth.DEAD
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> BatteryHealth.OVER_VOLTAGE
            BatteryManager.BATTERY_HEALTH_COLD -> BatteryHealth.COLD
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> BatteryHealth.FAILURE
            else -> BatteryHealth.UNKNOWN
        }
        val chargingSource = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC charger"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            else -> "Battery"
        }
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        return DeviceSnapshot(
            batteryPercent = percent,
            batteryHealth = health,
            temperatureC = temperature,
            isCharging = isCharging,
            chargingSource = chargingSource,
        )
    }

    private companion object {
        const val MB = 1024L * 1024L
    }
}
