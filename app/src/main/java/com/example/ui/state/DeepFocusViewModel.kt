package com.example.ui.state

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ActiveDeepFocusState
import com.example.data.model.CallerPolicy
import com.example.data.model.DeepFocusSessionRecord
import com.example.data.model.DeepFocusStatus
import com.example.data.model.DeepFocusTimeUtils
import com.example.data.model.InstalledAppInfo
import com.example.data.repository.ResetDataRepository
import com.example.focus.DeepFocusAppCatalog
import com.example.focus.DeepFocusController
import com.example.focus.DeepFocusPermissionStatus
import com.example.focus.DeepFocusPermissions
import com.example.focus.DeepFocusStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DeepFocusUiState(
    val session: ActiveDeepFocusState = ActiveDeepFocusState(),
    val permissions: DeepFocusPermissionStatus = DeepFocusPermissionStatus(),
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val isLoadingApps: Boolean = false,
    val selectedPackages: Set<String> = emptySet(),
    val durationMinutes: Int = 25,
    val allowPause: Boolean = true,
    val callsOnlyEnabled: Boolean = false,
    val callerPolicy: CallerPolicy = CallerPolicy.CONTACTS,
    val allowRepeatCallers: Boolean = true,
    val allowAlarms: Boolean = true,
    val emergencyContact: String = "",
    val history: List<DeepFocusSessionRecord> = emptyList(),
    val historyError: String? = null,
    val feedback: String? = null,
    val error: String? = null,
)

class DeepFocusViewModel(
    application: Application,
    private val repository: ResetDataRepository?,
    private val currentUserId: String?,
) : AndroidViewModel(application) {

    private val store = DeepFocusStore(application)
    private val _uiState = MutableStateFlow(DeepFocusUiState())
    val uiState: StateFlow<DeepFocusUiState> = _uiState.asStateFlow()

    private var tickerJob: Job? = null
    private var historyJob: Job? = null

    init {
        if (!currentUserId.isNullOrBlank()) {
            store.setActiveUserId(currentUserId)
        }
        val initialSession = DeepFocusController.refresh(application)
        val permissions = DeepFocusPermissions.check(application, store)
        _uiState.value = DeepFocusUiState(
            session = initialSession,
            permissions = permissions,
            selectedPackages = store.getSelectedPackages(),
            durationMinutes = store.getPreferredDurationMinutes(),
            allowPause = store.getAllowPausePreference(),
            callsOnlyEnabled = store.getCallsOnlyEnabled(),
            callerPolicy = store.getCallerPolicy(),
            allowRepeatCallers = store.getAllowRepeatCallers(),
            allowAlarms = store.getAllowAlarms(),
            emergencyContact = store.getEmergencyContactNumber(),
        )
        loadInstalledApps()
        observeHistoryAndFlushPending()
        if (initialSession.status == DeepFocusStatus.ACTIVE) {
            startTicker()
        }
    }

    fun refreshStatus() {
        val app = getApplication<Application>()
        val session = DeepFocusController.refresh(app)
        val permissions = DeepFocusPermissions.check(app, store)
        _uiState.update { it.copy(session = session, permissions = permissions) }
        if (session.status == DeepFocusStatus.ACTIVE) {
            startTicker()
        } else {
            tickerJob?.cancel()
            tickerJob = null
        }
        flushPendingSync()
    }

    fun loadInstalledApps() {
        if (_uiState.value.isLoadingApps) return
        _uiState.update { it.copy(isLoadingApps = true) }
        viewModelScope.launch {
            val apps = runCatching {
                DeepFocusAppCatalog.loadLaunchableApps(getApplication())
            }.getOrDefault(emptyList())
            // Keep only still-valid non-protected selections
            val validPkgSet = apps.map { it.packageName }.toSet()
            val cleanedSelection = if (validPkgSet.isNotEmpty()) {
                _uiState.value.selectedPackages.filter { it in validPkgSet }.toSet()
            } else {
                _uiState.value.selectedPackages
            }
            if (cleanedSelection != _uiState.value.selectedPackages) {
                store.setSelectedPackages(cleanedSelection)
            }
            _uiState.update {
                it.copy(
                    installedApps = apps,
                    selectedPackages = cleanedSelection,
                    isLoadingApps = false,
                )
            }
        }
    }

    fun setDurationMinutes(minutes: Int) {
        val safe = minutes.coerceIn(
            DeepFocusTimeUtils.MIN_DURATION_MINUTES,
            DeepFocusTimeUtils.MAX_DURATION_MINUTES,
        )
        store.setPreferredDurationMinutes(safe)
        _uiState.update { it.copy(durationMinutes = safe) }
    }

    fun togglePackageSelected(packageName: String) {
        val current = _uiState.value.selectedPackages
        val next = if (packageName in current) {
            current - packageName
        } else {
            if (current.size >= DeepFocusTimeUtils.MAX_SELECTED_APPS) return
            current + packageName
        }
        store.setSelectedPackages(next)
        _uiState.update { it.copy(selectedPackages = next) }
    }

    fun setSelectedPackages(packages: Set<String>) {
        val capped = packages.take(DeepFocusTimeUtils.MAX_SELECTED_APPS).toSet()
        store.setSelectedPackages(capped)
        _uiState.update { it.copy(selectedPackages = capped) }
    }

    fun setAllowPause(allow: Boolean) {
        store.setAllowPausePreference(allow)
        _uiState.update { it.copy(allowPause = allow) }
    }

    fun setCallsOnlyEnabled(enabled: Boolean) {
        store.setCallsOnlyEnabled(enabled)
        _uiState.update { it.copy(callsOnlyEnabled = enabled) }
    }

    fun setCallerPolicy(policy: CallerPolicy) {
        store.setCallerPolicy(policy)
        _uiState.update { it.copy(callerPolicy = policy) }
    }

    fun setAllowRepeatCallers(allow: Boolean) {
        store.setAllowRepeatCallers(allow)
        _uiState.update { it.copy(allowRepeatCallers = allow) }
    }

    fun setAllowAlarms(allow: Boolean) {
        store.setAllowAlarms(allow)
        _uiState.update { it.copy(allowAlarms = allow) }
    }

    fun setEmergencyContact(number: String) {
        val cleaned = number.filter { it.isDigit() || it in "+- ()" }.trim().take(24)
        store.setEmergencyContactNumber(cleaned)
        _uiState.update { it.copy(emergencyContact = cleaned) }
    }

    fun acceptAccessibilityDisclosure(accepted: Boolean) {
        store.setAcceptedAccessibilityDisclosure(accepted)
        val perms = DeepFocusPermissions.check(getApplication(), store)
        _uiState.update { it.copy(permissions = perms) }
    }

    fun startNow() {
        val s = _uiState.value
        val app = getApplication<Application>()
        val started = DeepFocusController.startNow(
            context = app,
            durationMinutes = s.durationMinutes,
            selectedPackages = s.selectedPackages,
            allowPause = s.allowPause,
            callsOnlyEnabled = s.callsOnlyEnabled,
            callerPolicy = s.callerPolicy,
            allowRepeatCallers = s.allowRepeatCallers,
            allowAlarms = s.allowAlarms,
            userId = currentUserId,
        )
        val perms = DeepFocusPermissions.check(app, store)
        val notice = when {
            s.selectedPackages.isNotEmpty() && !perms.canDetectBlockedApps ->
                "Timer started. Grant Usage Access to enable app blocking."
            s.callsOnlyEnabled && !started.callsOnlyApplied ->
                started.callsOnlyStatusNote ?: "Calls-Only skipped: DND permission not granted."
            else -> "Deep Focus started."
        }
        _uiState.update { it.copy(session = started, permissions = perms, feedback = notice, error = null) }
        startTicker()
    }

    fun schedule(startWallMs: Long, endWallMs: Long) {
        val s = _uiState.value
        val app = getApplication<Application>()
        DeepFocusController.scheduleSession(
            context = app,
            startWallMs = startWallMs,
            endWallMs = endWallMs,
            selectedPackages = s.selectedPackages,
            allowPause = s.allowPause,
            callsOnlyEnabled = s.callsOnlyEnabled,
            callerPolicy = s.callerPolicy,
            allowRepeatCallers = s.allowRepeatCallers,
            allowAlarms = s.allowAlarms,
            userId = currentUserId,
        ).fold(
            onSuccess = { scheduled ->
                _uiState.update {
                    it.copy(
                        session = scheduled,
                        feedback = "Deep Focus session scheduled.",
                        error = null,
                    )
                }
            },
            onFailure = { err ->
                _uiState.update { it.copy(error = err.localizedMessage ?: "Could not schedule session.") }
            },
        )
    }

    fun cancelScheduled() {
        val cleared = DeepFocusController.cancelScheduled(getApplication())
        _uiState.update { it.copy(session = cleared, feedback = "Scheduled session cancelled.") }
    }

    fun pause() {
        val paused = DeepFocusController.pauseSession(getApplication())
        tickerJob?.cancel()
        tickerJob = null
        _uiState.update { it.copy(session = paused) }
    }

    fun resume() {
        val resumed = DeepFocusController.resumeSession(getApplication())
        _uiState.update { it.copy(session = resumed) }
        if (resumed.status == DeepFocusStatus.ACTIVE) {
            startTicker()
        }
    }

    fun endEarly() {
        val idle = DeepFocusController.endSession(getApplication(), expiredNaturally = false)
        tickerJob?.cancel()
        tickerJob = null
        _uiState.update {
            it.copy(
                session = idle,
                permissions = DeepFocusPermissions.check(getApplication(), store),
                feedback = "Deep Focus session ended.",
            )
        }
        flushPendingSync()
    }

    fun deleteHistorySession(sessionId: String) {
        val repo = repository ?: return
        val uid = currentUserId ?: return
        viewModelScope.launch {
            repo.deleteDeepFocusSession(uid, sessionId).onFailure { err ->
                _uiState.update { it.copy(error = err.localizedMessage ?: "Could not delete session.") }
            }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(feedback = null, error = null) }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = viewModelScope.launch {
            while (true) {
                val refreshed = DeepFocusController.refresh(getApplication())
                _uiState.update {
                    it.copy(
                        session = refreshed,
                        permissions = DeepFocusPermissions.check(getApplication(), store),
                    )
                }
                if (refreshed.status != DeepFocusStatus.ACTIVE) {
                    flushPendingSync()
                    break
                }
                delay(500L)
            }
        }
    }

    private fun observeHistoryAndFlushPending() {
        val repo = repository ?: return
        val uid = currentUserId ?: return
        flushPendingSync()
        historyJob?.cancel()
        historyJob = viewModelScope.launch {
            repo.observeDeepFocusSessions(uid)
                .catch { error ->
                    _uiState.update {
                        it.copy(historyError = error.localizedMessage ?: "Couldn't load session history.")
                    }
                }
                .collect { chunk ->
                    _uiState.update {
                        it.copy(
                            history = chunk.items.sortedByDescending { item ->
                                item.endTimestamp?.seconds ?: item.createdAt?.seconds ?: 0L
                            },
                            historyError = null,
                        )
                    }
                }
        }
    }

    private fun flushPendingSync() {
        val repo = repository ?: return
        val uid = currentUserId ?: return
        val pending = store.loadPendingSyncRecords().filter { it.userId == uid }
        if (pending.isEmpty()) return
        viewModelScope.launch {
            pending.forEach { record ->
                val result = repo.saveDeepFocusSession(uid, record)
                if (result.isSuccess) {
                    store.removePendingSync(record.sessionId)
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        tickerJob?.cancel()
        historyJob?.cancel()
    }
}
