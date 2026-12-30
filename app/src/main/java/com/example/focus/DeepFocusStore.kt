package com.example.focus

import android.content.Context
import android.os.SystemClock
import com.example.data.model.ActiveDeepFocusState
import com.example.data.model.CallerPolicy
import com.example.data.model.DeepFocusStatus
import com.example.data.model.DeepFocusTimeUtils
import com.example.data.model.DndSnapshot
import com.example.data.model.PendingDeepFocusSyncRecord
import org.json.JSONArray
import org.json.JSONObject

/**
 * Private SharedPreferences persistence for Deep Focus (allowBackup=false respected).
 * Stores monotonic and wall-clock anchors, selected distracting packages, Calls-Only
 * configuration, DND restore snapshot, explicit Accessibility consent, and offline pending
 * Firestore sync records.
 */
class DeepFocusStore(
    context: Context,
    private val elapsedRealtimeProvider: () -> Long = { SystemClock.elapsedRealtime() },
    private val wallClockProvider: () -> Long = { System.currentTimeMillis() },
) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    fun loadActiveState(): ActiveDeepFocusState {
        val raw = prefs.getString(KEY_SESSION_JSON, null) ?: return defaultConfiguredState()
        return runCatching {
            val obj = JSONObject(raw)
            val status = DeepFocusStatus.fromRaw(obj.optString("status"))
            val targetMinutes = obj.optInt("targetDurationMinutes", 25)
                .coerceIn(DeepFocusTimeUtils.MIN_DURATION_MINUTES, DeepFocusTimeUtils.MAX_DURATION_MINUTES)
            val targetMs = obj.optLong("targetDurationMs", targetMinutes * 60_000L).coerceAtLeast(60_000L)
            val dndObj = obj.optJSONObject("dndSnapshot")
            val dnd = if (dndObj != null) {
                DndSnapshot(
                    captured = dndObj.optBoolean("captured", false),
                    previousFilter = dndObj.optInt("previousFilter", 0),
                    previousPriorityCategories = dndObj.optInt("previousPriorityCategories", 0),
                    previousPriorityCallSenders = dndObj.optInt("previousPriorityCallSenders", 0),
                    previousPriorityMessageSenders = dndObj.optInt("previousPriorityMessageSenders", 0),
                    previousSuppressedVisualEffects = dndObj.optInt("previousSuppressedVisualEffects", 0),
                    appliedFilter = dndObj.optInt("appliedFilter", 0),
                    appliedPriorityCategories = dndObj.optInt("appliedPriorityCategories", 0),
                    appliedPriorityCallSenders = dndObj.optInt("appliedPriorityCallSenders", 0),
                    userOverrodeDuringSession = dndObj.optBoolean("userOverrodeDuringSession", false),
                )
            } else {
                DndSnapshot()
            }
            val base = ActiveDeepFocusState(
                sessionId = obj.optString("sessionId", ""),
                status = status,
                targetDurationMinutes = targetMinutes,
                targetDurationMs = targetMs,
                accumulatedMs = obj.optLong("accumulatedMs", 0L).coerceAtLeast(0L),
                startWallMs = obj.optLong("startWallMs", 0L),
                endWallMs = obj.optLong("endWallMs", 0L),
                startElapsedRealtimeMs = obj.optLong("startElapsedRealtimeMs", 0L),
                scheduledStartWallMs = obj.optLong("scheduledStartWallMs", 0L),
                scheduledEndWallMs = obj.optLong("scheduledEndWallMs", 0L),
                allowPause = obj.optBoolean("allowPause", true),
                callsOnlyEnabled = obj.optBoolean("callsOnlyEnabled", false),
                callsOnlyApplied = obj.optBoolean("callsOnlyApplied", false),
                callsOnlyStatusNote = obj.optString("callsOnlyStatusNote", "").takeIf { it.isNotBlank() },
                callerPolicy = CallerPolicy.fromRaw(obj.optString("callerPolicy")),
                allowRepeatCallers = obj.optBoolean("allowRepeatCallers", true),
                allowAlarms = obj.optBoolean("allowAlarms", true),
                selectedPackages = jsonArrayToSet(obj.optJSONArray("selectedPackages")),
                lastBlockedPackage = obj.optString("lastBlockedPackage", "").takeIf { it.isNotBlank() },
                lastBlockedAtMs = obj.optLong("lastBlockedAtMs", 0L),
                dndSnapshot = dnd,
            )
            hydrateDerivedClockFields(base)
        }.getOrElse { defaultConfiguredState() }
    }

    fun hydrateDerivedClockFields(state: ActiveDeepFocusState): ActiveDeepFocusState {
        val nowElapsed = elapsedRealtimeProvider()
        val nowWall = wallClockProvider()
        return state.copy(
            remainingSeconds = if (state.status == DeepFocusStatus.IDLE) {
                state.targetDurationMinutes * 60
            } else {
                DeepFocusTimeUtils.computeRemainingSeconds(state, nowElapsed, nowWall)
            },
            progressFraction = DeepFocusTimeUtils.computeProgressFraction(state, nowElapsed, nowWall),
        )
    }

    fun saveActiveState(state: ActiveDeepFocusState) {
        val dndObj = JSONObject().apply {
            put("captured", state.dndSnapshot.captured)
            put("previousFilter", state.dndSnapshot.previousFilter)
            put("previousPriorityCategories", state.dndSnapshot.previousPriorityCategories)
            put("previousPriorityCallSenders", state.dndSnapshot.previousPriorityCallSenders)
            put("previousPriorityMessageSenders", state.dndSnapshot.previousPriorityMessageSenders)
            put("previousSuppressedVisualEffects", state.dndSnapshot.previousSuppressedVisualEffects)
            put("appliedFilter", state.dndSnapshot.appliedFilter)
            put("appliedPriorityCategories", state.dndSnapshot.appliedPriorityCategories)
            put("appliedPriorityCallSenders", state.dndSnapshot.appliedPriorityCallSenders)
            put("userOverrodeDuringSession", state.dndSnapshot.userOverrodeDuringSession)
        }
        val obj = JSONObject().apply {
            put("sessionId", state.sessionId)
            put("status", state.status.name)
            put("targetDurationMinutes", state.targetDurationMinutes)
            put("targetDurationMs", state.targetDurationMs)
            put("accumulatedMs", state.accumulatedMs)
            put("startWallMs", state.startWallMs)
            put("endWallMs", state.endWallMs)
            put("startElapsedRealtimeMs", state.startElapsedRealtimeMs)
            put("scheduledStartWallMs", state.scheduledStartWallMs)
            put("scheduledEndWallMs", state.scheduledEndWallMs)
            put("allowPause", state.allowPause)
            put("callsOnlyEnabled", state.callsOnlyEnabled)
            put("callsOnlyApplied", state.callsOnlyApplied)
            put("callsOnlyStatusNote", state.callsOnlyStatusNote ?: "")
            put("callerPolicy", state.callerPolicy.name)
            put("allowRepeatCallers", state.allowRepeatCallers)
            put("allowAlarms", state.allowAlarms)
            put("selectedPackages", JSONArray(state.selectedPackages.toList()))
            put("lastBlockedPackage", state.lastBlockedPackage ?: "")
            put("lastBlockedAtMs", state.lastBlockedAtMs)
            put("dndSnapshot", dndObj)
        }
        prefs.edit().putString(KEY_SESSION_JSON, obj.toString()).commit()
    }

    fun getSelectedPackages(): Set<String> =
        prefs.getStringSet(KEY_SELECTED_PACKAGES, emptySet()).orEmpty().toSet()

    fun setSelectedPackages(packages: Set<String>) {
        prefs.edit()
            .putStringSet(
                KEY_SELECTED_PACKAGES,
                packages.take(DeepFocusTimeUtils.MAX_SELECTED_APPS).toSet(),
            )
            .commit()
    }

    fun getPreferredDurationMinutes(): Int =
        prefs.getInt(KEY_DURATION_MINUTES, 25)
            .coerceIn(DeepFocusTimeUtils.MIN_DURATION_MINUTES, DeepFocusTimeUtils.MAX_DURATION_MINUTES)

    fun setPreferredDurationMinutes(minutes: Int) {
        prefs.edit()
            .putInt(
                KEY_DURATION_MINUTES,
                minutes.coerceIn(DeepFocusTimeUtils.MIN_DURATION_MINUTES, DeepFocusTimeUtils.MAX_DURATION_MINUTES),
            )
            .apply()
    }

    fun getAllowPausePreference(): Boolean = prefs.getBoolean(KEY_ALLOW_PAUSE, true)
    fun setAllowPausePreference(allow: Boolean) {
        prefs.edit().putBoolean(KEY_ALLOW_PAUSE, allow).apply()
    }

    fun getCallsOnlyEnabled(): Boolean = prefs.getBoolean(KEY_CALLS_ONLY_ENABLED, false)
    fun setCallsOnlyEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CALLS_ONLY_ENABLED, enabled).apply()
    }

    fun getCallerPolicy(): CallerPolicy =
        CallerPolicy.fromRaw(prefs.getString(KEY_CALLER_POLICY, CallerPolicy.CONTACTS.name))

    fun setCallerPolicy(policy: CallerPolicy) {
        prefs.edit().putString(KEY_CALLER_POLICY, policy.name).apply()
    }

    fun getAllowRepeatCallers(): Boolean = prefs.getBoolean(KEY_ALLOW_REPEAT_CALLERS, true)
    fun setAllowRepeatCallers(allow: Boolean) {
        prefs.edit().putBoolean(KEY_ALLOW_REPEAT_CALLERS, allow).apply()
    }

    fun getAllowAlarms(): Boolean = prefs.getBoolean(KEY_ALLOW_ALARMS, true)
    fun setAllowAlarms(allow: Boolean) {
        prefs.edit().putBoolean(KEY_ALLOW_ALARMS, allow).apply()
    }

    fun hasAcceptedAccessibilityDisclosure(): Boolean =
        prefs.getBoolean(KEY_ACCESSIBILITY_DISCLOSURE_ACCEPTED, false)

    fun setAcceptedAccessibilityDisclosure(accepted: Boolean) {
        prefs.edit().putBoolean(KEY_ACCESSIBILITY_DISCLOSURE_ACCEPTED, accepted).commit()
    }

    fun setActiveUserId(uid: String?) {
        prefs.edit().putString(KEY_ACTIVE_UID, uid ?: "").commit()
    }

    fun getActiveUserId(): String? = prefs.getString(KEY_ACTIVE_UID, null)?.takeIf { it.isNotBlank() }

    fun getEmergencyContactNumber(): String =
        prefs.getString(KEY_EMERGENCY_CONTACT, "").orEmpty()

    fun setEmergencyContactNumber(number: String) {
        val cleaned = number.filter { it.isDigit() || it in "+- ()" }.trim().take(24)
        prefs.edit().putString(KEY_EMERGENCY_CONTACT, cleaned).apply()
    }

    fun enqueuePendingSync(record: PendingDeepFocusSyncRecord) {
        val current = loadPendingSyncRecords().filterNot { it.sessionId == record.sessionId }
        savePendingSyncRecords(current + record)
    }

    fun removePendingSync(sessionId: String) {
        savePendingSyncRecords(loadPendingSyncRecords().filterNot { it.sessionId == sessionId })
    }

    fun loadPendingSyncRecords(): List<PendingDeepFocusSyncRecord> {
        val raw = prefs.getString(KEY_PENDING_SYNC_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val sid = obj.optString("sessionId")
                val uid = obj.optString("userId")
                if (sid.isBlank() || uid.isBlank()) return@mapNotNull null
                PendingDeepFocusSyncRecord(
                    sessionId = sid,
                    userId = uid,
                    dateKey = obj.optString("dateKey"),
                    startWallMs = obj.optLong("startWallMs", 0L),
                    endWallMs = obj.optLong("endWallMs", 0L),
                    durationMinutes = obj.optInt("durationMinutes", 1),
                    targetDurationMinutes = obj.optInt("targetDurationMinutes", 25),
                    selectedPackages = jsonArrayToSet(obj.optJSONArray("selectedPackages")).toList(),
                    status = obj.optString("status", DeepFocusStatus.COMPLETED.name),
                    callsOnlyEnabled = obj.optBoolean("callsOnlyEnabled", false),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun savePendingSyncRecords(records: List<PendingDeepFocusSyncRecord>) {
        val arr = JSONArray()
        records.takeLast(50).forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("sessionId", r.sessionId)
                    put("userId", r.userId)
                    put("dateKey", r.dateKey)
                    put("startWallMs", r.startWallMs)
                    put("endWallMs", r.endWallMs)
                    put("durationMinutes", r.durationMinutes)
                    put("targetDurationMinutes", r.targetDurationMinutes)
                    put("selectedPackages", JSONArray(r.selectedPackages))
                    put("status", r.status)
                    put("callsOnlyEnabled", r.callsOnlyEnabled)
                }
            )
        }
        prefs.edit().putString(KEY_PENDING_SYNC_JSON, arr.toString()).commit()
    }

    fun clearSessionKeepingPreferences() {
        saveActiveState(defaultConfiguredState())
    }

    fun clearPendingSyncForUser(uid: String) {
        savePendingSyncRecords(loadPendingSyncRecords().filterNot { it.userId == uid })
    }

    private fun defaultConfiguredState(): ActiveDeepFocusState {
        val minutes = getPreferredDurationMinutes()
        return ActiveDeepFocusState(
            status = DeepFocusStatus.IDLE,
            targetDurationMinutes = minutes,
            targetDurationMs = minutes * 60_000L,
            remainingSeconds = minutes * 60,
            allowPause = getAllowPausePreference(),
            callsOnlyEnabled = getCallsOnlyEnabled(),
            callerPolicy = getCallerPolicy(),
            allowRepeatCallers = getAllowRepeatCallers(),
            allowAlarms = getAllowAlarms(),
            selectedPackages = getSelectedPackages(),
        )
    }

    private fun jsonArrayToSet(arr: JSONArray?): Set<String> {
        if (arr == null) return emptySet()
        return buildSet {
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotEmpty()) add(item)
            }
        }
    }

    companion object {
        const val PREFS_NAME = "reset_deep_focus_store"
        private const val KEY_SESSION_JSON = "session_json"
        private const val KEY_SELECTED_PACKAGES = "selected_packages"
        private const val KEY_DURATION_MINUTES = "duration_minutes"
        private const val KEY_ALLOW_PAUSE = "allow_pause"
        private const val KEY_CALLS_ONLY_ENABLED = "calls_only_enabled"
        private const val KEY_CALLER_POLICY = "caller_policy"
        private const val KEY_ALLOW_REPEAT_CALLERS = "allow_repeat_callers"
        private const val KEY_ALLOW_ALARMS = "allow_alarms"
        private const val KEY_ACCESSIBILITY_DISCLOSURE_ACCEPTED = "accessibility_disclosure_accepted"
        private const val KEY_ACTIVE_UID = "active_uid"
        private const val KEY_EMERGENCY_CONTACT = "emergency_contact"
        private const val KEY_PENDING_SYNC_JSON = "pending_sync_json"
    }
}
