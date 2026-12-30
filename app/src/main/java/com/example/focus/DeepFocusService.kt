package com.example.focus

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.DeepFocusStatus
import com.example.data.model.DeepFocusTimeUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground Service (specialUse) running strictly while a user-initiated Deep Focus
 * session is ACTIVE. Updates the ongoing countdown notification, checks expiry, and
 * polls UsageStatsManager for distracting app launches when Usage Access is granted.
 */
class DeepFocusService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var monitorJob: Job? = null
    private var lastEventTimeMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        DeepFocusScheduler.ensureChannels(this)
        lastEventTimeMs = System.currentTimeMillis() - 2_000L
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val state = DeepFocusController.refresh(this)
        if (state.status != DeepFocusStatus.ACTIVE) {
            stopSelf()
            return START_NOT_STICKY
        }

        val perms = DeepFocusPermissions.check(this, DeepFocusStore(this))
        val notification = buildNotification(
            remainingSeconds = state.remainingSeconds,
            blockedAppCount = state.selectedPackages.size,
            blockingActive = state.selectedPackages.isNotEmpty() && perms.canDetectBlockedApps,
            callsOnlyActive = state.callsOnlyApplied && perms.dndAccessGranted,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                DeepFocusScheduler.NOTIFICATION_ID_ACTIVE,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(DeepFocusScheduler.NOTIFICATION_ID_ACTIVE, notification)
        }

        startMonitorLoop()
        return START_STICKY
    }

    private fun startMonitorLoop() {
        if (monitorJob?.isActive == true) return
        val nm = getSystemService(NotificationManager::class.java)
        monitorJob = serviceScope.launch {
            var lastNotificationSecond = -1
            while (isActive) {
                val store = DeepFocusStore(this@DeepFocusService)
                val current = store.loadActiveState()
                if (current.status != DeepFocusStatus.ACTIVE) {
                    stopSelf()
                    break
                }

                val nowElapsed = SystemClock.elapsedRealtime()
                val nowWall = System.currentTimeMillis()
                if (DeepFocusTimeUtils.isExpired(current, nowElapsed, nowWall)) {
                    DeepFocusController.endSession(this@DeepFocusService, expiredNaturally = true)
                    stopSelf()
                    break
                }

                val perms = DeepFocusPermissions.check(this@DeepFocusService, store)
                val blockingActive = current.selectedPackages.isNotEmpty() && perms.canDetectBlockedApps
                val callsOnlyActive = current.callsOnlyApplied && perms.dndAccessGranted
                val remainingSec = DeepFocusTimeUtils.computeRemainingSeconds(current, nowElapsed, nowWall)
                if (remainingSec != lastNotificationSecond) {
                    lastNotificationSecond = remainingSec
                    val updated = buildNotification(
                        remainingSeconds = remainingSec,
                        blockedAppCount = current.selectedPackages.size,
                        blockingActive = blockingActive,
                        callsOnlyActive = callsOnlyActive,
                    )
                    runCatching { nm?.notify(DeepFocusScheduler.NOTIFICATION_ID_ACTIVE, updated) }
                }

                if (current.selectedPackages.isNotEmpty() && perms.usageAccessGranted) {
                    val foregroundPkg = queryLatestForegroundPackage(nowWall)
                    if (foregroundPkg != null && DeepFocusController.shouldBlockPackage(this@DeepFocusService, foregroundPkg)) {
                        DeepFocusController.onBlockedAppDetected(this@DeepFocusService, foregroundPkg)
                    }
                }

                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private fun queryLatestForegroundPackage(nowWall: Long): String? {
        val usm = getSystemService(UsageStatsManager::class.java) ?: return null
        val start = (lastEventTimeMs - 1_000L).coerceAtLeast(nowWall - 10_000L)
        return runCatching {
            val events = usm.queryEvents(start, nowWall) ?: return null
            val event = UsageEvents.Event()
            var latestPkg: String? = null
            var latestTs = lastEventTimeMs
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val isForeground = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    event.eventType == UsageEvents.Event.ACTIVITY_RESUMED
                } else {
                    @Suppress("DEPRECATION")
                    event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
                }
                if (isForeground && event.timeStamp > latestTs) {
                    latestTs = event.timeStamp
                    latestPkg = event.packageName
                }
            }
            if (latestTs > lastEventTimeMs) {
                lastEventTimeMs = latestTs
            }
            latestPkg
        }.getOrNull()
    }

    private fun buildNotification(
        remainingSeconds: Int,
        blockedAppCount: Int,
        blockingActive: Boolean,
        callsOnlyActive: Boolean,
    ): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            4401,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getBroadcast(
            this,
            4402,
            Intent(this, DeepFocusAlarmReceiver::class.java).setAction(DeepFocusScheduler.ACTION_STOP_FROM_NOTIFICATION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val blockingLabel = when {
            blockedAppCount == 0 -> "Focus timer active"
            blockingActive -> "$blockedAppCount apps paused"
            else -> "Blocking paused — grant Usage Access"
        }
        val callsLabel = if (callsOnlyActive) " · Calls only" else ""
        return NotificationCompat.Builder(this, DeepFocusScheduler.CHANNEL_ACTIVE)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Deep Focus · ${DeepFocusTimeUtils.formatCountdown(remainingSeconds)}")
            .setContentText("$blockingLabel$callsLabel")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "End session", stopIntent)
            .build()
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private companion object {
        const val POLL_INTERVAL_MS = 1_000L
    }
}
