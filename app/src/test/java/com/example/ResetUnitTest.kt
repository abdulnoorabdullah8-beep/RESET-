package com.example

import com.example.data.model.FitnessType
import com.example.data.model.MoodOption
import com.example.data.model.ResetDateUtils
import com.example.data.model.StudySource
import com.example.data.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ResetUnitTest {

    @Test
    fun `computeSleepDurationMinutes handles cross midnight sleep`() {
        assertEquals(465, ResetDateUtils.computeSleepDurationMinutes(23, 30, 7, 15))
        assertEquals(480, ResetDateUtils.computeSleepDurationMinutes(23, 0, 7, 0))
    }

    @Test
    fun `computeSleepDurationMinutes handles same day nap`() {
        assertEquals(90, ResetDateUtils.computeSleepDurationMinutes(13, 0, 14, 30))
    }

    @Test
    fun `computeSleepDurationMinutes rejects identical times and over 20h`() {
        assertNull(ResetDateUtils.computeSleepDurationMinutes(7, 0, 7, 0))
        // 23:00 -> 22:30 next day = 23h 30m (1410 min > 1200 max)
        assertNull(ResetDateUtils.computeSleepDurationMinutes(23, 0, 22, 30))
    }

    @Test
    fun `formatMinutes formats hours and minutes cleanly`() {
        assertEquals("0m", ResetDateUtils.formatMinutes(0))
        assertEquals("45m", ResetDateUtils.formatMinutes(45))
        assertEquals("1h", ResetDateUtils.formatMinutes(60))
        assertEquals("1h 25m", ResetDateUtils.formatMinutes(85))
    }

    @Test
    fun `formatClock and formatTimer pad single digits`() {
        assertEquals("07:05", ResetDateUtils.formatClock(7, 5))
        assertEquals("00:09", ResetDateUtils.formatTimer(9))
        assertEquals("12:34", ResetDateUtils.formatTimer(12 * 60 + 34))
    }

    @Test
    fun `isoDayOfWeek maps Monday to 1 and Sunday to 7`() {
        val monday = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 28) } // Monday
        val sunday = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 27) } // Sunday
        assertEquals(1, ResetDateUtils.isoDayOfWeek(monday))
        assertEquals(7, ResetDateUtils.isoDayOfWeek(sunday))
    }

    @Test
    fun `recentDateKeys returns exact count ending with today`() {
        val keys7 = ResetDateUtils.recentDateKeys(7)
        val keys30 = ResetDateUtils.recentDateKeys(30)
        assertEquals(7, keys7.size)
        assertEquals(30, keys30.size)
        assertEquals(ResetDateUtils.todayDateKey(), keys7.last())
        assertEquals(keys7.toSet().size, 7)
    }

    @Test
    fun `enum parsers fall back safely on unknown input`() {
        assertEquals(MoodOption.GREAT, MoodOption.fromRaw("GREAT"))
        assertEquals(MoodOption.STEADY, MoodOption.fromRaw("UNKNOWN"))
        assertEquals(StudySource.TIMER, StudySource.fromRaw("TIMER"))
        assertEquals(StudySource.MANUAL, StudySource.fromRaw(null))
        assertEquals(FitnessType.CARDIO, FitnessType.fromRaw("CARDIO"))
        assertEquals(FitnessType.WALK, FitnessType.fromRaw("INVALID"))
    }

    @Test
    fun `user profile defaults stay within valid firestore bounds`() {
        assertTrue(UserProfile.DEFAULT_SLEEP_GOAL_MINUTES in UserProfile.MIN_SLEEP_GOAL_MINUTES..UserProfile.MAX_SLEEP_GOAL_MINUTES)
        assertTrue(UserProfile.DEFAULT_STUDY_GOAL_MINUTES in UserProfile.MIN_STUDY_GOAL_MINUTES..UserProfile.MAX_STUDY_GOAL_MINUTES)
    }
}
