package com.example.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firestore.classifySyncFailure
import com.example.data.model.CollectionState
import com.example.data.model.FitnessLog
import com.example.data.model.FitnessType
import com.example.data.model.Habit
import com.example.data.model.HabitCompletion
import com.example.data.model.MindsetEntry
import com.example.data.model.MoodOption
import com.example.data.model.ResetDateUtils
import com.example.data.model.SleepLog
import com.example.data.model.StudySession
import com.example.data.model.StudySource
import com.example.data.model.SyncFailureKind
import com.example.data.model.TrackerSyncBanner
import com.example.data.repository.CollectionChunk
import com.example.data.repository.ResetDataRepository
import com.example.data.timer.FocusTimerStore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TimerState(
    val running: Boolean = false,
    val elapsedSeconds: Int = 0,
    val isSubmitting: Boolean = false,
)

class TrackerViewModel(
    private val repository: ResetDataRepository,
    private val currentUserId: String,
    private val timerStore: FocusTimerStore? = null,
) : ViewModel() {

    private val _feedback = MutableStateFlow<String?>(null)
    val feedback: StateFlow<String?> = _feedback.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _timerState = MutableStateFlow(TimerState())
    val timerState: StateFlow<TimerState> = _timerState.asStateFlow()

    private val _habitsState = MutableStateFlow(CollectionState<Habit>())
    private val _completionsState = MutableStateFlow(CollectionState<HabitCompletion>())
    private val _mindsetState = MutableStateFlow(CollectionState<MindsetEntry>())
    private val _studyState = MutableStateFlow(CollectionState<StudySession>())
    private val _fitnessState = MutableStateFlow(CollectionState<FitnessLog>())
    private val _sleepState = MutableStateFlow(CollectionState<SleepLog>())

    // Read-only convenience flows preserved for screens (never cleared to empty on transient failure)
    val habits: StateFlow<List<Habit>> = _habitsState.toItemsStateFlow()
    val completions: StateFlow<List<HabitCompletion>> = _completionsState.toItemsStateFlow()
    val mindsetEntries: StateFlow<List<MindsetEntry>> = _mindsetState.toItemsStateFlow()
    val studySessions: StateFlow<List<StudySession>> = _studyState.toItemsStateFlow()
    val fitnessLogs: StateFlow<List<FitnessLog>> = _fitnessState.toItemsStateFlow()
    val sleepLogs: StateFlow<List<SleepLog>> = _sleepState.toItemsStateFlow()

    val syncBanner: StateFlow<TrackerSyncBanner> = combine(
        listOf(_habitsState, _completionsState, _mindsetState, _studyState, _fitnessState, _sleepState)
    ) { states ->
        val firstError = states.firstOrNull { it.errorKind != null }
        TrackerSyncBanner(
            isLoading = states.any { it.isLoading },
            isOfflineCache = states.any { !it.isLoading && it.isFromCache },
            hasPendingWrites = states.any { it.hasPendingWrites },
            errorKind = firstError?.errorKind,
            errorMessage = firstError?.errorMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = TrackerSyncBanner(isLoading = true),
    )

    private var streamJobs: List<Job> = emptyList()
    private var timerJob: Job? = null
    private var isSubmittingStudy = false

    init {
        restoreTimerFromStore()
        startStreams()
    }

    private fun <T> MutableStateFlow<CollectionState<T>>.toItemsStateFlow(): StateFlow<List<T>> {
        val out = MutableStateFlow(value.items)
        viewModelScope.launch {
            collect { out.value = it.items }
        }
        return out.asStateFlow()
    }

    private fun <T> collectInto(
        flow: Flow<CollectionChunk<T>>,
        target: MutableStateFlow<CollectionState<T>>,
        label: String,
    ): Job = viewModelScope.launch {
        target.update { it.copy(isLoading = it.items.isEmpty(), errorKind = null, errorMessage = null) }
        flow.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            val kind = classifySyncFailure(root)
            val msg = when (kind) {
                SyncFailureKind.PERMISSION_DENIED -> "Permission denied loading $label."
                SyncFailureKind.AUTH_EXPIRED -> "Session expired. Please sign in again."
                SyncFailureKind.NETWORK_OFFLINE -> "Offline — couldn't refresh $label."
                SyncFailureKind.UNKNOWN -> root.localizedMessage ?: "Failed to sync $label."
            }
            // Keep previously loaded items intact instead of masking errors as empty data.
            target.update { prev ->
                prev.copy(
                    isLoading = false,
                    errorKind = kind,
                    errorMessage = msg,
                )
            }
            _errorMessage.value = msg
        }.collect { chunk ->
            target.value = CollectionState(
                items = chunk.items,
                isLoading = false,
                isFromCache = chunk.isFromCache,
                hasPendingWrites = chunk.hasPendingWrites,
                errorKind = null,
                errorMessage = null,
            )
        }
    }

    fun startStreams() {
        streamJobs.forEach { it.cancel() }
        streamJobs = listOf(
            collectInto(repository.observeHabits(currentUserId), _habitsState, "habits"),
            collectInto(repository.observeHabitCompletions(currentUserId), _completionsState, "completions"),
            collectInto(repository.observeMindsetEntries(currentUserId), _mindsetState, "mindset"),
            collectInto(repository.observeStudySessions(currentUserId), _studyState, "study sessions"),
            collectInto(repository.observeFitnessLogs(currentUserId), _fitnessState, "fitness logs"),
            collectInto(repository.observeSleepLogs(currentUserId), _sleepState, "sleep logs"),
        )
    }

    fun retrySync() {
        _errorMessage.value = null
        startStreams()
    }

    fun clearMessages() {
        _feedback.value = null
        _errorMessage.value = null
    }

    private fun launchMutation(successText: String?, block: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            _errorMessage.value = null
            _feedback.value = null
            block().fold(
                onSuccess = {
                    if (successText != null) _feedback.value = successText
                },
                onFailure = { error ->
                    _errorMessage.value = error.localizedMessage ?: "Could not save changes."
                },
            )
        }
    }

    // ---- Habits ----

    fun saveHabit(
        habitId: String?,
        title: String,
        notes: String?,
        scheduleDays: List<Int>,
    ) {
        launchMutation(if (habitId == null) "Habit added" else "Habit updated") {
            repository.saveHabit(currentUserId, habitId, title, notes, scheduleDays, active = true)
        }
    }

    fun deleteHabit(habitId: String) {
        launchMutation("Habit deleted") {
            repository.deleteHabit(currentUserId, habitId)
        }
    }

    fun toggleHabitCompleted(habitId: String, dateKey: String, completed: Boolean) {
        launchMutation(null) {
            repository.setHabitCompleted(currentUserId, habitId, dateKey, completed)
        }
    }

    // ---- Mindset ----

    fun saveMindsetEntry(
        mood: MoodOption,
        confidenceScore: Int,
        overthinkingNote: String?,
        comparisonNote: String?,
        wentWellNote: String?,
        improvementNote: String?,
        reflectionNote: String?,
        dateKey: String = ResetDateUtils.todayDateKey(),
    ) {
        launchMutation("Check-in saved privately") {
            repository.saveMindsetEntry(
                userId = currentUserId,
                dateKey = dateKey,
                mood = mood,
                confidenceScore = confidenceScore,
                overthinkingNote = overthinkingNote,
                comparisonNote = comparisonNote,
                wentWellNote = wentWellNote,
                improvementNote = improvementNote,
                reflectionNote = reflectionNote,
            )
        }
    }

    // ---- Career / DevOps (monotonic, drift-free, persisted focus timer) ----

    private fun restoreTimerFromStore() {
        val store = timerStore ?: return
        val snapshot = store.load()
        val elapsed = store.computeElapsedSeconds(snapshot)
        _timerState.value = TimerState(running = snapshot.running, elapsedSeconds = elapsed)
        if (snapshot.running) {
            startTimerTicker()
        }
    }

    private fun startTimerTicker() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (_timerState.value.running) {
                val store = timerStore
                if (store != null) {
                    val elapsed = store.computeElapsedSeconds()
                    _timerState.update { it.copy(elapsedSeconds = elapsed) }
                } else {
                    _timerState.update { it.copy(elapsedSeconds = it.elapsedSeconds + 1) }
                }
                delay(500L)
            }
        }
    }

    fun startTimer() {
        if (_timerState.value.running) return
        val store = timerStore
        val elapsed = if (store != null) {
            val snap = store.start()
            store.computeElapsedSeconds(snap)
        } else {
            _timerState.value.elapsedSeconds
        }
        _timerState.update { it.copy(running = true, elapsedSeconds = elapsed) }
        startTimerTicker()
    }

    fun pauseTimer() {
        timerJob?.cancel()
        timerJob = null
        val store = timerStore
        val elapsed = if (store != null) {
            val snap = store.pause()
            store.computeElapsedSeconds(snap)
        } else {
            _timerState.value.elapsedSeconds
        }
        _timerState.update { it.copy(running = false, elapsedSeconds = elapsed) }
    }

    fun resetTimer() {
        timerJob?.cancel()
        timerJob = null
        timerStore?.reset()
        _timerState.value = TimerState()
    }

    fun addStudySession(
        topic: String,
        durationMinutes: Int,
        notes: String?,
        lessonCompleted: Boolean,
        source: StudySource,
        dateKey: String = ResetDateUtils.todayDateKey(),
    ) {
        if (isSubmittingStudy) return
        isSubmittingStudy = true
        _timerState.update { it.copy(isSubmitting = true) }
        viewModelScope.launch {
            _errorMessage.value = null
            _feedback.value = null
            try {
                val result = repository.addStudySession(
                    userId = currentUserId,
                    dateKey = dateKey,
                    topic = topic,
                    durationMinutes = durationMinutes,
                    notes = notes,
                    lessonCompleted = lessonCompleted,
                    source = source,
                )
                result.fold(
                    onSuccess = {
                        if (source == StudySource.TIMER) {
                            resetTimer()
                        }
                        _feedback.value = "Study session logged"
                    },
                    onFailure = { error ->
                        _errorMessage.value = error.localizedMessage ?: "Could not save study session."
                    },
                )
            } finally {
                isSubmittingStudy = false
                _timerState.update { it.copy(isSubmitting = false) }
            }
        }
    }

    fun deleteStudySession(sessionId: String) {
        launchMutation("Session deleted") {
            repository.deleteStudySession(currentUserId, sessionId)
        }
    }

    // ---- Fitness ----

    fun addFitnessLog(
        activityType: FitnessType,
        title: String,
        durationMinutes: Int,
        distanceKm: Double?,
        notes: String?,
        dateKey: String = ResetDateUtils.todayDateKey(),
    ) {
        launchMutation("Activity logged") {
            repository.addFitnessLog(
                userId = currentUserId,
                dateKey = dateKey,
                activityType = activityType,
                title = title,
                durationMinutes = durationMinutes,
                distanceKm = distanceKm,
                notes = notes,
            )
        }
    }

    fun deleteFitnessLog(logId: String) {
        launchMutation("Log deleted") {
            repository.deleteFitnessLog(currentUserId, logId)
        }
    }

    // ---- Sleep ----

    fun saveSleepLog(
        bedtimeHour: Int,
        bedtimeMinute: Int,
        wakeHour: Int,
        wakeMinute: Int,
        notes: String?,
        dateKey: String = ResetDateUtils.todayDateKey(),
    ) {
        val duration = ResetDateUtils.computeSleepDurationMinutes(bedtimeHour, bedtimeMinute, wakeHour, wakeMinute)
        if (duration == null) {
            _errorMessage.value = "Bedtime and wake-up time must be different."
            return
        }
        launchMutation("Sleep saved (${ResetDateUtils.formatMinutes(duration)})") {
            repository.saveSleepLog(
                userId = currentUserId,
                dateKey = dateKey,
                bedtimeHour = bedtimeHour,
                bedtimeMinute = bedtimeMinute,
                wakeHour = wakeHour,
                wakeMinute = wakeMinute,
                durationMinutes = duration,
                notes = notes,
            )
        }
    }

    fun deleteSleepLog(dateKey: String) {
        launchMutation("Sleep log deleted") {
            repository.deleteSleepLog(currentUserId, dateKey)
        }
    }

    // ---- Privacy ----

    suspend fun exportAllUserDataJson(): Result<String> =
        repository.exportAllUserDataJson(currentUserId)

    suspend fun deleteAllUserData(uid: String): Result<Unit> {
        timerStore?.reset()
        return repository.deleteAllUserData(uid)
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        streamJobs.forEach { it.cancel() }
    }
}
