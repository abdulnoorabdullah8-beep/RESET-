package com.example.focus

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

object DeepFocusScheduler {
    const val CHANNEL_ACTIVE = "deep_focus_active"
    const val CHANNEL_ALERTS = "deep_focus_alerts"

    const val NOTIFICATION_ID_ACTIVE = 4101
    const val NOTIFICATION_ID_BLOCKED = 4102
    const val NOTIFICATION_ID_COMPLETE = 4103

    const val ACTION_START_SCHEDULED = "com.example.focus.ACTION_START_SCHEDULED"
    const val ACTION_EXPIRE_SESSION = "com.example.focus.ACTION_EXPIRE_SESSION"
    const val ACTION_STOP_FROM_NOTIFICATION = "com.example.focus.ACTION_STOP_FROM_NOTIFICATION"

    private const val REQ_START = 4201
    private const val REQ_EXPIRE = 4202

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return

        val activeChannel = NotificationChannel(
            CHANNEL_ACTIVE,
            "Deep Focus Session",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Shows remaining time and controls while a Deep Focus session is active."
            setShowBadge(false)
        }

        val alertsChannel = NotificationChannel(
            CHANNEL_ALERTS,
            "Deep Focus Alerts",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Alerts when a distracted app is blocked or a Deep Focus session finishes."
        }

        nm.createNotificationChannel(activeChannel)
        nm.createNotificationChannel(alertsChannel)
    }

    fun scheduleStart(context: Context, triggerAtWallMs: Long) {
        scheduleAlarm(context, triggerAtWallMs, ACTION_START_SCHEDULED, REQ_START)
    }

    fun scheduleExpiry(context: Context, triggerAtWallMs: Long) {
        scheduleAlarm(context, triggerAtWallMs, ACTION_EXPIRE_SESSION, REQ_EXPIRE)
    }

    fun cancelStart(context: Context) {
        cancelAlarm(context, ACTION_START_SCHEDULED, REQ_START)
    }

    fun cancelExpiry(context: Context) {
        cancelAlarm(context, ACTION_EXPIRE_SESSION, REQ_EXPIRE)
    }

    fun cancelAll(context: Context) {
        cancelStart(context)
        cancelExpiry(context)
    }

    private fun scheduleAlarm(
        context: Context,
        triggerAtWallMs: Long,
        action: String,
        requestCode: Int,
    ) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            Intent(context, DeepFocusAlarmReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val safeTrigger = triggerAtWallMs.coerceAtLeast(System.currentTimeMillis() + 1_000L)
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.canScheduleExactAlarms()
        } else {
            true
        }
        runCatching {
            if (canExact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeTrigger, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeTrigger, pi)
            }
        }.onFailure {
            runCatching { am.set(AlarmManager.RTC_WAKEUP, safeTrigger, pi) }
        }
    }

    private fun cancelAlarm(context: Context, action: String, requestCode: Int) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            Intent(context, DeepFocusAlarmReceiver::class.java).setAction(action),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        am.cancel(pi)
        pi.cancel()
    }
}
