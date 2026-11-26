package com.cyron.CyronCore

import android.app.ActivityManager
import android.content.Context
import android.os.BatteryManager

/** Human-readable device identity used by the diagnostics screen. */
object DeviceProfile {

    fun summary(context: Context): String {
        val manufacturer = android.os.Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
        val model = android.os.Build.MODEL
        val sdk = android.os.Build.VERSION.SDK_INT
        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val capacity = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 0
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memoryInfo)
        val ramGb = String.format("%.1f", memoryInfo.totalMem / 1024.0 / 1024.0 / 1024.0)
        return "$manufacturer $model · Android $sdk · ${ramGb}GB RAM · $capacity% battery"
    }

    fun colorOsHint(): String =
        "OPPO ColorOS may kill microphone access in the background. Allow CYRON to run without battery restrictions."
}
