package io.github.akileshd.communis.feature.lock

import io.github.akileshd.communis.core.datastore.LockAfter
import io.github.akileshd.communis.feature.lock.domain.LockMemory
import io.github.akileshd.communis.feature.lock.domain.LockRules
import io.github.akileshd.communis.feature.lock.domain.LockSetting
import io.github.akileshd.communis.feature.lock.domain.LockView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The lock's state machine (DECISIONS.md #184, #191). Times are elapsedRealtime millis. */
class LockRulesTest {
    private fun on(after: LockAfter = LockAfter.IMMEDIATELY) = LockSetting.Known(enabled = true, lockAfter = after)
    private val off = LockSetting.Known(enabled = false, lockAfter = LockAfter.IMMEDIATELY)
    private val unlocked = LockMemory(locked = false)

    private fun LockMemory.view(setting: LockSetting) = LockRules.view(setting, this)

    /** Leave at [leftAt], come back at [backAt]. */
    private fun LockMemory.away(setting: LockSetting, leftAt: Long, backAt: Long, config: Boolean = false) =
        LockRules.onStart(LockRules.onStop(this, setting, leftAt, config), setting, backAt)

    @Test fun aColdStartIsLockedWhenTheLockIsOn() {
        val cold = LockRules.settingRead(LockMemory(), on())
        assertEquals(LockView.Locked, cold.view(on()))
    }

    @Test fun aColdStartIsOpenWhenTheLockIsOff() {
        val cold = LockRules.settingRead(LockMemory(), off)
        assertEquals(LockView.Unlocked, cold.view(off))
        assertFalse("turning the lock on later doesn't lock straight away", cold.locked)
        assertEquals(LockView.Unlocked, cold.view(on()))
    }

    @Test fun whileTheSettingIsReadNothingShows() {
        assertEquals(LockView.Opening, LockMemory().view(LockSetting.Loading))
        assertEquals(LockView.Opening, unlocked.view(LockSetting.Loading))
    }

    @Test fun aReadErrorIsNeverLockOff() {
        assertEquals(LockView.ReadError, unlocked.view(LockSetting.ReadError))
        assertTrue(LockRules.onStop(unlocked, LockSetting.ReadError, 0, false).locked)
    }

    @Test fun immediatelyLocksAtStopSoNoFrameOfTheJournalShowsOnReturn() {
        val stopped = LockRules.onStop(unlocked, on(), 1_000, changingConfigurations = false)
        assertTrue(stopped.locked)
        assertEquals(LockView.Locked, stopped.view(on()))
        assertEquals(LockView.Locked, LockRules.onStart(stopped, on(), 1_001).view(on()))
    }

    @Test fun oneMinuteLocksOnlyAfterAMinuteAway() {
        val setting = on(LockAfter.ONE_MINUTE)
        val stopped = LockRules.onStop(unlocked, setting, 0, false)
        assertFalse("not at stop", stopped.locked)
        assertFalse(unlocked.away(setting, 0, 59_999).locked)
        assertTrue(unlocked.away(setting, 0, 60_000).locked)
    }

    @Test fun fiveMinutesLocksOnlyAfterFiveMinutesAway() {
        val setting = on(LockAfter.FIVE_MINUTES)
        assertFalse(unlocked.away(setting, 10_000, 309_999).locked)
        assertTrue(unlocked.away(setting, 10_000, 310_000).locked)
    }

    @Test fun rotationAndDarkModeArentLeaving() {
        val stopped = LockRules.onStop(unlocked, on(), 0, changingConfigurations = true)
        assertEquals(unlocked, stopped)
        assertFalse(unlocked.away(on(), 0, 10_000_000, config = true).locked)
    }

    @Test fun aScreenWeOpenedIsntLeavingForUpToFiveMinutes() {
        val opened = LockRules.ownScreenOpening(unlocked, 1_000)
        val stopped = LockRules.onStop(opened, on(), 1_200, false)
        assertFalse("Immediately doesn't lock for our own picker", stopped.locked)
        assertFalse(LockRules.onStart(stopped, on(), 1_200 + 299_999).locked)
        val longer = LockRules.onStop(LockRules.ownScreenOpening(unlocked, 0), on(), 100, false)
        assertTrue("past 5 minutes it locks", LockRules.onStart(longer, on(), 100 + LockRules.OWN_SCREEN_LIMIT_MS).locked)
    }

    @Test fun anOwnScreenOverridesAShorterLockAfter() {
        val setting = on(LockAfter.ONE_MINUTE)
        val stopped = LockRules.onStop(LockRules.ownScreenOpening(unlocked, 0), setting, 10, false)
        assertFalse(LockRules.onStart(stopped, setting, 10 + 200_000).locked)
    }

    @Test fun aResultBeforeStartKeepsTheMarkUntilStart() {
        val stopped = LockRules.onStop(LockRules.ownScreenOpening(unlocked, 0), on(), 10, false)
        val result = LockRules.ownScreenClosed(stopped)
        assertFalse(LockRules.onStart(result, on(), 30_000).locked)
    }

    @Test fun aClosedOrStaleMarkDoesntExcuseALaterLeave() {
        // A dialog-like screen that never stopped us: its result drops the mark at once.
        val closed = LockRules.ownScreenClosed(LockRules.ownScreenOpening(unlocked, 0))
        assertTrue(LockRules.onStop(closed, on(), 5, false).locked)
        // A mark left behind (no result) is ignored when the stop comes much later.
        val stale = LockRules.ownScreenOpening(unlocked, 0)
        assertTrue(LockRules.onStop(stale, on(), LockRules.OWN_SCREEN_ARM_MS + 1, false).locked)
    }

    @Test fun startClearsTheMarks() {
        val stopped = LockRules.onStop(LockRules.ownScreenOpening(unlocked, 0), on(), 10, false)
        val back = LockRules.onStart(stopped, on(), 20)
        assertEquals(null, back.leftAt)
        assertEquals(null, back.ownScreenSince)
    }

    @Test fun findOnTheWebCountsAsLeaving() {
        // Not marked as our own screen: it is open-ended browsing.
        assertTrue(LockRules.onStop(unlocked, on(), 0, false).locked)
    }

    @Test fun theLockOffNeverLocks() {
        assertFalse(LockRules.onStop(unlocked, off, 0, false).locked)
        assertFalse(unlocked.away(off, 0, 100_000_000).locked)
    }

    @Test fun unlockOpensUntilTheNextLeave() {
        val locked = LockRules.onStop(unlocked, on(), 0, false)
        val open = LockRules.unlocked(LockRules.onStart(locked, on(), 10))
        assertEquals(LockView.Unlocked, open.view(on()))
        assertTrue(LockRules.onStop(open, on(), 20, false).locked)
    }

    @Test fun thePromptIsAskedForOncePerArrival() {
        val cold = LockRules.settingRead(LockMemory(), on())
        val first = cold.promptRequest
        // Our own prompt's credential screen: coming back after a cancel doesn't ask again.
        val prompt = LockRules.onStop(LockRules.ownScreenOpening(cold, 0), on(), 50, false)
        val cancelled = LockRules.onStart(LockRules.ownScreenClosed(prompt), on(), 5_000)
        assertEquals(first, cancelled.promptRequest)
        // Really leaving while locked asks again on return.
        val left = cancelled.away(on(), 10_000, 20_000)
        assertNotEquals(first, left.promptRequest)
        // A lock that comes down asks.
        val later = LockRules.unlocked(left).away(on(LockAfter.ONE_MINUTE), 0, 60_000)
        assertNotEquals(left.promptRequest, later.promptRequest)
    }

    @Test fun aClockGoingBackwardsNeverUnlocks() {
        val setting = on(LockAfter.ONE_MINUTE)
        val locked = LockRules.onStart(LockRules.onStop(unlocked, setting, 100_000, false), setting, 50_000)
        assertFalse("negative time away counts as zero", locked.locked)
        val already = LockRules.onStart(LockRules.onStop(LockMemory(locked = true), setting, 100_000, false), setting, 50_000)
        assertTrue("never unlocks by itself", already.locked)
    }
}
