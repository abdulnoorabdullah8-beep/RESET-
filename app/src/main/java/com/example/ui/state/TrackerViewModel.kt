package com.example.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import com.example.data.repository.ResetDataRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TimerState(
    val running: Boolean = false,
    val elapsedSeconds: Int = 0,
)

class TrackerViewModel(
    private val repository: ResetDataRepository,
    private val currentUserId: String,
) : ViewModel() {

    private val _feedback = MutableStateFlow<String?>(null)
    val feedback: StateFlow<String?> = _feedback.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _timerState = MutableStateFlow(TimerState())
    val timerState: StateFlow<TimerState> = _timerState.asStateFlow()

    private var timerJob: Job? = null

    private fun <T> Flow<List<T>>.asSafeState(label: String): StateFlow<List<T>> =
        this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            _errorMessage.value = root.localizedMessage ?: "Failed to sync $label."
            emit(emptyList())
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList(),
        )

    val habits: StateFlow<List<Habit>> =
        repository.observeHabits(currentUserId).asSafeState("habits")

    val completions: StateFlow<List<HabitCompletion>> =
        repository.observeHabitCompletions(currentUserId).asSafeState("completions")

    val mindsetEntries: StateFlow<List<MindsetEntry>> =
        repository.observeMindsetEntries(currentUserId).asSafeState("mindset")

    val studySessions: StateFlow<List<StudySession>> =
        repository.observeStudySessions(currentUserId).asSafeState("study sessions")

    val fitnessLogs: StateFlow<List<FitnessLog>> =
        repository.observeFitnessLogs(currentUserId).asSafeState("fitness logs")

    val sleepLogs: StateFlow<List<SleepLog>> =
        repository.observeSleepLogs(currentUserId).asSafeState("sleep logs")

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

    // ---- Career / DevOps ----

    fun startTimer() {
        if (_timerState.value.running) return
        _timerState.update { it.copy(running = true) }
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                _timerState.update { it.copy(elapsedSeconds = it.elapsedSeconds + 1) }
            }
        }
    }

    fun pauseTimer() {
        timerJob?.cancel()
        timerJob = null
        _timerState.update { it.copy(running = false) }
    }

    fun resetTimer() {
        pauseTimer()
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
        launchMutation("Study session logged") {
            val result = repository.addStudySession(
                userId = currentUserId,
                dateKey = dateKey,
                topic = topic,
                durationMinutes = durationMinutes,
                notes = notes,
                lessonCompleted = lessonCompleted,
                source = source,
            )
            if (result.isSuccess && source == StudySource.TIMER) {
                resetTimer()
            }
            result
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

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
    }
}
