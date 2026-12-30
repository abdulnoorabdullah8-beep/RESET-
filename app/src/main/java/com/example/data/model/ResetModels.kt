package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class MoodOption(val label: String) {
    GREAT("Great"),
    STEADY("Steady"),
    LOW("Low"),
    STRESSED("Stressed"),
    ANXIOUS("Anxious"),
    ;

    companion object {
        fun fromRaw(raw: String?): MoodOption =
            entries.firstOrNull { it.name == raw } ?: STEADY
    }
}

enum class StudySource {
    TIMER,
    MANUAL,
    ;

    companion object {
        fun fromRaw(raw: String?): StudySource =
            entries.firstOrNull { it.name == raw } ?: MANUAL
    }
}

enum class FitnessType(val label: String) {
    WALK("Walk"),
    STRENGTH("Strength"),
    CARDIO("Cardio"),
    MOBILITY("Mobility"),
    OTHER("Other"),
    ;

    companion object {
        fun fromRaw(raw: String?): FitnessType =
            entries.firstOrNull { it.name == raw } ?: WALK
    }
}

@Keep
@IgnoreExtraProperties
data class Habit(
    @DocumentId val id: String = "",
    val title: String = "",
    val notes: String? = null,
    val scheduleDays: List<Long> = listOf(1L, 2L, 3L, 4L, 5L, 6L, 7L),
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class HabitCompletion(
    @DocumentId val id: String = "",
    val habitId: String = "",
    val dateKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class MindsetEntry(
    @DocumentId val id: String = "",
    val dateKey: String = "",
    val mood: String = MoodOption.STEADY.name,
    val confidenceScore: Long = 5L,
    val overthinkingNote: String? = null,
    val comparisonNote: String? = null,
    val wentWellNote: String? = null,
    val improvementNote: String? = null,
    val reflectionNote: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class StudySession(
    @DocumentId val id: String = "",
    val dateKey: String = "",
    val topic: String = "",
    val durationMinutes: Long = 0L,
    val notes: String? = null,
    val lessonCompleted: Boolean = false,
    val source: String = StudySource.MANUAL.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FitnessLog(
    @DocumentId val id: String = "",
    val dateKey: String = "",
    val activityType: String = FitnessType.WALK.name,
    val title: String = "",
    val durationMinutes: Long = 0L,
    val distanceKm: Double? = null,
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SleepLog(
    @DocumentId val id: String = "",
    val dateKey: String = "",
    val bedtimeHour: Long = 23L,
    val bedtimeMinute: Long = 0L,
    val wakeHour: Long = 7L,
    val wakeMinute: Long = 0L,
    val durationMinutes: Long = 480L,
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

object ResetDateUtils {
    private fun formatter(): SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd", Locale.US)

    fun todayDateKey(): String = formatter().format(Date())

    /** ISO weekday: 1 = Monday .. 7 = Sunday */
    fun isoDayOfWeek(cal: Calendar = Calendar.getInstance()): Int {
        return when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            Calendar.SUNDAY -> 7
            else -> 1
        }
    }

    fun recentDateKeys(days: Int): List<String> {
        val sdf = formatter()
        return (days - 1 downTo 0).map { offset ->
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_YEAR, -offset)
            sdf.format(cal.time)
        }
    }

    fun shortDayLetter(dateKey: String): String {
        return try {
            val date = formatter().parse(dateKey) ?: return ""
            SimpleDateFormat("EEEEE", Locale.getDefault()).format(date).uppercase()
        } catch (_: Exception) {
            ""
        }
    }

    fun shortDateLabel(dateKey: String): String {
        return try {
            val date = formatter().parse(dateKey) ?: return dateKey
            SimpleDateFormat("MMM d", Locale.getDefault()).format(date)
        } catch (_: Exception) {
            dateKey
        }
    }

    fun weekdayLabel(isoDay: Int): String = when (isoDay) {
        1 -> "M"
        2 -> "T"
        3 -> "W"
        4 -> "T"
        5 -> "F"
        6 -> "S"
        7 -> "S"
        else -> ""
    }

    fun formatMinutes(minutes: Int): String {
        val hrs = minutes / 60
        val mins = minutes % 60
        return when {
            hrs > 0 && mins > 0 -> "${hrs}h ${mins}m"
            hrs > 0 -> "${hrs}h"
            else -> "${mins}m"
        }
    }

    fun formatClock(hour: Int, minute: Int): String =
        String.format(Locale.US, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))

    fun formatTimer(elapsedSeconds: Int): String {
        val mins = elapsedSeconds / 60
        val secs = elapsedSeconds % 60
        return String.format(Locale.US, "%02d:%02d", mins, secs)
    }

    /** Handles cross-midnight sessions (e.g., 23:30 -> 07:15 = 465 min). Returns null if bed == wake. */
    fun computeSleepDurationMinutes(bedHour: Int, bedMin: Int, wakeHour: Int, wakeMin: Int): Int? {
        val bedTotal = bedHour * 60 + bedMin
        val wakeTotal = wakeHour * 60 + wakeMin
        if (bedTotal == wakeTotal) return null
        val diff = if (wakeTotal > bedTotal) wakeTotal - bedTotal else (24 * 60 - bedTotal) + wakeTotal
        return diff.takeIf { it in 1..1200 }
    }
}
