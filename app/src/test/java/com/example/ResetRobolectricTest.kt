package com.example

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.FitnessLog
import com.example.data.model.Habit
import com.example.data.model.HabitCompletion
import com.example.data.model.MindsetEntry
import com.example.data.model.MoodOption
import com.example.data.model.ResetDateUtils
import com.example.data.model.SleepLog
import com.example.data.model.StudySession
import com.example.ui.components.SyncStatusChip
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.state.ProfileUiState
import com.example.ui.state.ResetUiState
import com.example.ui.theme.ResetTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ResetRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `app metadata and firestore database id are properly configured`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("RESET", context.getString(R.string.app_name))
        assertEquals(
            "ai-studio-android-reset-345bf911-f694-4acc-99ed-40922c2b7f51",
            context.getString(R.string.firestore_database_id),
        )
        val allowBackup = (context.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP) != 0
        assertFalse("Expected android:allowBackup=false for security", allowBackup)
    }

    @Test
    fun `dashboard renders live completion metrics and handles preview chip`() {
        val today = ResetDateUtils.todayDateKey()
        val isoDay = ResetDateUtils.isoDayOfWeek().toLong()
        var chipClicked = false

        val habits = listOf(
            Habit(id = "h1", title = "Morning walk", scheduleDays = listOf(isoDay), active = true),
            Habit(id = "h2", title = "AWS IAM lab", scheduleDays = listOf(isoDay), active = true),
        )
        val completions = listOf(
            HabitCompletion(id = "h1_$today", habitId = "h1", dateKey = today),
        )
        val study = listOf(
            StudySession(id = "s1", dateKey = today, topic = "Docker basics", durationMinutes = 45L),
        )
        val fitness = listOf(
            FitnessLog(id = "f1", dateKey = today, title = "Evening walk", durationMinutes = 30L),
        )
        val sleep = listOf(
            SleepLog(id = today, dateKey = today, durationMinutes = 450L),
        )
        val mindset = listOf(
            MindsetEntry(id = today, dateKey = today, mood = MoodOption.GREAT.name, confidenceScore = 8L),
        )

        composeRule.setContent {
            ResetTheme {
                DashboardScreen(
                    uiState = ResetUiState(),
                    profileState = ProfileUiState.Success(null),
                    habits = habits,
                    completions = completions,
                    mindsetEntries = mindset,
                    studySessions = study,
                    fitnessLogs = fitness,
                    sleepLogs = sleep,
                    onToggleHabit = { _, _, _ -> },
                    onNavigate = {},
                    onOpenAccountSheet = { chipClicked = true },
                    isPreview = true,
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("daily_overview_card").assertIsDisplayed()
        composeRule.onNodeWithTag("sync_status_chip").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertTrue("Expected tapping preview chip to open sign-in", chipClicked)
    }

    @Test
    fun `analytics screen switches cleanly between 7d and 30d ranges`() {
        composeRule.setContent {
            ResetTheme {
                AnalyticsScreen(
                    habits = emptyList(),
                    completions = emptyList(),
                    mindsetEntries = emptyList(),
                    studySessions = emptyList(),
                    fitnessLogs = emptyList(),
                    sleepLogs = emptyList(),
                    sleepGoalMinutes = 480,
                    studyGoalMinutes = 60,
                    onBack = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("analytics_range_7d").assertIsDisplayed()
        composeRule.onNodeWithTag("analytics_range_30d").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("analytics_list").assertIsDisplayed()
    }

    @Test
    fun `sync status chip renders in preview mode`() {
        composeRule.setContent {
            ResetTheme {
                SyncStatusChip(
                    isSynced = false,
                    hasError = false,
                    isPreview = true,
                    onClick = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sync_status_chip").assertIsDisplayed()
    }
}
