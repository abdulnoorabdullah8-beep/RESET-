package com.example

import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.ActiveDeepFocusState
import com.example.data.model.CallerPolicy
import com.example.data.model.DeepFocusStatus
import com.example.data.model.DeepFocusTimeUtils
import com.example.data.model.DndSnapshot
import com.example.data.model.PendingDeepFocusSyncRecord
import com.example.data.model.SafetyPackageFilter
import com.example.focus.DeepFocusDndManager
import com.example.focus.DeepFocusStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DeepFocusLogicTest {

    private lateinit var context: Context
    private var fakeElapsedMs = 50_000L
    private var fakeWallMs = 1_750_000_000_000L

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(DeepFocusStore.PREFS_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()
        fakeElapsedMs = 50_000L
        fakeWallMs = 1_750_000_000_000L
    }

    private fun newStore() = DeepFocusStore(
        context = context,
        elapsedRealtimeProvider = { fakeElapsedMs },
        wallClockProvider = { fakeWallMs },
    )

    @Test
    fun `safety filter blocks essential system dialer emergency and self packages`() {
        val selfPkg = "com.aistudio.reset.kpvrmq"
        assertTrue(SafetyPackageFilter.isProtected(selfPkg, selfPkg))
        assertTrue(SafetyPackageFilter.isProtected("com.android.settings", selfPkg))
        assertTrue(SafetyPackageFilter.isProtected("com.android.systemui", selfPkg))
        assertTrue(SafetyPackageFilter.isProtected("com.google.android.dialer", selfPkg))
        assertTrue(SafetyPackageFilter.isProtected("com.android.phone", selfPkg))
        assertTrue(SafetyPackageFilter.isProtected("com.android.emergency", selfPkg))
        assertTrue(SafetyPackageFilter.isProtected("com.google.android.apps.safetyhub", selfPkg))
        assertTrue(SafetyPackageFilter.isProtected("com.custom.launcher", selfPkg, setOf("com.custom.launcher")))

        // Ordinary distracting apps remain selectable
        assertFalse(SafetyPackageFilter.isProtected("com.instagram.android", selfPkg))
        assertFalse(SafetyPackageFilter.isProtected("com.google.android.youtube", selfPkg))
        assertFalse(SafetyPackageFilter.isProtected("com.snapchat.android", selfPkg))
        assertFalse(SafetyPackageFilter.isProtected("com.supercell.clashroyale", selfPkg))
    }

    @Test
    fun `monotonic timer calculation resists backward wall clock jump and supports reboot fallback`() {
        val active = ActiveDeepFocusState(
            sessionId = "s-1",
            status = DeepFocusStatus.ACTIVE,
            targetDurationMinutes = 25,
            targetDurationMs = 25 * 60_000L,
            accumulatedMs = 0L,
            startWallMs = fakeWallMs,
            endWallMs = fakeWallMs + 25 * 60_000L,
            startElapsedRealtimeMs = fakeElapsedMs,
        )

        // Advance monotonic by 2 minutes, shift wall clock back 10 minutes
        val remaining = DeepFocusTimeUtils.computeRemainingSeconds(
            active,
            nowElapsedMs = fakeElapsedMs + 120_000L,
            nowWallMs = fakeWallMs - 600_000L,
        )
        assertEquals(23 * 60, remaining)
        assertFalse(DeepFocusTimeUtils.isExpired(active, fakeElapsedMs + 120_000L, fakeWallMs))

        // Simulate reboot: elapsedRealtime < startElapsedRealtime -> falls back to wall clock
        val afterRebootRemaining = DeepFocusTimeUtils.computeRemainingSeconds(
            active,
            nowElapsedMs = 5_000L,
            nowWallMs = fakeWallMs + 10 * 60_000L,
        )
        assertEquals(15 * 60, afterRebootRemaining)

        // Verify expiry when full duration elapsed
        assertTrue(DeepFocusTimeUtils.isExpired(active, fakeElapsedMs + 25 * 60_000L, fakeWallMs))
        assertEquals(0, DeepFocusTimeUtils.computeRemainingSeconds(active, fakeElapsedMs + 26 * 60_000L, fakeWallMs))
    }

    @Test
    fun `store persists active session selected apps disclosure consent and pending sync without duplicates`() {
        val store = newStore()
        store.setSelectedPackages(setOf("com.instagram.android", "com.google.android.youtube"))
        store.setAcceptedAccessibilityDisclosure(true)
        store.setEmergencyContactNumber("+1 (555) 123-4567 abc")
        store.setCallsOnlyEnabled(true)
        store.setCallerPolicy(CallerPolicy.FAVORITES)

        val active = ActiveDeepFocusState(
            sessionId = "sess-123",
            status = DeepFocusStatus.ACTIVE,
            targetDurationMinutes = 45,
            targetDurationMs = 45 * 60_000L,
            accumulatedMs = 60_000L,
            startWallMs = fakeWallMs,
            endWallMs = fakeWallMs + 44 * 60_000L,
            startElapsedRealtimeMs = fakeElapsedMs,
            selectedPackages = setOf("com.instagram.android"),
            callsOnlyEnabled = true,
            callsOnlyApplied = true,
            callerPolicy = CallerPolicy.FAVORITES,
            dndSnapshot = DndSnapshot(captured = true, previousFilter = NotificationManager.INTERRUPTION_FILTER_ALL),
        )
        store.saveActiveState(active)

        // Queue same session twice — must deduplicate by sessionId
        val pending = PendingDeepFocusSyncRecord(
            sessionId = "sess-123",
            userId = "uid_alice",
            dateKey = "2026-12-30",
            startWallMs = fakeWallMs,
            endWallMs = fakeWallMs + 45 * 60_000L,
            durationMinutes = 45,
            targetDurationMinutes = 45,
            selectedPackages = listOf("com.instagram.android"),
            status = DeepFocusStatus.COMPLETED.name,
            callsOnlyEnabled = true,
        )
        store.enqueuePendingSync(pending)
        store.enqueuePendingSync(pending)

        // Simulate process restart with new DeepFocusStore instance
        val restarted = newStore()
        assertEquals(setOf("com.instagram.android", "com.google.android.youtube"), restarted.getSelectedPackages())
        assertTrue(restarted.hasAcceptedAccessibilityDisclosure())
        assertEquals("+1 (555) 123-4567", restarted.getEmergencyContactNumber())
        assertTrue(restarted.getCallsOnlyEnabled())
        assertEquals(CallerPolicy.FAVORITES, restarted.getCallerPolicy())

        val loaded = restarted.loadActiveState()
        assertEquals("sess-123", loaded.sessionId)
        assertEquals(DeepFocusStatus.ACTIVE, loaded.status)
        assertTrue(loaded.dndSnapshot.captured)
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALL, loaded.dndSnapshot.previousFilter)

        assertEquals(1, restarted.loadPendingSyncRecords().size)
        restarted.removePendingSync("sess-123")
        assertTrue(restarted.loadPendingSyncRecords().isEmpty())
    }

    @Test
    fun `dnd policy mapping covers everyone contacts favorites repeat callers and alarms`() {
        assertEquals(
            NotificationManager.Policy.PRIORITY_SENDERS_ANY,
            DeepFocusDndManager.mapCallerPolicyToSenders(CallerPolicy.EVERYONE),
        )
        assertEquals(
            NotificationManager.Policy.PRIORITY_SENDERS_CONTACTS,
            DeepFocusDndManager.mapCallerPolicyToSenders(CallerPolicy.CONTACTS),
        )
        assertEquals(
            NotificationManager.Policy.PRIORITY_SENDERS_STARRED,
            DeepFocusDndManager.mapCallerPolicyToSenders(CallerPolicy.FAVORITES),
        )

        val allEnabled = DeepFocusDndManager.buildPriorityCategories(allowRepeatCallers = true, allowAlarms = true)
        assertTrue((allEnabled and NotificationManager.Policy.PRIORITY_CATEGORY_CALLS) != 0)
        assertTrue((allEnabled and NotificationManager.Policy.PRIORITY_CATEGORY_REPEAT_CALLERS) != 0)
        assertTrue((allEnabled and NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS) != 0)

        val callsOnly = DeepFocusDndManager.buildPriorityCategories(allowRepeatCallers = false, allowAlarms = false)
        assertTrue((callsOnly and NotificationManager.Policy.PRIORITY_CATEGORY_CALLS) != 0)
        assertFalse((callsOnly and NotificationManager.Policy.PRIORITY_CATEGORY_REPEAT_CALLERS) != 0)
        assertFalse((callsOnly and NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS) != 0)
    }

    @Test
    fun `dnd manager refuses to apply without notification policy access`() {
        val dnd = DeepFocusDndManager(context)
        val result = dnd.applyCallsOnly(
            callerPolicy = CallerPolicy.CONTACTS,
            allowRepeatCallers = true,
            allowAlarms = true,
        )
        assertFalse(result.applied)
        assertFalse(result.snapshot.captured)
        assertTrue(result.note?.contains("not granted", ignoreCase = true) == true)
    }

    @Test
    fun `clearSessionKeepingPreferences retains user app list and caller policy`() {
        val store = newStore()
        store.setSelectedPackages(setOf("com.instagram.android"))
        store.setPreferredDurationMinutes(60)
        store.setCallerPolicy(CallerPolicy.EVERYONE)
        store.saveActiveState(
            ActiveDeepFocusState(
                sessionId = "temp",
                status = DeepFocusStatus.ACTIVE,
                targetDurationMinutes = 60,
                targetDurationMs = 60 * 60_000L,
            )
        )

        store.clearSessionKeepingPreferences()
        val idle = store.loadActiveState()
        assertEquals(DeepFocusStatus.IDLE, idle.status)
        assertEquals(60, idle.targetDurationMinutes)
        assertEquals(setOf("com.instagram.android"), idle.selectedPackages)
        assertEquals(CallerPolicy.EVERYONE, idle.callerPolicy)
    }
}
