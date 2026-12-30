package com.example.data.model

import android.graphics.drawable.Drawable
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class DeepFocusStatus {
    IDLE,
    SCHEDULED,
    ACTIVE,
    PAUSED,
    COMPLETED,
    INTERRUPTED,
    CANCELLED,
    ;

    val isOngoing: Boolean
        get() = this == ACTIVE || this == PAUSED

    companion object {
        fun fromRaw(raw: String?): DeepFocusStatus =
            entries.firstOrNull { it.name == raw } ?: IDLE
    }
}

enum class CallerPolicy(val label: String, val description: String) {
    EVERYONE("Everyone", "Allow incoming calls from any number"),
    CONTACTS("Contacts only", "Allow calls from saved contacts"),
    FAVORITES("Favorites only", "Allow calls from starred contacts"),
    ;

    companion object {
        fun fromRaw(raw: String?): CallerPolicy =
            entries.firstOrNull { it.name == raw } ?: CONTACTS
    }
}

data class DeepFocusDurationPreset(
    val minutes: Int,
    val label: String,
)

val DEEP_FOCUS_DURATION_PRESETS = listOf(
    DeepFocusDurationPreset(15, "15m"),
    DeepFocusDurationPreset(25, "25m"),
    DeepFocusDurationPreset(30, "30m"),
    DeepFocusDurationPreset(45, "45m"),
    DeepFocusDurationPreset(60, "60m"),
    DeepFocusDurationPreset(90, "90m"),
    DeepFocusDurationPreset(120, "2h"),
)

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val icon: Drawable? = null,
)

/**
 * Snapshot of Android Do Not Disturb settings captured strictly before RESET modifies
 * interruption policy, so user preferences can be restored safely on exit.
 */
data class DndSnapshot(
    val captured: Boolean = false,
    val previousFilter: Int = 0,
    val previousPriorityCategories: Int = 0,
    val previousPriorityCallSenders: Int = 0,
    val previousPriorityMessageSenders: Int = 0,
    val previousSuppressedVisualEffects: Int = 0,
    val appliedFilter: Int = 0,
    val appliedPriorityCategories: Int = 0,
    val appliedPriorityCallSenders: Int = 0,
    val userOverrodeDuringSession: Boolean = false,
)

/**
 * Local device session state persisted in private SharedPreferences.
 * Android permission states and installed app lists remain strictly device-local.
 */
data class ActiveDeepFocusState(
    val sessionId: String = "",
    val status: DeepFocusStatus = DeepFocusStatus.IDLE,
    val targetDurationMinutes: Int = 25,
    val targetDurationMs: Long = 25L * 60_000L,
    val accumulatedMs: Long = 0L,
    val startWallMs: Long = 0L,
    val endWallMs: Long = 0L,
    val startElapsedRealtimeMs: Long = 0L,
    val scheduledStartWallMs: Long = 0L,
    val scheduledEndWallMs: Long = 0L,
    val remainingSeconds: Int = 25 * 60,
    val progressFraction: Float = 0f,
    val allowPause: Boolean = true,
    val callsOnlyEnabled: Boolean = false,
    val callsOnlyApplied: Boolean = false,
    val callsOnlyStatusNote: String? = null,
    val callerPolicy: CallerPolicy = CallerPolicy.CONTACTS,
    val allowRepeatCallers: Boolean = true,
    val allowAlarms: Boolean = true,
    val selectedPackages: Set<String> = emptySet(),
    val lastBlockedPackage: String? = null,
    val lastBlockedAtMs: Long = 0L,
    val dndSnapshot: DndSnapshot = DndSnapshot(),
)

/**
 * Local pending record queued until Firestore confirms upload (prevents lost or duplicate
 * history records across offline periods, restarts, or force stops).
 */
data class PendingDeepFocusSyncRecord(
    val sessionId: String,
    val userId: String,
    val dateKey: String,
    val startWallMs: Long,
    val endWallMs: Long,
    val durationMinutes: Int,
    val targetDurationMinutes: Int,
    val selectedPackages: List<String>,
    val status: String,
    val callsOnlyEnabled: Boolean,
)

/**
 * Cloud-synced Deep Focus session history stored at users/{uid}/deep_focus_sessions/{sessionId}.
 * Intentionally stores only package identifiers (never app labels, icons, or full device inventory).
 */
@Keep
@IgnoreExtraProperties
data class DeepFocusSessionRecord(
    @DocumentId val id: String = "",
    val sessionId: String = "",
    val userId: String = "",
    val dateKey: String = "",
    val startTimestamp: Timestamp? = null,
    val endTimestamp: Timestamp? = null,
    val durationMinutes: Long = 0L,
    val targetDurationMinutes: Long = 0L,
    val selectedAppCount: Long = 0L,
    val selectedPackages: List<String> = emptyList(),
    val status: String = DeepFocusStatus.COMPLETED.name,
    val callsOnlyEnabled: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

/**
 * Non-bypassable safety allowlist: essential system UI, Phone, Settings, Emergency services,
 * and RESET itself can NEVER be selected or blocked.
 */
object SafetyPackageFilter {
    private val PROTECTED_EXACT = setOf(
        "android",
        "com.android.systemui",
        "com.android.settings",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.samsung.android.dialer",
        "com.samsung.android.incallui",
        "com.android.incallui",
        "com.android.emergency",
        "com.google.android.apps.safetyhub",
        "com.android.contacts",
        "com.google.android.contacts",
        "com.android.cellbroadcastreceiver",
        "com.google.android.cellbroadcastreceiver",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
    )

    private val PROTECTED_PREFIXES = listOf(
        "com.android.systemui",
        "com.android.emergency",
        "com.google.android.gms",
        "com.android.providers.",
    )

    private val PROTECTED_SUBSTRINGS = listOf(
        "emergency",
        "safetyhub",
        "incallui",
        "telecom",
    )

    fun isProtected(
        packageName: String,
        selfPackageName: String,
        extraProtectedPackages: Set<String> = emptySet(),
    ): Boolean {
        val pkg = packageName.trim().lowercase()
        if (pkg.isEmpty()) return true
        if (pkg == selfPackageName.lowercase()) return true
        if (pkg in extraProtectedPackages) return true
        if (pkg in PROTECTED_EXACT) return true
        if (PROTECTED_PREFIXES.any { pkg.startsWith(it) }) return true
        if (PROTECTED_SUBSTRINGS.any { pkg.contains(it) }) return true
        return false
    }
}

object DeepFocusTimeUtils {
    const val MIN_DURATION_MINUTES = 1
    const val MAX_DURATION_MINUTES = 720
    const val MAX_SELECTED_APPS = 200

    fun computeActiveElapsedMs(
        state: ActiveDeepFocusState,
        nowElapsedMs: Long,
        nowWallMs: Long,
    ): Long {
        if (state.status != DeepFocusStatus.ACTIVE) {
            return state.accumulatedMs.coerceIn(0L, state.targetDurationMs.coerceAtLeast(1L))
        }
        val deltaMs = if (state.startElapsedRealtimeMs > 0L && nowElapsedMs >= state.startElapsedRealtimeMs) {
            nowElapsedMs - state.startElapsedRealtimeMs
        } else if (state.startWallMs > 0L) {
            // Reboot fallback if monotonic clock reset below start anchor
            (nowWallMs - state.startWallMs).coerceAtLeast(0L)
        } else {
            0L
        }
        val target = state.targetDurationMs.coerceAtLeast(1L)
        return (state.accumulatedMs + deltaMs).coerceIn(0L, target)
    }

    fun computeRemainingSeconds(
        state: ActiveDeepFocusState,
        nowElapsedMs: Long,
        nowWallMs: Long,
    ): Int {
        val target = state.targetDurationMs.coerceAtLeast(1L)
        val remainingMs = when (state.status) {
            DeepFocusStatus.ACTIVE -> (target - computeActiveElapsedMs(state, nowElapsedMs, nowWallMs)).coerceAtLeast(0L)
            DeepFocusStatus.PAUSED -> (target - state.accumulatedMs).coerceAtLeast(0L)
            DeepFocusStatus.SCHEDULED -> target
            else -> 0L
        }
        // Round up partial seconds so countdown displays 00:01 right before expiring to 00:00
        return if (remainingMs == 0L) 0 else ((remainingMs + 999L) / 1000L).toInt()
    }

    fun computeProgressFraction(
        state: ActiveDeepFocusState,
        nowElapsedMs: Long,
        nowWallMs: Long,
    ): Float {
        val target = state.targetDurationMs.coerceAtLeast(1L).toFloat()
        return when (state.status) {
            DeepFocusStatus.ACTIVE -> (computeActiveElapsedMs(state, nowElapsedMs, nowWallMs).toFloat() / target).coerceIn(0f, 1f)
            DeepFocusStatus.PAUSED -> (state.accumulatedMs.toFloat() / target).coerceIn(0f, 1f)
            DeepFocusStatus.COMPLETED -> 1f
            else -> 0f
        }
    }

    fun isExpired(
        state: ActiveDeepFocusState,
        nowElapsedMs: Long,
        nowWallMs: Long,
    ): Boolean {
        if (state.status != DeepFocusStatus.ACTIVE) return false
        return computeActiveElapsedMs(state, nowElapsedMs, nowWallMs) >= state.targetDurationMs.coerceAtLeast(1L)
    }

    fun formatCountdown(totalSeconds: Int): String = ResetDateUtils.formatTimer(totalSeconds.coerceAtLeast(0))
}
