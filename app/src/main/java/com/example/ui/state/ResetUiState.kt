package com.example.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.UserProfile
import com.example.data.repository.UserProfileRepository
import com.example.ui.navigation.ResetDestination
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface ProfileUiState {
    data object Loading : ProfileUiState
    data class Success(val profile: UserProfile?) : ProfileUiState
    data class Error(val message: String) : ProfileUiState
}

data class ResetUiState(
    val currentDestination: ResetDestination = ResetDestination.Dashboard,
    val formattedDate: String = formatToday(),
    val completionPercent: Int = 0,
    val completedTasks: Int = 0,
    val remainingTasks: Int = 0,
    val studyMinutesToday: Int = 0,
    val activityMinutesToday: Int = 0,
    val sleepDurationLabel: String? = null,
    val moodLabel: String? = null,
    val showAllSectionsSheet: Boolean = false,
    val showAccountSheet: Boolean = false,
    val isSavingGoals: Boolean = false,
    val goalMessage: String? = null,
    val goalError: String? = null,
)

private fun formatToday(): String {
    val formatter = SimpleDateFormat("EEEE, MMM d", Locale.getDefault())
    return formatter.format(Date())
}

class ResetViewModel(
    private val profileRepository: UserProfileRepository,
    private val currentUserId: String,
    signedInUser: FirebaseUser,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ResetUiState())
    val uiState: StateFlow<ResetUiState> = _uiState.asStateFlow()

    // Two-tier Flow error unwrapping per Firestore guidelines
    val profileState: StateFlow<ProfileUiState> = profileRepository.observeProfile(currentUserId)
        .map<UserProfile?, ProfileUiState> { profile -> ProfileUiState.Success(profile) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            emit(ProfileUiState.Error(rootError.message ?: "Failed to sync profile"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = ProfileUiState.Loading,
        )

    init {
        viewModelScope.launch {
            val result = profileRepository.ensureUserProfile(signedInUser)
            result.onFailure { error ->
                _uiState.update {
                    it.copy(goalError = error.localizedMessage ?: "Failed to initialize cloud profile.")
                }
            }
        }
    }

    fun navigateTo(destination: ResetDestination) {
        _uiState.update {
            it.copy(
                currentDestination = destination,
                showAllSectionsSheet = false,
            )
        }
    }

    fun navigateBackToDashboard() {
        _uiState.update { it.copy(currentDestination = ResetDestination.Dashboard) }
    }

    fun setAllSectionsSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showAllSectionsSheet = visible) }
    }

    fun setAccountSheetVisible(visible: Boolean) {
        _uiState.update {
            it.copy(
                showAccountSheet = visible,
                goalMessage = if (!visible) null else it.goalMessage,
                goalError = if (!visible) null else it.goalError,
            )
        }
    }

    private var lastGoalSaveEpochMs: Long = 0L

    fun updateGoals(sleepGoalMinutes: Long, dailyStudyGoalMinutes: Long) {
        val currentProfile = (profileState.value as? ProfileUiState.Success)?.profile
        if (currentProfile != null &&
            currentProfile.sleepGoalMinutes == sleepGoalMinutes &&
            currentProfile.dailyStudyGoalMinutes == dailyStudyGoalMinutes
        ) {
            _uiState.update { it.copy(goalMessage = "Goals are already up to date.", goalError = null) }
            return
        }
        val nowMs = System.currentTimeMillis()
        if (_uiState.value.isSavingGoals || (nowMs - lastGoalSaveEpochMs) < SAVE_COOLDOWN_MS) {
            _uiState.update {
                it.copy(goalError = "Please wait a moment before saving again.", goalMessage = null)
            }
            return
        }
        lastGoalSaveEpochMs = nowMs

        viewModelScope.launch {
            _uiState.update { it.copy(isSavingGoals = true, goalMessage = null, goalError = null) }
            val result = profileRepository.updateGoals(
                userId = currentUserId,
                sleepGoalMinutes = sleepGoalMinutes,
                dailyStudyGoalMinutes = dailyStudyGoalMinutes,
            )
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isSavingGoals = false,
                            goalMessage = "Goals saved to Firestore",
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isSavingGoals = false,
                            goalError = error.localizedMessage ?: "Could not save goals.",
                        )
                    }
                },
            )
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5000L
        const val SAVE_COOLDOWN_MS = 2000L
    }
}
