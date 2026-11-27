package com.cyron.DeviceControlEngine

import android.content.Context
import com.cyron.LoggingEngine.LoggingEngine
import com.cyron.MemoryEngine.MemoryEngine
import com.cyron.SecurityEngine.KeystoreVault

/**
 * Alarm/timer lifecycle work that runs outside the UI (broadcast receivers).
 *
 * Receivers have no [com.cyron.CyronCore.CyronContainer], so they open the same
 * SQLCipher memory database through the same Keystore-wrapped passphrase and
 * close it as soon as the work is done.
 */
object AlarmLifecycle {

    private fun memoryEngine(context: Context): MemoryEngine {
        val appContext = context.applicationContext
        return MemoryEngine(
            appContext,
            KeystoreVault(appContext),
            LoggingEngine(appContext),
            AlarmScheduler(appContext),
        )
    }

    /** Re-arms enabled alarms and still-running timers after a reboot. */
    suspend fun restoreAfterBoot(context: Context): Int {
        val memory = memoryEngine(context)
        return try {
            memory.reschedulePendingEvents()
        } finally {
            memory.close()
        }
    }

    /** Marks a fired timer as stopped so the Memory Center stops showing it as running. */
    suspend fun markTimerStopped(context: Context, timerId: Long) {
        val memory = memoryEngine(context)
        try {
            memory.markTimerFired(timerId)
        } finally {
            memory.close()
        }
    }
}
