package com.example.focus

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.ActiveDeepFocusState
import com.example.data.model.CallerPolicy
import com.example.data.model.DeepFocusStatus
import com.example.data.model.DeepFocusTimeUtils
import com.example.data.model.PendingDeepFocusSyncRecord
import com.example.data.model.ResetDateUtils
import com.example.data.model.SafetyPackageFilter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * Single coordinator for Deep Focus sessions across UI, Foreground Service,
 * opt-in AccessibilityService, AlarmReceiver, BootReceiver, and FocusBlockActivity.
 */
object DeepFocusController {

    private val _stateFlow = MutableStateFlow(ActiveDeepFocusState())
    val stateFlow: StateFlow<ActiveDeepFocusState> = _stateFlow.asStateFlow()

    @Volatile
    private var lastTriggerPackage: String? = null

    @Volatile
    private var lastTriggerElapsedMs: Long = 0L

    private const val BLOCK_THROTTLE_MS = 1_500L

    @Synchronized
    fun refresh(context: Context): ActiveDeepFocusState {
        val app = context.applicationContext
        val store = DeepFocusStore(app)
        var current = store.loadActiveState()
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()

        // Recover scheduled session whose start time passed while app was closed/device off
        if (current.status == DeepFocusStatus.SCHEDULED &&
            current.scheduledStartWallMs > 0L &&
            nowWall >= current.scheduledStartWallMs
        ) {
            current = if (current.scheduledEndWallMs > 0L && nowWall >= current.scheduledEndWallMs) {
                store.clearSessionKeepingPreferences()
                store.loadActiveState()
            } else {
                val remainingMinutes = ((current.scheduledEndWallMs - nowWall + 59_999L) / 60_000L)
                    .toInt()
                    .coerceIn(DeepFocusTimeUtils.MIN_DURATION_MINUTES, DeepFocusTimeUtils.MAX_DURATION_MINUTES)
                activateInternal(
                    context = app,
                    store = store,
                    durationMinutes = remainingMinutes,
                    selectedPackages = current.selectedPackages,
                    allowPause = current.allowPause,
                    callsOnlyEnabled = current.callsOnlyEnabled,
                    callerPolicy = current.callerPolicy,
                    allowRepeatCallers = current.allowRepeatCallers,
                    allowAlarms = current.allowAlarms,
                    userId = store.getActiveUserId(),
                    existingSessionId = current.sessionId.ifBlank { null },
                )
            }
        } else if (current.status == DeepFocusStatus.ACTIVE &&
            DeepFocusTimeUtils.isExpired(current, nowElapsed, nowWall)
        ) {
            current = finalizeInternal(
                context = app,
                store = store,
                current = current,
                finalStatus = DeepFocusStatus.COMPLETED,
                postCompleteNotification = true,
            )
        } else {
            current = store.hydrateDerivedClockFields(current)
        }

        _stateFlow.value = current
        return current
    }

    @Synchronized
    fun startNow(
        context: Context,
        durationMinutes: Int,
        selectedPackages: Set<String>,
        allowPause: Boolean,
        callsOnlyEnabled: Boolean,
        callerPolicy: CallerPolicy,
        allowRepeatCallers: Boolean,
        allowAlarms: Boolean,
        userId: String?,
    ): ActiveDeepFocusState {
        val app = context.applicationContext
        val store = DeepFocusStore(app)
        val existing = store.loadActiveState()
        // Prevent duplicate simultaneous sessions
        if (existing.status.isOngoing && !DeepFocusTimeUtils.isExpired(existing, SystemClock.elapsedRealtime(), System.currentTimeMillis())) {
            val hydrated = store.hydrateDerivedClockFields(existing)
            _stateFlow.value = hydrated
            return hydrated
        }
        return activateInternal(
            context = app,
            store = store,
            durationMinutes = durationMinutes,
            selectedPackages = selectedPackages,
            allowPause = allowPause,
            callsOnlyEnabled = callsOnlyEnabled,
            callerPolicy = callerPolicy,
            allowRepeatCallers = allowRepeatCallers,
            allowAlarms = allowAlarms,
            userId = userId,
        )
    }

    private fun activateInternal(
        context: Context,
        store: DeepFocusStore,
        durationMinutes: Int,
        selectedPackages: Set<String>,
        allowPause: Boolean,
        callsOnlyEnabled: Boolean,
        callerPolicy: CallerPolicy,
        allowRepeatCallers: Boolean,
        allowAlarms: Boolean,
        userId: String?,
        existingSessionId: String? = null,
    ): ActiveDeepFocusState {
        val safeMinutes = durationMinutes.coerceIn(
            DeepFocusTimeUtils.MIN_DURATION_MINUTES,
            DeepFocusTimeUtils.MAX_DURATION_MINUTES,
        )
        val extraProtected = DeepFocusAppCatalog.getDynamicProtectedPackages(context)
        val safePackages = selectedPackages
            .filterNot { SafetyPackageFilter.isProtected(it, context.packageName, extraProtected) }
            .take(DeepFocusTimeUtils.MAX_SELECTED_APPS)
            .toSet()

        store.setSelectedPackages(safePackages)
        store.setPreferredDurationMinutes(safeMinutes)
        store.setAllowPausePreference(allowPause)
        store.setCallsOnlyEnabled(callsOnlyEnabled)
        store.setCallerPolicy(callerPolicy)
        store.setAllowRepeatCallers(allowRepeatCallers)
        store.setAllowAlarms(allowAlarms)
        if (!userId.isNullOrBlank()) store.setActiveUserId(userId)

        val dndManager = DeepFocusDndManager(context)
        val dndResult = if (callsOnlyEnabled) {
            dndManager.applyCallsOnly(
                callerPolicy = callerPolicy,
                allowRepeatCallers = allowRepeatCallers,
                allowAlarms = allowAlarms,
            )
        } else {
            DndApplyResult(applied = false, snapshot = com.example.data.model.DndSnapshot())
        }

        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val targetMs = safeMinutes * 60_000L
        val sessionId = existingSessionId ?: UUID.randomUUID().toString()

        val next = store.hydrateDerivedClockFields(
            ActiveDeepFocusState(
                sessionId = sessionId,
                status = DeepFocusStatus.ACTIVE,
                targetDurationMinutes = safeMinutes,
                targetDurationMs = targetMs,
                accumulatedMs = 0L,
                startWallMs = nowWall,
                endWallMs = nowWall + targetMs,
                startElapsedRealtimeMs = nowElapsed,
                allowPause = allowPause,
                callsOnlyEnabled = callsOnlyEnabled,
                callsOnlyApplied = dndResult.applied,
                callsOnlyStatusNote = dndResult.note,
                callerPolicy = callerPolicy,
                allowRepeatCallers = allowRepeatCallers,
                allowAlarms = allowAlarms,
                selectedPackages = safePackages,
                dndSnapshot = dndResult.snapshot,
            )
        )

        store.saveActiveState(next)
        _stateFlow.value = next

        DeepFocusScheduler.ensureChannels(context)
        DeepFocusScheduler.cancelStart(context)
        DeepFocusScheduler.scheduleExpiry(context, next.endWallMs)
        startMonitorService(context)
        return next
    }

    @Synchronized
    fun scheduleSession(
        context: Context,
        startWallMs: Long,
        endWallMs: Long,
        selectedPackages: Set<String>,
        allowPause: Boolean,
        callsOnlyEnabled: Boolean,
        callerPolicy: CallerPolicy,
        allowRepeatCallers: Boolean,
        allowAlarms: Boolean,
        userId: String?,
    ): Result<ActiveDeepFocusState> {
        val app = context.applicationContext
        val store = DeepFocusStore(app)
        val existing = store.loadActiveState()
        if (existing.status.isOngoing) {
            return Result.failure(IllegalStateException("End the active Deep Focus session before scheduling another."))
        }
        val now = System.currentTimeMillis()
        if (startWallMs <= now + 10_000L) {
            return Result.failure(IllegalArgumentException("Scheduled start time must be in the future."))
        }
        val durationMin = ((endWallMs - startWallMs) / 60_000L).toInt()
        if (durationMin !in DeepFocusTimeUtils.MIN_DURATION_MINUTES..DeepFocusTimeUtils.MAX_DURATION_MINUTES) {
            return Result.failure(IllegalArgumentException("Scheduled duration must be between 1 minute and 12 hours."))
        }

        val extraProtected = DeepFocusAppCatalog.getDynamicProtectedPackages(app)
        val safePackages = selectedPackages
            .filterNot { SafetyPackageFilter.isProtected(it, app.packageName, extraProtected) }
            .take(DeepFocusTimeUtils.MAX_SELECTED_APPS)
            .toSet()

        store.setSelectedPackages(safePackages)
        store.setPreferredDurationMinutes(durationMin)
        store.setAllowPausePreference(allowPause)
        store.setCallsOnlyEnabled(callsOnlyEnabled)
        store.setCallerPolicy(callerPolicy)
        store.setAllowRepeatCallers(allowRepeatCallers)
        store.setAllowAlarms(allowAlarms)
        if (!userId.isNullOrBlank()) store.setActiveUserId(userId)

        val scheduled = store.hydrateDerivedClockFields(
            ActiveDeepFocusState(
                sessionId = UUID.randomUUID().toString(),
                status = DeepFocusStatus.SCHEDULED,
                targetDurationMinutes = durationMin,
                targetDurationMs = durationMin * 60_000L,
                scheduledStartWallMs = startWallMs,
                scheduledEndWallMs = endWallMs,
                allowPause = allowPause,
                callsOnlyEnabled = callsOnlyEnabled,
                callerPolicy = callerPolicy,
                allowRepeatCallers = allowRepeatCallers,
                allowAlarms = allowAlarms,
                selectedPackages = safePackages,
            )
        )
        store.saveActiveState(scheduled)
        _stateFlow.value = scheduled
        DeepFocusScheduler.ensureChannels(app)
        DeepFocusScheduler.scheduleStart(app, startWallMs)
        return Result.success(scheduled)
    }

    @Synchronized
    fun cancelScheduled(context: Context): ActiveDeepFocusState {
        val app = context.applicationContext
        val store = DeepFocusStore(app)
        DeepFocusScheduler.cancelAll(app)
        store.clearSessionKeepingPreferences()
        val cleared = store.loadActiveState()
        _stateFlow.value = cleared
        return cleared
    }

    @Synchronized
    fun pauseSession(context: Context): ActiveDeepFocusState {
        val app = context.applicationContext
        val store = DeepFocusStore(app)
        val current = store.loadActiveState()
        if (current.status != DeepFocusStatus.ACTIVE || !current.allowPause) {
            return store.hydrateDerivedClockFields(current)
        }
        val elapsedMs = DeepFocusTimeUtils.computeActiveElapsedMs(
            current,
            SystemClock.elapsedRealtime(),
            System.currentTimeMillis(),
        )
        val paused = store.hydrateDerivedClockFields(
            current.copy(
                status = DeepFocusStatus.PAUSED,
                accumulatedMs = elapsedMs,
                startElapsedRealtimeMs = 0L,
                endWallMs = 0L,
            )
        )
        store.saveActiveState(paused)
        _stateFlow.value = paused
        DeepFocusScheduler.cancelExpiry(app)
        stopMonitorService(app)
        return paused
    }

    @Synchronized
    fun resumeSession(context: Context): ActiveDeepFocusState {
        val app = context.applicationContext
        val store = DeepFocusStore(app)
        val current = store.loadActiveState()
        if (current.status != DeepFocusStatus.PAUSED) {
            return store.hydrateDerivedClockFields(current)
        }
        val remainingMs = (current.targetDurationMs - current.accumulatedMs).coerceAtLeast(1_000L)
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val resumed = store.hydrateDerivedClockFields(
            current.copy(
                status = DeepFocusStatus.ACTIVE,
                startElapsedRealtimeMs = nowElapsed,
                endWallMs = nowWall + remainingMs,
            )
        )
        store.saveActiveState(resumed)
        _stateFlow.value = resumed
        DeepFocusScheduler.scheduleExpiry(app, resumed.endWallMs)
        startMonitorService(app)
        return resumed
    }

    @Synchronized
    fun endSession(
        context: Context,
        expiredNaturally: Boolean,
    ): ActiveDeepFocusState {
        val app = context.applicationContext
        val store = DeepFocusStore(app)
        val current = store.loadActiveState()
        if (current.status == DeepFocusStatus.SCHEDULED) {
            return cancelScheduled(app)
        }
        if (!current.status.isOngoing) {
            store.clearSessionKeepingPreferences()
            val idle = store.loadActiveState()
            _stateFlow.value = idle
            return idle
        }
        val status = if (expiredNaturally) DeepFocusStatus.COMPLETED else DeepFocusStatus.INTERRUPTED
        return finalizeInternal(
            context = app,
            store = store,
            current = current,
            finalStatus = status,
            postCompleteNotification = expiredNaturally,
        )
    }

    private fun finalizeInternal(
        context: Context,
        store: DeepFocusStore,
        current: ActiveDeepFocusState,
        finalStatus: DeepFocusStatus,
        postCompleteNotification: Boolean,
    ): ActiveDeepFocusState {
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        val elapsedMs = DeepFocusTimeUtils.computeActiveElapsedMs(current, nowElapsed, nowWall)
        val durationMin = if (finalStatus == DeepFocusStatus.COMPLETED) {
            current.targetDurationMinutes
        } else {
            (elapsedMs / 60_000L).toInt().coerceAtLeast(0)
        }

        // Safely restore previous DND configuration (never overwrites manual changes)
        if (current.dndSnapshot.captured) {
            DeepFocusDndManager(context).restorePrevious(current.dndSnapshot)
        }

        // Queue session history deterministically for Firestore sync when >= 1 minute focused
        val uid = store.getActiveUserId()
        if (!uid.isNullOrBlank() && durationMin >= 1 && current.sessionId.isNotBlank()) {
            store.enqueuePendingSync(
                PendingDeepFocusSyncRecord(
                    sessionId = current.sessionId,
                    userId = uid,
                    dateKey = ResetDateUtils.todayDateKey(nowMillis = nowWall),
                    startWallMs = if (current.startWallMs > 0L) current.startWallMs else nowWall - elapsedMs,
                    endWallMs = nowWall,
                    durationMinutes = durationMin.coerceIn(1, DeepFocusTimeUtils.MAX_DURATION_MINUTES),
                    targetDurationMinutes = current.targetDurationMinutes,
                    selectedPackages = current.selectedPackages.toList(),
                    status = finalStatus.name,
                    callsOnlyEnabled = current.callsOnlyEnabled,
                )
            )
        }

        DeepFocusScheduler.cancelAll(context)
        stopMonitorService(context)
        context.getSystemService(NotificationManager::class.java)
            ?.cancel(DeepFocusScheduler.NOTIFICATION_ID_BLOCKED)

        if (postCompleteNotification) {
            postCompletionNotification(context, durationMin)
        }

        store.clearSessionKeepingPreferences()
        val idle = store.loadActiveState()
        _stateFlow.value = idle
        return idle
    }

    fun shouldBlockPackage(context: Context, packageName: String?): Boolean {
        val pkg = packageName?.trim().orEmpty()
        if (pkg.isEmpty()) return false
        val app = context.applicationContext
        val store = DeepFocusStore(app)
        val current = store.loadActiveState()
        if (current.status != DeepFocusStatus.ACTIVE) return false
        if (DeepFocusTimeUtils.isExpired(current, SystemClock.elapsedRealtime(), System.currentTimeMillis())) {
            endSession(app, expiredNaturally = true)
            return false
        }
        if (SafetyPackageFilter.isProtected(pkg, app.packageName, DeepFocusAppCatalog.getDynamicProtectedPackages(app))) {
            return false
        }
        return current.selectedPackages.contains(pkg)
    }

    @Synchronized
    fun onBlockedAppDetected(context: Context, packageName: String) {
        val nowElapsed = SystemClock.elapsedRealtime()
        if (packageName == lastTriggerPackage && nowElapsed - lastTriggerElapsedMs < BLOCK_THROTTLE_MS) {
            return
        }
        lastTriggerPackage = packageName
        lastTriggerElapsedMs = nowElapsed

        val app = context.applicationContext
        val store = DeepFocusStore(app)
        val current = store.loadActiveState()
        if (current.status != DeepFocusStatus.ACTIVE) return

        val remainingSec = DeepFocusTimeUtils.computeRemainingSeconds(
            current,
            nowElapsed,
            System.currentTimeMillis(),
        )
        val appLabel = DeepFocusAppCatalog.resolveAppLabel(app, packageName)

        val blockIntent = Intent(app, FocusBlockActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(FocusBlockActivity.EXTRA_BLOCKED_PACKAGE, packageName)
            putExtra(FocusBlockActivity.EXTRA_BLOCKED_LABEL, appLabel)
        }
        val launched = runCatching {
            app.startActivity(blockIntent)
            true
        }.getOrDefault(false)

        // Update persisted last-blocked marker
        store.saveActiveState(
            current.copy(
                lastBlockedPackage = packageName,
                lastBlockedAtMs = System.currentTimeMillis(),
            )
        )

        // Always post a high-priority return notification fallback when background activity launch is blocked by OS
        if (!launched) {
            postBlockedFallbackNotification(app, appLabel, remainingSec, blockIntent)
        }
    }

    @Synchronized
    fun handleBootOrPackageReplaced(context: Context) {
        val app = context.applicationContext
        val store = DeepFocusStore(app)
        val current = store.loadActiveState()
        val nowWall = System.currentTimeMillis()
        when (current.status) {
            DeepFocusStatus.ACTIVE -> {
                if (current.endWallMs > 0L && nowWall >= current.endWallMs) {
                    finalizeInternal(
                        context = app,
                        store = store,
                        current = current,
                        finalStatus = DeepFocusStatus.COMPLETED,
                        postCompleteNotification = true,
                    )
                } else {
                    // Re-anchor monotonic clock cleanly after reboot using remaining wall duration
                    val remainingMs = (current.endWallMs - nowWall).coerceAtLeast(1_000L)
                    val reanchored = store.hydrateDerivedClockFields(
                        current.copy(
                            accumulatedMs = (current.targetDurationMs - remainingMs).coerceAtLeast(0L),
                            startElapsedRealtimeMs = SystemClock.elapsedRealtime(),
                            startWallMs = nowWall,
                        )
                    )
                    store.saveActiveState(reanchored)
                    _stateFlow.value = reanchored
                    DeepFocusScheduler.ensureChannels(app)
                    DeepFocusScheduler.scheduleExpiry(app, reanchored.endWallMs)
                    startMonitorService(app)
                }
            }
            DeepFocusStatus.SCHEDULED -> {
                if (current.scheduledStartWallMs > 0L) {
                    if (nowWall >= current.scheduledStartWallMs) {
                        refresh(app)
                    } else {
                        DeepFocusScheduler.ensureChannels(app)
                        DeepFocusScheduler.scheduleStart(app, current.scheduledStartWallMs)
                    }
                }
            }
            else -> Unit
        }
    }

    private fun startMonitorService(context: Context) {
        val intent = Intent(context, DeepFocusService::class.java)
        runCatching {
            ContextCompat.startForegroundService(context, intent)
        }
    }

    private fun stopMonitorService(context: Context) {
        runCatching {
            context.stopService(Intent(context, DeepFocusService::class.java))
        }
    }

    private fun postBlockedFallbackNotification(
        context: Context,
        appLabel: String,
        remainingSec: Int,
        blockIntent: Intent,
    ) {
        DeepFocusScheduler.ensureChannels(context)
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val pi = PendingIntent.getActivity(
            context,
            4301,
            blockIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(context, DeepFocusScheduler.CHANNEL_ALERTS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("You're in Deep Focus")
            .setContentText("$appLabel is paused · ${DeepFocusTimeUtils.formatCountdown(remainingSec)} remaining.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        runCatching { nm.notify(DeepFocusScheduler.NOTIFICATION_ID_BLOCKED, notif) }
    }

    private fun postCompletionNotification(context: Context, durationMinutes: Int) {
        DeepFocusScheduler.ensureChannels(context)
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val openIntent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val pi = PendingIntent.getActivity(
            context,
            4302,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(context, DeepFocusScheduler.CHANNEL_ALERTS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Deep Focus completed")
            .setContentText("Nice work — ${ResetDateUtils.formatMinutes(durationMinutes)} focused. Apps unlocked.")
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        runCatching { nm.notify(DeepFocusScheduler.NOTIFICATION_ID_COMPLETE, notif) }
    }
}
