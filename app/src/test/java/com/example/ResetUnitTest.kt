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
import java.util.TimeZone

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
    fun `computeSleepDurationMinutes rejects identical times, over 20h, and invalid bounds`() {
        assertNull(ResetDateUtils.computeSleepDurationMinutes(7, 0, 7, 0))
        // 23:00 -> 22:30 next day = 23h 30m (1410 min > 1200 max)
        assertNull(ResetDateUtils.computeSleepDurationMinutes(23, 0, 22, 30))
        assertNull(ResetDateUtils.computeSleepDurationMinutes(-1, 0, 7, 0))
        assertNull(ResetDateUtils.computeSleepDurationMinutes(24, 0, 7, 0))
        assertNull(ResetDateUtils.computeSleepDurationMinutes(23, 60, 7, 0))
        assertNull(ResetDateUtils.computeSleepDurationMinutes(23, 0, 7, -5))
    }

    @Test
    fun `formatMinutes formats hours and minutes cleanly and clamps negatives`() {
        assertEquals("0m", ResetDateUtils.formatMinutes(-15))
        assertEquals("0m", ResetDateUtils.formatMinutes(0))
        assertEquals("45m", ResetDateUtils.formatMinutes(45))
        assertEquals("1h", ResetDateUtils.formatMinutes(60))
        assertEquals("1h 25m", ResetDateUtils.formatMinutes(85))
    }

    @Test
    fun `formatClock and formatTimer pad digits and render hours past 60m`() {
        assertEquals("07:05", ResetDateUtils.formatClock(7, 5))
        assertEquals("00:00", ResetDateUtils.formatTimer(-10))
        assertEquals("00:09", ResetDateUtils.formatTimer(9))
        assertEquals("12:34", ResetDateUtils.formatTimer(12 * 60 + 34))
        assertEquals("1:05:09", ResetDateUtils.formatTimer(3600 + 5 * 60 + 9))
        assertEquals("12:00:00", ResetDateUtils.formatTimer(12 * 3600))
    }

    @Test
    fun `isoDayOfWeek maps Monday to 1 and Sunday to 7`() {
        val monday = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 28) } // Monday
        val sunday = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 27) } // Sunday
        assertEquals(1, ResetDateUtils.isoDayOfWeek(monday))
        assertEquals(7, ResetDateUtils.isoDayOfWeek(sunday))
    }

    @Test
    fun `isoDayOfWeekForDateKey matches known calendar dates across timezones`() {
        val ny = TimeZone.getTimeZone("America/New_York")
        val tokyo = TimeZone.getTimeZone("Asia/Tokyo")
        assertEquals(1, ResetDateUtils.isoDayOfWeekForDateKey("2026-12-28", ny))
        assertEquals(1, ResetDateUtils.isoDayOfWeekForDateKey("2026-12-28", tokyo))
        assertEquals(7, ResetDateUtils.isoDayOfWeekForDateKey("2026-12-27", ny))
        assertEquals(4, ResetDateUtils.isoDayOfWeekForDateKey("2024-02-29", ny)) // leap day Thursday
        assertEquals(1, ResetDateUtils.isoDayOfWeekForDateKey("invalid-key", ny))
    }

    @Test
    fun `recentDateKeys returns exact count ending with today`() {
        val keys7 = ResetDateUtils.recentDateKeys(7)
        val keys30 = ResetDateUtils.recentDateKeys(30)
        assertEquals(7, keys7.size)
        assertEquals(30, keys30.size)
        assertEquals(ResetDateUtils.todayDateKey(), keys7.last())
        assertEquals(keys7.toSet().size, 7)
        assertEquals(emptyList<String>(), ResetDateUtils.recentDateKeys(0))
    }

    @Test
    fun `recentDateKeys stays continuous across DST spring-forward and fall-back`() {
        val ny = TimeZone.getTimeZone("America/New_York")

        // Spring forward: 2026-03-08 (23-hour day in America/New_York)
        val springAnchor = Calendar.getInstance(ny).apply {
            set(2026, Calendar.MARCH, 10, 0, 15, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val springKeys = ResetDateUtils.recentDateKeys(5, timeZone = ny, anchorMillis = springAnchor)
        assertEquals(
            listOf("2026-03-06", "2026-03-07", "2026-03-08", "2026-03-09", "2026-03-10"),
            springKeys,
        )

        // Fall back: 2026-11-01 (25-hour day in America/New_York)
        val fallAnchor = Calendar.getInstance(ny).apply {
            set(2026, Calendar.NOVEMBER, 3, 0, 15, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val fallKeys = ResetDateUtils.recentDateKeys(5, timeZone = ny, anchorMillis = fallAnchor)
        assertEquals(
            listOf("2026-10-30", "2026-10-31", "2026-11-01", "2026-11-02", "2026-11-03"),
            fallKeys,
        )
    }

    @Test
    fun `recentDateKeys handles leap year boundary correctly`() {
        val utc = TimeZone.getTimeZone("UTC")
        val leapAnchor = Calendar.getInstance(utc).apply {
            set(2024, Calendar.MARCH, 1, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals(
            listOf("2024-02-28", "2024-02-29", "2024-03-01"),
            ResetDateUtils.recentDateKeys(3, timeZone = utc, anchorMillis = leapAnchor),
        )
    }

    @Test
    fun `todayDateKey respects explicit timezone around midnight`() {
        val utc = TimeZone.getTimeZone("UTC")
        val la = TimeZone.getTimeZone("America/Los_Angeles")
        val tokyo = TimeZone.getTimeZone("Asia/Tokyo")
        // 2026-12-30 23:30 UTC -> LA is 15:30 same day; Tokyo is 08:30 next day
        val instant = Calendar.getInstance(utc).apply {
            set(2026, Calendar.DECEMBER, 30, 23, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals("2026-12-30", ResetDateUtils.todayDateKey(la, instant))
        assertEquals("2026-12-31", ResetDateUtils.todayDateKey(tokyo, instant))
    }

    @Test
    fun `millisUntilNextLocalMidnight targets 00 00 01 of next local day`() {
        val utc = TimeZone.getTimeZone("UTC")
        val almostMidnight = Calendar.getInstance(utc).apply {
            set(2026, Calendar.DECEMBER, 30, 23, 59, 30)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals(31_000L, ResetDateUtils.millisUntilNextLocalMidnight(utc, almostMidnight))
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

