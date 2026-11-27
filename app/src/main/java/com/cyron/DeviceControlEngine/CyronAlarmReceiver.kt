package com.cyron.DeviceControlEngine

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import androidx.core.app.NotificationCompat
import com.cyron.R
import com.cyron.UserInterface.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Rings CYRON alarms and timers: high-importance notification, alarm sound and
 * vibration. The loop stops on the notification action or after 45 seconds so
 * a missed alarm can never ring forever.
 */
class CyronAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_STOP) {
            stopRinging()
            return
        }

        val kind = intent.getStringExtra(EXTRA_KIND).orEmpty()
        val label = intent.getStringExtra(EXTRA_LABEL).orEmpty()
        val hour = intent.getIntExtra(EXTRA_HOUR, -1)
        val minute = intent.getIntExtra(EXTRA_MINUTE, -1)

        val title = when {
            kind == KIND_TIMER -> label.ifBlank { "CYRON timer finished" }
            hour >= 0 && minute >= 0 -> "Alarm · %02d:%02d".format(hour, minute)
            else -> "CYRON alarm"
        }

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureChannel(context, manager)

        val openApp = PendingIntent.getActivity(
            context,
            REQUEST_OPEN,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getBroadcast(
            context,
            REQUEST_STOP,
            Intent(context, CyronAlarmReceiver::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_cyron_foreground)
            .setContentTitle(title)
            .setContentText(if (label.isBlank()) "Tap to open CYRON" else label)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(openApp)
            .setFullScreenIntent(openApp, true)
            .addAction(0, "Stop", stop)
            .build()

        runCatching { manager.notify(NOTIFICATION_ID, notification) }

        if (kind == KIND_TIMER) {
            markTimerStopped(context, intent.getLongExtra(EXTRA_ID, -1L))
        }

        startRinging(context)
    }

    /**
     * A fired timer is no longer running: clear the flag in the encrypted
     * memory database so the Memory Center stops showing it as active.
     */
    private fun markTimerStopped(context: Context, timerId: Long) {
        if (timerId <= 0L) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                AlarmLifecycle.markTimerStopped(context.applicationContext, timerId)
            } catch (failure: Throwable) {
                Log.w(TAG, "Could not mark timer $timerId stopped", failure)
            } finally {
                pending.finish()
            }
        }
    }

    private fun startRinging(context: Context) {
        stopRinging()
        val ringtone = runCatching {
            RingtoneManager.getRingtone(
                context.applicationContext,
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
            )
        }.getOrNull()
        ringtone?.apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            }
            runCatching { play() }
        }
        activeRingtone = ringtone

        val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        vibrator?.let { device ->
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    device.vibrate(
                        VibrationEffect.createWaveform(
                            longArrayOf(0, 700, 500, 700, 500, 700),
                            0,
                        ),
                    )
                } else {
                    @Suppress("DEPRECATION")
                    device.vibrate(longArrayOf(0, 700, 500, 700, 500, 700), 0)
                }
            }
        }
        activeVibrator = vibrator

        Handler(Looper.getMainLooper()).postDelayed({ stopRinging() }, RING_TIMEOUT_MS)
    }

    private fun stopRinging() {
        runCatching { activeRingtone?.stop() }
        activeRingtone = null
        runCatching { activeVibrator?.cancel() }
        activeVibrator = null
    }

    private fun ensureChannel(context: Context, manager: NotificationManager) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "CYRON alarms",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Alarms and timers scheduled with CYRON"
            enableVibration(true)
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            setBypassDnd(true)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val ACTION_RING = "com.cyron.action.ALARM_RING"
        const val ACTION_STOP = "com.cyron.action.ALARM_STOP"
        const val EXTRA_KIND = "kind"
        const val EXTRA_ID = "id"
        const val EXTRA_LABEL = "label"
        const val EXTRA_HOUR = "hour"
        const val EXTRA_MINUTE = "minute"
        const val KIND_ALARM = "alarm"
        const val KIND_TIMER = "timer"

        private const val TAG = "CyronAlarmReceiver"
        private const val CHANNEL_ID = "cyron_alarms"
        private const val NOTIFICATION_ID = 4101
        private const val REQUEST_OPEN = 7
        private const val REQUEST_STOP = 8
        private const val RING_TIMEOUT_MS = 45_000L

        @Volatile
        private var activeRingtone: Ringtone? = null

        @Volatile
        private var activeVibrator: Vibrator? = null
    }
}
