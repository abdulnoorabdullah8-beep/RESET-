package com.example.data.timer

import android.content.Context
import android.os.SystemClock

data class PersistedTimerSnapshot(
    val running: Boolean = false,
    val accumulatedMs: Long = 0L,
    val startElapsedRealtimeMs: Long = 0L,
    val startWallClockMs: Long = 0L,
)

/**
 * Persists focus timer anchors in private SharedPreferences (respecting allowBackup=false).
 * Uses SystemClock.elapsedRealtime() for monotonic drift-free elapsed calculation while
 * keeping a wall-clock anchor as a fallback if the device rebooted mid-session.
 */
class FocusTimerStore(
    context: Context,
    private val scopeKey: String,
    private val elapsedRealtimeProvider: () -> Long = { SystemClock.elapsedRealtime() },
    private val wallClockProvider: () -> Long = { System.currentTimeMillis() },
) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    private fun k(suffix: String): String = "${scopeKey}_$suffix"

    fun load(): PersistedTimerSnapshot {
        val running = prefs.getBoolean(k(KEY_RUNNING), false)
        val accumulatedMs = prefs.getLong(k(KEY_ACCUMULATED_MS), 0L).coerceAtLeast(0L)
        val startElapsed = prefs.getLong(k(KEY_START_ELAPSED_MS), 0L).coerceAtLeast(0L)
        val startWall = prefs.getLong(k(KEY_START_WALL_MS), 0L).coerceAtLeast(0L)
        return PersistedTimerSnapshot(
            running = running,
            accumulatedMs = accumulatedMs,
            startElapsedRealtimeMs = startElapsed,
            startWallClockMs = startWall,
        )
    }

    fun start(): PersistedTimerSnapshot {
        val current = load()
        if (current.running) return current
        val next = PersistedTimerSnapshot(
            running = true,
            accumulatedMs = current.accumulatedMs,
            startElapsedRealtimeMs = elapsedRealtimeProvider(),
            startWallClockMs = wallClockProvider(),
        )
        save(next)
        return next
    }

    fun pause(): PersistedTimerSnapshot {
        val current = load()
        if (!current.running) return current
        val next = PersistedTimerSnapshot(
            running = false,
            accumulatedMs = computeElapsedMs(current),
            startElapsedRealtimeMs = 0L,
            startWallClockMs = 0L,
        )
        save(next)
        return next
    }

    fun reset(): PersistedTimerSnapshot {
        val next = PersistedTimerSnapshot()
        prefs.edit()
            .remove(k(KEY_RUNNING))
            .remove(k(KEY_ACCUMULATED_MS))
            .remove(k(KEY_START_ELAPSED_MS))
            .remove(k(KEY_START_WALL_MS))
            .apply()
        return next
    }

    fun computeElapsedMs(snapshot: PersistedTimerSnapshot = load()): Long {
        if (!snapshot.running) return snapshot.accumulatedMs.coerceAtLeast(0L)
        val nowElapsed = elapsedRealtimeProvider()
        val deltaMs = if (snapshot.startElapsedRealtimeMs > 0L && nowElapsed >= snapshot.startElapsedRealtimeMs) {
            nowElapsed - snapshot.startElapsedRealtimeMs
        } else if (snapshot.startWallClockMs > 0L) {
            // Fallback only if device rebooted (elapsedRealtime reset below start anchor)
            (wallClockProvider() - snapshot.startWallClockMs).coerceAtLeast(0L)
        } else {
            0L
        }
        return (snapshot.accumulatedMs + deltaMs).coerceIn(0L, MAX_TIMER_MS)
    }

    fun computeElapsedSeconds(snapshot: PersistedTimerSnapshot = load()): Int =
        (computeElapsedMs(snapshot) / 1000L).toInt()

    private fun save(snapshot: PersistedTimerSnapshot) {
        prefs.edit()
            .putBoolean(k(KEY_RUNNING), snapshot.running)
            .putLong(k(KEY_ACCUMULATED_MS), snapshot.accumulatedMs)
            .putLong(k(KEY_START_ELAPSED_MS), snapshot.startElapsedRealtimeMs)
            .putLong(k(KEY_START_WALL_MS), snapshot.startWallClockMs)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "reset_focus_timer"
        private const val KEY_RUNNING = "running"
        private const val KEY_ACCUMULATED_MS = "accumulated_ms"
        private const val KEY_START_ELAPSED_MS = "start_elapsed_ms"
        private const val KEY_START_WALL_MS = "start_wall_ms"
        // Cap single timer recovery at 12 hours (720 min matches Firestore validation max)
        const val MAX_TIMER_MS = 12L * 60L * 60L * 1000L
    }
}
