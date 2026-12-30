package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.timer.FocusTimerStore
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
class FocusTimerStoreTest {

    private lateinit var context: Context
    private var fakeElapsedMs = 10_000L
    private var fakeWallMs = 1_700_000_000_000L

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("reset_focus_timer", Context.MODE_PRIVATE).edit().clear().commit()
        fakeElapsedMs = 10_000L
        fakeWallMs = 1_700_000_000_000L
    }

    private fun newStore(scope: String = "user_a") = FocusTimerStore(
        context = context,
        scopeKey = scope,
        elapsedRealtimeProvider = { fakeElapsedMs },
        wallClockProvider = { fakeWallMs },
    )

    @Test
    fun `start pause resume accumulates monotonic elapsed time without drift`() {
        val store = newStore()
        store.start()

        // Advance monotonic clock by 65s, jump wall clock backwards to verify monotonic source wins
        fakeElapsedMs += 65_000L
        fakeWallMs -= 300_000L
        assertEquals(65, store.computeElapsedSeconds())

        val paused = store.pause()
        assertFalse(paused.running)
        assertEquals(65_000L, paused.accumulatedMs)

        // While paused, advancing clocks must not count time
        fakeElapsedMs += 120_000L
        fakeWallMs += 120_000L
        assertEquals(65, store.computeElapsedSeconds())

        // Resume and run another 55s -> 120s total
        store.start()
        fakeElapsedMs += 55_000L
        assertEquals(120, store.computeElapsedSeconds())
    }

    @Test
    fun `timer state persists across new store instance simulating process restart`() {
        val beforeRestart = newStore()
        beforeRestart.start()
        fakeElapsedMs += 180_000L
        fakeWallMs += 180_000L

        val afterRestart = newStore()
        val loaded = afterRestart.load()
        assertTrue(loaded.running)
        assertEquals(180, afterRestart.computeElapsedSeconds(loaded))
    }

    @Test
    fun `reboot fallback uses wall clock when elapsedRealtime resets below anchor`() {
        val store = newStore()
        store.start()

        // Simulate device reboot: monotonic clock resets to 5_000ms (< 10_000ms start anchor)
        fakeElapsedMs = 5_000L
        fakeWallMs += 90_000L
        assertEquals(90, store.computeElapsedSeconds())
    }

    @Test
    fun `timer caps recovered elapsed time at 12 hours`() {
        val store = newStore()
        store.start()
        fakeElapsedMs += FocusTimerStore.MAX_TIMER_MS + 3_600_000L
        assertEquals(FocusTimerStore.MAX_TIMER_MS, store.computeElapsedMs())
        assertEquals(12 * 3600, store.computeElapsedSeconds())
    }

    @Test
    fun `reset clears running and accumulated state`() {
        val store = newStore()
        store.start()
        fakeElapsedMs += 45_000L
        store.pause()

        val cleared = store.reset()
        assertFalse(cleared.running)
        assertEquals(0L, cleared.accumulatedMs)
        assertEquals(0, newStore().computeElapsedSeconds())
    }

    @Test
    fun `separate scope keys isolate user timer state`() {
        val alice = newStore("user_alice")
        val bob = newStore("user_bob")

        alice.start()
        fakeElapsedMs += 120_000L
        assertEquals(120, alice.computeElapsedSeconds())
        assertEquals(0, bob.computeElapsedSeconds())
    }

    @Test
    fun `double start does not overwrite active start anchor`() {
        val store = newStore()
        val first = store.start()
        fakeElapsedMs += 30_000L
        val second = store.start()
        assertEquals(first.startElapsedRealtimeMs, second.startElapsedRealtimeMs)
        assertEquals(30, store.computeElapsedSeconds())
    }
}
