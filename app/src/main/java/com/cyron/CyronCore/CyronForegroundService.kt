package com.cyron.CyronCore

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.cyron.CyronApplication
import com.cyron.LoggingEngine.LogCategory
import com.cyron.UserInterface.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Android 14-compliant microphone foreground service.
 *
 * Declares `foregroundServiceType="microphone"` in the manifest, shows a live
 * notification with a Mic ON/OFF toggle, and honours the battery rules from
 * [CyronVoiceRuntime] (listening on screen-on or while charging, quick triggers
 * through the Quick Settings tile when the device is locked).
 */
class CyronForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var container: CyronContainer
    private var stateJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        container = (application as CyronApplication).container
        createChannel()
        stateJob = serviceScope.launch {
            container.voiceRuntime.state.collectLatest { state ->
                if (state.micOn) {
                    notificationManager().notify(
                        CyronConstants.FOREGROUND_NOTIFICATION_ID,
                        buildNotification(state),
                    )
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(
            CyronConstants.FOREGROUND_NOTIFICATION_ID,
            buildNotification(container.voiceRuntime.state.value),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                0
            },
        )

        when (intent?.action) {
            ACTION_TOGGLE_MIC -> {
                val enabled = container.voiceRuntime.toggleMic()
                if (!enabled) stopSelf()
            }

            ACTION_STOP -> {
                container.voiceRuntime.stopVoiceSession()
                stopSelf()
            }

            ACTION_SYNC -> Unit
        }

        return START_STICKY
    }

    override fun onDestroy() {
        stateJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    // ------------------------------------------------------------ notification

    private fun createChannel() {
        val manager = notificationManager()
        if (manager.getNotificationChannel(CyronConstants.FOREGROUND_CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CyronConstants.FOREGROUND_CHANNEL_ID,
            "CYRON voice session",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Keeps the offline wake word and microphone session alive."
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(state: VoiceSessionState): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val toggleLabel = if (state.micOn) "Mic OFF" else "Mic ON"
        val toggleIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, CyronForegroundService::class.java).setAction(ACTION_TOGGLE_MIC),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, CyronForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val detail = when {
            state.batteryPaused -> "Paused · screen off, not charging"
            state.mode == MicMode.LISTENING -> "Listening…"
            state.mode == MicMode.PROCESSING -> "Executing on device…"
            state.mode == MicMode.SPEAKING -> "Speaking…"
            state.micOn -> "Armed · ${state.backendLabel.ifBlank { "wake word" }}"
            else -> "Microphone off"
        }

        return NotificationCompat.Builder(this, CyronConstants.FOREGROUND_CHANNEL_ID)
            .setSmallIcon(com.cyron.R.drawable.ic_cyron_foreground)
            .setContentTitle("CYRON · ${state.status.label}")
            .setContentText(detail)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openApp)
            .addAction(0, toggleLabel, toggleIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    private fun notificationManager(): NotificationManager =
        getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    companion object {
        const val ACTION_SYNC = "com.cyron.action.SYNC"
        const val ACTION_TOGGLE_MIC = "com.cyron.action.TOGGLE_MIC"
        const val ACTION_STOP = "com.cyron.action.STOP"
    }
}

/**
 * Applies the battery-aware microphone rules: listening is allowed while the
 * screen is on or the phone is charging, and paused otherwise.
 */
class CyronPowerStateReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val application = context.applicationContext as? CyronApplication ?: return
        val runtime = application.container.voiceRuntime
        when (intent.action) {
            Intent.ACTION_SCREEN_ON -> runtime.onPowerStateChange(screenOn = true)
            Intent.ACTION_SCREEN_OFF -> runtime.onPowerStateChange(screenOn = false)
            Intent.ACTION_POWER_CONNECTED -> runtime.onPowerStateChange(charging = true)
            Intent.ACTION_POWER_DISCONNECTED -> runtime.onPowerStateChange(charging = false)
            else -> return
        }
        application.container.loggingEngine.log(
            LogCategory.VOICE,
            "Power state: ${intent.action?.substringAfterLast('.')}",
        )
    }
}
