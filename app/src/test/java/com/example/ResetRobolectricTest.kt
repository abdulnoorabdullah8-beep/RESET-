package com.example

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.firestore.classifySyncFailure
import com.example.data.model.FitnessLog
import com.google.firebase.firestore.FirebaseFirestoreException
import com.example.data.model.Habit
import com.example.data.model.HabitCompletion
import com.example.data.model.MindsetEntry
import com.example.data.model.MoodOption
import com.example.data.model.ResetDateUtils
import com.example.data.model.SleepLog
import com.example.data.model.StudySession
import com.example.data.model.SyncFailureKind
import com.example.data.model.TrackerSyncBanner
import com.example.ui.components.AccountSyncSheet
import com.example.ui.components.SyncStatusBannerCard
import com.example.ui.components.SyncStatusChip
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.CareerScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FitnessScreen
import com.example.ui.screens.HabitsScreen
import com.example.ui.screens.MindsetScreen
import com.example.ui.screens.SleepScreen
import com.example.ui.state.ProfileUiState
import com.example.ui.state.ResetUiState
import com.example.ui.state.TimerState
import com.example.ui.theme.ResetTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test
    fun `sync status banner renders error with working retry button`() {
        var retried = false
        composeRule.setContent {
            ResetTheme {
                SyncStatusBannerCard(
                    banner = TrackerSyncBanner(
                        errorKind = SyncFailureKind.NETWORK_OFFLINE,
                        errorMessage = "You appear to be offline.",
                    ),
                    onRetry = { retried = true },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sync_error_banner").assertIsDisplayed()
        composeRule.onNodeWithText("You appear to be offline.").assertIsDisplayed()
        composeRule.onNodeWithTag("sync_retry_button").assertIsDisplayed().performClick()
        assertTrue(retried)
    }

    @Test
    fun `sync status banner distinguishes loading and offline cache states`() {
        composeRule.setContent {
            ResetTheme {
                SyncStatusBannerCard(
                    banner = TrackerSyncBanner(isLoading = true),
                    onRetry = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sync_loading_banner").assertIsDisplayed()
    }

    @Test
    fun `sync status banner renders offline cache notice when loaded from cache`() {
        composeRule.setContent {
            ResetTheme {
                SyncStatusBannerCard(
                    banner = TrackerSyncBanner(isOfflineCache = true),
                    onRetry = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sync_offline_banner").assertIsDisplayed()
    }

    @Test
    fun `account sync sheet export triggers callback and delete requires exact DELETE confirmation`() {
        var exported = false
        var deleted = false

        composeRule.setContent {
            ResetTheme {
                AccountSyncSheet(
                    displayName = "Alice",
                    email = "alice@example.com",
                    profileState = ProfileUiState.Success(null),
                    isSavingGoals = false,
                    goalMessage = null,
                    goalError = null,
                    onSaveGoals = { _, _ -> },
                    onSignOut = {},
                    onDismiss = {},
                    onExportData = { exported = true },
                    onDeleteAccount = { deleted = true },
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("export_data_button").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(exported)

        composeRule.onNodeWithTag("delete_account_button").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("confirm_delete_account_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("delete_account_confirm_input").performTextInput("delete")
        composeRule.onNodeWithTag("confirm_delete_account_button").assertIsNotEnabled()

        // Replace lowercase with exact uppercase DELETE by clearing isn't needed if we start fresh;
        // type in another test or just verify cancel closes safely:
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()
        assertFalse(deleted)

        // Reopen and type exact DELETE
        composeRule.onNodeWithTag("delete_account_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("delete_account_confirm_input").performTextInput("DELETE")
        composeRule.onNodeWithTag("confirm_delete_account_button").assertIsEnabled().performClick()
        assertTrue(deleted)
    }

    @Test
    fun `habits screen requires confirmation before deleting a habit`() {
        var deletedId: String? = null
        val habit = Habit(
            id = "h1",
            title = "Evening Walk",
            scheduleDays = listOf(1L, 2L, 3L, 4L, 5L, 6L, 7L),
            active = true,
        )

        composeRule.setContent {
            ResetTheme {
                HabitsScreen(
                    habits = listOf(habit),
                    completions = emptyList(),
                    onSaveHabit = { _, _, _, _ -> },
                    onDeleteHabit = { deletedId = it },
                    onToggleComplete = { _, _, _ -> },
                    onBack = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("habit_delete_h1").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_delete_habit_button").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()
        assertNull("Cancel must not delete habit", deletedId)

        composeRule.onNodeWithTag("habit_delete_h1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_delete_habit_button").performClick()
        assertEquals("h1", deletedId)
    }

    @Test
    fun `mindset screen displays all saved journal fields in history`() {
        val entry = MindsetEntry(
            id = "2026-12-20",
            dateKey = "2026-12-20",
            mood = MoodOption.STEADY.name,
            confidenceScore = 8L,
            overthinkingNote = "Paused before spiraling",
            comparisonNote = "Focused on own pace",
            wentWellNote = "Finished IAM lab",
            improvementNote = "Start 15m earlier",
            reflectionNote = "Quiet steady progress",
        )

        composeRule.setContent {
            ResetTheme {
                MindsetScreen(
                    entries = listOf(entry),
                    onSaveEntry = { _, _, _, _, _, _, _ -> },
                    onBack = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("mindset_list").performScrollToNode(hasText("Paused before spiraling"))
        composeRule.onNodeWithText("Paused before spiraling").assertIsDisplayed()
        composeRule.onNodeWithTag("mindset_list").performScrollToNode(hasText("Focused on own pace"))
        composeRule.onNodeWithText("Focused on own pace").assertIsDisplayed()
        composeRule.onNodeWithTag("mindset_list").performScrollToNode(hasText("Finished IAM lab"))
        composeRule.onNodeWithText("Finished IAM lab").assertIsDisplayed()
        composeRule.onNodeWithTag("mindset_list").performScrollToNode(hasText("Start 15m earlier"))
        composeRule.onNodeWithText("Start 15m earlier").assertIsDisplayed()
        composeRule.onNodeWithTag("mindset_list").performScrollToNode(hasText("Quiet steady progress"))
        composeRule.onNodeWithText("Quiet steady progress").assertIsDisplayed()
    }

    @Test
    fun `career screen requires confirmation before deleting a study session`() {
        var deletedId: String? = null
        val today = ResetDateUtils.todayDateKey()
        val session = StudySession(id = "s1", dateKey = today, topic = "Docker Compose", durationMinutes = 45L)

        composeRule.setContent {
            ResetTheme {
                CareerScreen(
                    sessions = listOf(session),
                    dailyGoalMinutes = 60,
                    timerState = TimerState(),
                    onStartTimer = {},
                    onPauseTimer = {},
                    onResetTimer = {},
                    onAddSession = { _, _, _, _, _ -> },
                    onDeleteSession = { deletedId = it },
                    onBack = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("career_list").performScrollToNode(hasTestTag("study_delete_s1"))
        composeRule.onNodeWithTag("study_delete_s1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Cancel").performClick()
        assertNull(deletedId)

        composeRule.onNodeWithTag("study_delete_s1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_delete_study_button").performClick()
        assertEquals("s1", deletedId)
    }

    @Test
    fun `fitness screen requires confirmation before deleting a workout`() {
        var deletedId: String? = null
        val today = ResetDateUtils.todayDateKey()
        val log = FitnessLog(id = "f1", dateKey = today, title = "Hill walk", durationMinutes = 40L)

        composeRule.setContent {
            ResetTheme {
                FitnessScreen(
                    logs = listOf(log),
                    onAddLog = { _, _, _, _, _ -> },
                    onDeleteLog = { deletedId = it },
                    onBack = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("fitness_delete_f1").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Cancel").performClick()
        assertNull(deletedId)

        composeRule.onNodeWithTag("fitness_delete_f1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_delete_fitness_button").performClick()
        assertEquals("f1", deletedId)
    }

    @Test
    fun `sleep screen shows saved notes and requires confirmation before deleting`() {
        var deletedKey: String? = null
        val log = SleepLog(
            id = "2026-12-20",
            dateKey = "2026-12-20",
            bedtimeHour = 23L,
            bedtimeMinute = 15L,
            wakeHour = 7L,
            wakeMinute = 0L,
            durationMinutes = 465L,
            notes = "No screens after 10pm",
        )

        composeRule.setContent {
            ResetTheme {
                SleepScreen(
                    logs = listOf(log),
                    sleepGoalMinutes = 480,
                    onSaveSleep = { _, _, _, _, _ -> },
                    onDeleteSleep = { deletedKey = it },
                    onBack = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("sleep_list").performScrollToNode(hasText("No screens after 10pm"))
        composeRule.onNodeWithText("No screens after 10pm").assertIsDisplayed()
        composeRule.onNodeWithTag("sleep_list").performScrollToNode(hasTestTag("sleep_delete_2026-12-20"))
        composeRule.onNodeWithTag("sleep_delete_2026-12-20").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Cancel").performClick()
        assertNull(deletedKey)

        composeRule.onNodeWithTag("sleep_delete_2026-12-20").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_delete_sleep_button").performClick()
        assertEquals("2026-12-20", deletedKey)
    }

    @Test
    fun `classifySyncFailure maps firestore error codes accurately`() {
        val denied = FirebaseFirestoreException("denied", FirebaseFirestoreException.Code.PERMISSION_DENIED)
        val unauth = FirebaseFirestoreException("unauth", FirebaseFirestoreException.Code.UNAUTHENTICATED)
        val unavailable = FirebaseFirestoreException("offline", FirebaseFirestoreException.Code.UNAVAILABLE)
        val deadline = FirebaseFirestoreException("timeout", FirebaseFirestoreException.Code.DEADLINE_EXCEEDED)
        val internal = FirebaseFirestoreException("boom", FirebaseFirestoreException.Code.INTERNAL)

        assertEquals(SyncFailureKind.PERMISSION_DENIED, classifySyncFailure(denied))
        assertEquals(SyncFailureKind.AUTH_EXPIRED, classifySyncFailure(unauth))
        assertEquals(SyncFailureKind.NETWORK_OFFLINE, classifySyncFailure(unavailable))
        assertEquals(SyncFailureKind.NETWORK_OFFLINE, classifySyncFailure(deadline))
        assertEquals(SyncFailureKind.AUTH_EXPIRED, classifySyncFailure(IllegalStateException("Please sign in first.")))
        assertEquals(SyncFailureKind.UNKNOWN, classifySyncFailure(internal))
        assertEquals(SyncFailureKind.UNKNOWN, classifySyncFailure(RuntimeException("other")))
        assertEquals(SyncFailureKind.PERMISSION_DENIED, classifySyncFailure(RuntimeException("wrap", denied)))
    }
}

