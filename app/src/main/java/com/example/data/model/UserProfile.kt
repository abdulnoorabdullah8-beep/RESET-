package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val photoUrl: String? = null,
    val sleepGoalMinutes: Long = DEFAULT_SLEEP_GOAL_MINUTES,
    val dailyStudyGoalMinutes: Long = DEFAULT_STUDY_GOAL_MINUTES,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    companion object {
        const val DEFAULT_SLEEP_GOAL_MINUTES = 480L
        const val DEFAULT_STUDY_GOAL_MINUTES = 60L
        const val MIN_SLEEP_GOAL_MINUTES = 60L
        const val MAX_SLEEP_GOAL_MINUTES = 960L
        const val MIN_STUDY_GOAL_MINUTES = 0L
        const val MAX_STUDY_GOAL_MINUTES = 720L
        const val MAX_DISPLAY_NAME_LENGTH = 100
        const val MAX_EMAIL_LENGTH = 200
        const val MAX_PHOTO_URL_LENGTH = 500
    }
}
