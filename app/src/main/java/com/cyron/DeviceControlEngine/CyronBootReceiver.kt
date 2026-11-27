package com.cyron.DeviceControlEngine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Android clears every pending AlarmManager alarm on reboot. This receiver
 * re-arms the owner's enabled alarms and running timers from the encrypted
 * memory database once the device has booted (and the Keystore is unlocked).
 */
class CyronBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != ACTION_QUICKBOOT_POWERON &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }

        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val restored = AlarmLifecycle.restoreAfterBoot(context.applicationContext)
                Log.i(TAG, "Restored $restored alarm/timer schedule(s) after $action")
            } catch (failure: Throwable) {
                Log.w(TAG, "Could not restore alarms after $action", failure)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "CyronBootReceiver"
        const val ACTION_QUICKBOOT_POWERON = "android.intent.action.QUICKBOOT_POWERON"
    }
}
