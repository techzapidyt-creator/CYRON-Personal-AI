package com.cyron.DeviceControlEngine

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.cyron.UserInterface.MainActivity
import java.util.Calendar

/**
 * Real Android alarm scheduling for CYRON alarms and timers.
 *
 * Alarms use [AlarmManager.setAlarmClock] so they ring even in Doze and show the
 * system alarm icon; when the owner has not granted "Alarms & reminders"
 * (SCHEDULE_EXACT_ALARM) CYRON falls back to an inexact wake-up instead of
 * silently dropping the alarm.
 */
class AlarmScheduler(context: Context) {

    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    val canScheduleExact: Boolean
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { alarmManager.canScheduleExactAlarms() }.getOrDefault(false)
        } else {
            true
        }

    fun nextOccurrence(hour: Int, minute: Int, now: Long = System.currentTimeMillis()): Long {
        val calendar = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (calendar.timeInMillis <= now) calendar.add(Calendar.DAY_OF_YEAR, 1)
        return calendar.timeInMillis
    }

    /** Schedules a repeating-by-day alarm at [hour]:[minute]. */
    fun scheduleAlarm(id: Long, label: String, hour: Int, minute: Int): Boolean {
        val triggerAt = nextOccurrence(hour, minute)
        return schedule(
            triggerAt,
            pendingIntent(id, CyronAlarmReceiver.KIND_ALARM, id, label, hour, minute),
            asAlarmClock = true,
        )
    }

    /** Schedules a one-shot timer that rings after [durationSeconds]. */
    fun scheduleTimer(id: Long, label: String, durationSeconds: Int): Boolean {
        val delay = durationSeconds.coerceAtLeast(1) * 1000L
        return schedule(
            System.currentTimeMillis() + delay,
            pendingIntent(id + TIMER_ID_OFFSET, CyronAlarmReceiver.KIND_TIMER, id, label, 0, 0),
            asAlarmClock = false,
        )
    }

    fun cancelAlarm(id: Long) =
        cancel(pendingIntent(id, CyronAlarmReceiver.KIND_ALARM, id, "", 0, 0))

    fun cancelTimer(id: Long) =
        cancel(pendingIntent(id + TIMER_ID_OFFSET, CyronAlarmReceiver.KIND_TIMER, id, "", 0, 0))

    private fun schedule(triggerAt: Long, pending: PendingIntent, asAlarmClock: Boolean): Boolean {
        val showIntent = PendingIntent.getActivity(
            appContext,
            SHOW_REQUEST,
            Intent(appContext, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        return runCatching {
            when {
                asAlarmClock && canScheduleExact -> {
                    alarmManager.setAlarmClock(
                        AlarmManager.AlarmClockInfo(triggerAt, showIntent),
                        pending,
                    )
                    true
                }

                canScheduleExact -> {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAt,
                        pending,
                    )
                    true
                }

                else -> {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAt,
                        pending,
                    )
                    true
                }
            }
        }.getOrDefault(false)
    }

    private fun cancel(pending: PendingIntent) {
        runCatching {
            alarmManager.cancel(pending)
            pending.cancel()
        }
    }

    private fun pendingIntent(
        requestCode: Long,
        kind: String,
        id: Long,
        label: String,
        hour: Int,
        minute: Int,
    ): PendingIntent {
        val intent = Intent(appContext, CyronAlarmReceiver::class.java)
            .setAction(CyronAlarmReceiver.ACTION_RING)
            .putExtra(CyronAlarmReceiver.EXTRA_KIND, kind)
            .putExtra(CyronAlarmReceiver.EXTRA_ID, id)
            .putExtra(CyronAlarmReceiver.EXTRA_LABEL, label)
            .putExtra(CyronAlarmReceiver.EXTRA_HOUR, hour)
            .putExtra(CyronAlarmReceiver.EXTRA_MINUTE, minute)
        return PendingIntent.getBroadcast(
            appContext,
            requestCode.toInt(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private companion object {
        /** Keeps alarm and timer request codes from colliding. */
        const val TIMER_ID_OFFSET = 1_000_000L
        const val SHOW_REQUEST = 42
    }
}
