package com.example.focus

import android.app.NotificationManager
import android.content.Context
import com.example.data.model.CallerPolicy
import com.example.data.model.DndSnapshot

data class DndApplyResult(
    val applied: Boolean,
    val snapshot: DndSnapshot,
    val note: String? = null,
)

data class DndRestoreResult(
    val restored: Boolean,
    val skippedDueToManualOverride: Boolean = false,
    val note: String? = null,
)

/**
 * Manages Android Do Not Disturb (Calls-Only Mode) safely:
 * - Never modifies DND without Notification Policy Access.
 * - Snapshots exact previous interruption filter & policy before applying.
 * - Detects manual DND changes during the session and refuses to overwrite them on exit.
 * - Never interferes with emergency calling.
 */
class DeepFocusDndManager(
    context: Context,
) {
    private val notificationManager =
        context.applicationContext.getSystemService(NotificationManager::class.java)

    fun hasPolicyAccess(): Boolean = notificationManager?.isNotificationPolicyAccessGranted == true

    fun applyCallsOnly(
        callerPolicy: CallerPolicy,
        allowRepeatCallers: Boolean,
        allowAlarms: Boolean,
    ): DndApplyResult {
        val nm = notificationManager ?: return DndApplyResult(
            applied = false,
            snapshot = DndSnapshot(),
            note = "Notification Manager unavailable on this device.",
        )
        if (!nm.isNotificationPolicyAccessGranted) {
            return DndApplyResult(
                applied = false,
                snapshot = DndSnapshot(),
                note = "Calls-Only skipped: Do Not Disturb access not granted.",
            )
        }

        return runCatching {
            val prevFilter = nm.currentInterruptionFilter
            val prevPolicy = nm.notificationPolicy
            val snapshotBase = DndSnapshot(
                captured = true,
                previousFilter = prevFilter,
                previousPriorityCategories = prevPolicy?.priorityCategories ?: 0,
                previousPriorityCallSenders = prevPolicy?.priorityCallSenders
                    ?: NotificationManager.Policy.PRIORITY_SENDERS_CONTACTS,
                previousPriorityMessageSenders = prevPolicy?.priorityMessageSenders
                    ?: NotificationManager.Policy.PRIORITY_SENDERS_CONTACTS,
                previousSuppressedVisualEffects = prevPolicy?.suppressedVisualEffects ?: 0,
            )

            val newCategories = buildPriorityCategories(
                allowRepeatCallers = allowRepeatCallers,
                allowAlarms = allowAlarms,
            )
            val newCallSenders = mapCallerPolicyToSenders(callerPolicy)
            val newPolicy = NotificationManager.Policy(
                newCategories,
                newCallSenders,
                NotificationManager.Policy.PRIORITY_SENDERS_ANY,
            )
            val targetFilter = NotificationManager.INTERRUPTION_FILTER_PRIORITY

            nm.setNotificationPolicy(newPolicy)
            nm.setInterruptionFilter(targetFilter)

            DndApplyResult(
                applied = true,
                snapshot = snapshotBase.copy(
                    appliedFilter = targetFilter,
                    appliedPriorityCategories = newCategories,
                    appliedPriorityCallSenders = newCallSenders,
                ),
                note = "Calls-Only active (${callerPolicy.label}). Ordinary notifications silenced per Android DND policy.",
            )
        }.getOrElse { error ->
            DndApplyResult(
                applied = false,
                snapshot = DndSnapshot(),
                note = "Could not apply Calls-Only: ${error.localizedMessage ?: "Permission error"}",
            )
        }
    }

    fun restorePrevious(snapshot: DndSnapshot): DndRestoreResult {
        if (!snapshot.captured) return DndRestoreResult(restored = false)
        val nm = notificationManager ?: return DndRestoreResult(restored = false)
        if (!nm.isNotificationPolicyAccessGranted) {
            return DndRestoreResult(
                restored = false,
                note = "Do Not Disturb access was revoked, so your previous DND settings could not be restored automatically.",
            )
        }

        return runCatching {
            val currentFilter = nm.currentInterruptionFilter
            val currentPolicy = nm.notificationPolicy
            val manuallyChanged = snapshot.userOverrodeDuringSession ||
                currentFilter != snapshot.appliedFilter ||
                (currentPolicy != null &&
                    (currentPolicy.priorityCategories != snapshot.appliedPriorityCategories ||
                        currentPolicy.priorityCallSenders != snapshot.appliedPriorityCallSenders))

            if (manuallyChanged) {
                return DndRestoreResult(
                    restored = false,
                    skippedDueToManualOverride = true,
                    note = "Kept your manual Do Not Disturb change from during the session.",
                )
            }

            val restoredPolicy = NotificationManager.Policy(
                snapshot.previousPriorityCategories,
                snapshot.previousPriorityCallSenders,
                snapshot.previousPriorityMessageSenders,
                snapshot.previousSuppressedVisualEffects,
            )
            nm.setNotificationPolicy(restoredPolicy)
            nm.setInterruptionFilter(snapshot.previousFilter)
            DndRestoreResult(restored = true)
        }.getOrElse { error ->
            DndRestoreResult(
                restored = false,
                note = "Could not restore previous DND state: ${error.localizedMessage ?: "System error"}",
            )
        }
    }

    companion object {
        fun mapCallerPolicyToSenders(policy: CallerPolicy): Int = when (policy) {
            CallerPolicy.EVERYONE -> NotificationManager.Policy.PRIORITY_SENDERS_ANY
            CallerPolicy.CONTACTS -> NotificationManager.Policy.PRIORITY_SENDERS_CONTACTS
            CallerPolicy.FAVORITES -> NotificationManager.Policy.PRIORITY_SENDERS_STARRED
        }

        fun buildPriorityCategories(
            allowRepeatCallers: Boolean,
            allowAlarms: Boolean,
        ): Int {
            var categories = NotificationManager.Policy.PRIORITY_CATEGORY_CALLS
            if (allowRepeatCallers) {
                categories = categories or NotificationManager.Policy.PRIORITY_CATEGORY_REPEAT_CALLERS
            }
            if (allowAlarms) {
                categories = categories or NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS
            }
            return categories
        }
    }
}
