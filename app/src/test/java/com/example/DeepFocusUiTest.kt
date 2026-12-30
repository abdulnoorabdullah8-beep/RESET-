package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.data.model.ActiveDeepFocusState
import com.example.data.model.CallerPolicy
import com.example.data.model.DeepFocusSessionRecord
import com.example.data.model.DeepFocusStatus
import com.example.data.model.InstalledAppInfo
import com.example.focus.FocusBlockContent
import com.example.ui.screens.DeepFocusScreen
import com.example.ui.state.DeepFocusUiState
import com.example.ui.theme.ResetTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DeepFocusUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `blocked app screen displays exact motivational copy countdown and emergency controls`() {
        var returned = false
        var calledEmergency = false
        var ended = false

        composeRule.setContent {
            ResetTheme {
                FocusBlockContent(
                    blockedAppLabel = "Instagram",
                    remainingSeconds = 24 * 60 + 35,
                    onReturnToReset = { returned = true },
                    onEmergencyCall = { calledEmergency = true },
                    onRequestEndSession = { ended = true },
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("You're in Deep Focus.").assertIsDisplayed()
        composeRule.onNodeWithText("Stay focused. Your goals are more important than this distraction.").assertIsDisplayed()
        composeRule.onNodeWithText("Time remaining: 24:35").assertIsDisplayed()

        composeRule.onNodeWithTag("block_return_reset_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("block_emergency_call_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("block_end_session_button").performScrollTo().performClick()

        assertTrue(returned)
        assertTrue(calledEmergency)
        assertTrue(ended)
    }

    @Test
    fun `deep focus idle screen handles duration preset app selection and accessibility disclosure`() {
        var selectedMinutes = 25
        var toggledPkg: String? = null
        var disclosureAccepted = false
        var started = false

        val fakeApps = listOf(
            InstalledAppInfo(packageName = "com.instagram.android", label = "Instagram"),
            InstalledAppInfo(packageName = "com.google.android.youtube", label = "YouTube"),
        )

        composeRule.setContent {
            ResetTheme {
                DeepFocusScreen(
                    uiState = DeepFocusUiState(
                        installedApps = fakeApps,
                        durationMinutes = 25,
                    ),
                    onRefreshStatus = {},
                    onSelectDuration = { selectedMinutes = it },
                    onTogglePackage = { toggledPkg = it },
                    onSetAllowPause = {},
                    onSetCallsOnlyEnabled = {},
                    onSetCallerPolicy = {},
                    onSetAllowRepeatCallers = {},
                    onSetAllowAlarms = {},
                    onSetEmergencyContact = {},
                    onAcceptAccessibilityDisclosure = { disclosureAccepted = it },
                    onStartNow = { started = true },
                    onSchedule = { _, _ -> },
                    onCancelScheduled = {},
                    onPause = {},
                    onResume = {},
                    onEndEarly = {},
                    onDeleteHistory = {},
                    onBack = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("duration_preset_45").performClick()
        assertEquals(45, selectedMinutes)

        composeRule.onNodeWithTag("deep_focus_start_button").performClick()
        assertTrue(started)

        // Open distracting app picker and toggle Instagram
        composeRule.onNodeWithTag("deep_focus_list").performScrollToNode(hasTestTag("select_blocked_apps_button"))
        composeRule.onNodeWithTag("select_blocked_apps_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app_row_com.instagram.android").performClick()
        assertEquals("com.instagram.android", toggledPkg)
        composeRule.onNodeWithTag("app_picker_done_button").performClick()
        composeRule.waitForIdle()

        // Review optional Accessibility disclosure and verify explicit consent
        composeRule.onNodeWithTag("deep_focus_list").performScrollToNode(hasTestTag("perm_accessibility_button"))
        composeRule.onNodeWithTag("perm_accessibility_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Optional Accessibility Monitor").assertIsDisplayed()
        composeRule.onNodeWithTag("accessibility_accept_button").performClick()
        assertTrue(disclosureAccepted)
    }

    @Test
    fun `deep focus active screen shows remaining time and confirms ending early`() {
        var ended = false
        var paused = false

        composeRule.setContent {
            ResetTheme {
                DeepFocusScreen(
                    uiState = DeepFocusUiState(
                        session = ActiveDeepFocusState(
                            sessionId = "s-active",
                            status = DeepFocusStatus.ACTIVE,
                            targetDurationMinutes = 30,
                            targetDurationMs = 30 * 60_000L,
                            remainingSeconds = 18 * 60 + 12,
                            progressFraction = 0.4f,
                            allowPause = true,
                            selectedPackages = setOf("com.instagram.android", "com.google.android.youtube"),
                            callsOnlyEnabled = true,
                            callsOnlyApplied = true,
                            callerPolicy = CallerPolicy.CONTACTS,
                        ),
                    ),
                    onRefreshStatus = {},
                    onSelectDuration = {},
                    onTogglePackage = {},
                    onSetAllowPause = {},
                    onSetCallsOnlyEnabled = {},
                    onSetCallerPolicy = {},
                    onSetAllowRepeatCallers = {},
                    onSetAllowAlarms = {},
                    onSetEmergencyContact = {},
                    onAcceptAccessibilityDisclosure = {},
                    onStartNow = {},
                    onSchedule = { _, _ -> },
                    onCancelScheduled = {},
                    onPause = { paused = true },
                    onResume = {},
                    onEndEarly = { ended = true },
                    onDeleteHistory = {},
                    onBack = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("18:12").assertIsDisplayed()
        composeRule.onNodeWithTag("deep_focus_pause_resume_button").performClick()
        assertTrue(paused)

        composeRule.onNodeWithTag("deep_focus_end_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("End Deep Focus early?").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_end_deep_focus_button").performClick()
        assertTrue(ended)
    }

    @Test
    fun `deep focus history item requires confirmation before deletion`() {
        var deletedId: String? = null
        val record = DeepFocusSessionRecord(
            id = "sess-99",
            sessionId = "sess-99",
            userId = "u1",
            dateKey = "2026-12-30",
            durationMinutes = 45L,
            targetDurationMinutes = 45L,
            selectedAppCount = 2L,
            selectedPackages = listOf("com.instagram.android", "com.google.android.youtube"),
            status = "COMPLETED",
            callsOnlyEnabled = true,
        )

        composeRule.setContent {
            ResetTheme {
                DeepFocusScreen(
                    uiState = DeepFocusUiState(history = listOf(record)),
                    onRefreshStatus = {},
                    onSelectDuration = {},
                    onTogglePackage = {},
                    onSetAllowPause = {},
                    onSetCallsOnlyEnabled = {},
                    onSetCallerPolicy = {},
                    onSetAllowRepeatCallers = {},
                    onSetAllowAlarms = {},
                    onSetEmergencyContact = {},
                    onAcceptAccessibilityDisclosure = {},
                    onStartNow = {},
                    onSchedule = { _, _ -> },
                    onCancelScheduled = {},
                    onPause = {},
                    onResume = {},
                    onEndEarly = {},
                    onDeleteHistory = { deletedId = it },
                    onBack = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("deep_focus_list").performScrollToNode(hasTestTag("deep_focus_delete_sess-99"))
        composeRule.onNodeWithTag("deep_focus_delete_sess-99").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Cancel").performClick()
        assertNull(deletedId)

        composeRule.onNodeWithTag("deep_focus_delete_sess-99").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_delete_deep_focus_button").performClick()
        assertEquals("sess-99", deletedId)
    }
}
