package com.cyron.CyronCore

import android.content.Context
import android.os.Build

/** Reads live RAM and battery telemetry for the dashboard. */
class SystemStatsProvider(context: Context) {

    private val appContext = context.applicationContext

    fun snapshot(): SystemStats {
        val activityManager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        val memoryInfo = android.app.ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memoryInfo)

        val totalMb = (memoryInfo.totalMem / (1024 * 1024)).toInt()
        val availableMb = (memoryInfo.availMem / (1024 * 1024)).toInt()
        val usedMb = (totalMb - availableMb).coerceAtLeast(0)

        val batteryManager = appContext.getSystemService(Context.BATTERY_SERVICE) as? android.os.BatteryManager
        val battery = batteryManager?.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
            ?.coerceIn(0, 100) ?: 0
        val charging = batteryManager?.isCharging ?: false

        return SystemStats(
            ramUsedMb = usedMb,
            ramTotalMb = totalMb,
            batteryPercent = battery,
            isCharging = charging,
            capturedAt = System.currentTimeMillis(),
        )
    }

    val hardwareLabel: String
        get() = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
}
