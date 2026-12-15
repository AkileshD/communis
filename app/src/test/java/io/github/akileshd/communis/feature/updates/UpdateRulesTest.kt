package io.github.akileshd.communis.feature.updates

import io.github.akileshd.communis.core.network.update.ReleaseVersion
import io.github.akileshd.communis.feature.updates.domain.HomeSheet
import io.github.akileshd.communis.feature.updates.domain.HomeSheetInput
import io.github.akileshd.communis.feature.updates.domain.HomeSheets
import io.github.akileshd.communis.feature.updates.domain.UpdateSchedule
import io.github.akileshd.communis.feature.updates.domain.UpdateStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateScheduleTest {
    private val day = UpdateSchedule.INTERVAL_MILLIS
    private val now = 1_800_000_000_000L

    @Test fun offIsNeverDue() {
        assertFalse(UpdateSchedule.isDue(enabled = false, lastAttemptAtMillis = null, nowMillis = now))
        assertFalse(UpdateSchedule.isDue(enabled = false, lastAttemptAtMillis = now - 10 * day, nowMillis = now))
    }

    @Test fun neverCheckedIsDue() = assertTrue(UpdateSchedule.isDue(true, null, now))

    @Test fun atMostOnceIn24Hours() {
        assertFalse(UpdateSchedule.isDue(true, now - day + 1, now))
        assertTrue(UpdateSchedule.isDue(true, now - day, now))
        assertTrue(UpdateSchedule.isDue(true, now - 3 * day, now))
    }

    @Test fun aClockSetBackDoesNotSilenceTheCheck() = assertTrue(UpdateSchedule.isDue(true, now + day, now))
}

class HomeSheetsTest {
    private fun v(s: String) = requireNotNull(ReleaseVersion.parse(s))

    private val base = HomeSheetInput(
        installedCode = 10000,
        installed = ReleaseVersion(1, 0, 0),
        lastSeenCode = 10000,
        whatsNewAvailable = true,
        questionAnswered = true,
        hasEntries = true,
        launchCount = 5,
        latestKnown = null,
        dismissed = null,
        shownThisSession = false,
    )

    @Test fun nothingToShow() = assertNull(HomeSheets.pick(base))

    @Test fun whatsNewAfterAnUpdateOnly() {
        assertEquals(HomeSheet.WhatsNew, HomeSheets.pick(base.copy(installedCode = 10100, lastSeenCode = 10000)))
        // Fresh install: nothing stored yet, so nothing to show (the code is recorded instead).
        assertNull(HomeSheets.pick(base.copy(lastSeenCode = null)))
        // Empty text (debug builds) shows nothing.
        assertNull(HomeSheets.pick(base.copy(installedCode = 10100, whatsNewAvailable = false)))
        // A downgrade isn't an update.
        assertNull(HomeSheets.pick(base.copy(installedCode = 10000, lastSeenCode = 10100)))
    }

    @Test fun questionAfterTheFirstEntryOrOnTheSecondLaunch() {
        val fresh = base.copy(questionAnswered = false, hasEntries = false, launchCount = 1)
        assertNull(HomeSheets.pick(fresh))
        assertEquals(HomeSheet.Question, HomeSheets.pick(fresh.copy(hasEntries = true)))
        assertEquals(HomeSheet.Question, HomeSheets.pick(fresh.copy(launchCount = 2)))
        assertNull(HomeSheets.pick(fresh.copy(questionAnswered = true, launchCount = 2)))
    }

    @Test fun promptForANewerVersionNotDismissed() {
        assertEquals(HomeSheet.UpdatePrompt, HomeSheets.pick(base.copy(latestKnown = v("1.1.0"))))
        assertNull(HomeSheets.pick(base.copy(latestKnown = v("1.0.0"))))
        assertNull(HomeSheets.pick(base.copy(latestKnown = v("1.1.0"), dismissed = v("1.1.0"))))
        // Later on 1.1.0 doesn't hide 1.2.0.
        assertEquals(HomeSheet.UpdatePrompt, HomeSheets.pick(base.copy(latestKnown = v("1.2.0"), dismissed = v("1.1.0"))))
        // After updating to the known version, the prompt is gone.
        assertNull(HomeSheets.pick(base.copy(installed = v("1.1.0"), latestKnown = v("1.1.0"))))
        // An installed version that doesn't parse never prompts.
        assertNull(HomeSheets.pick(base.copy(installed = null, latestKnown = v("1.1.0"))))
    }

    @Test fun oneSheetPerSessionInOrder() {
        val all = base.copy(installedCode = 10100, questionAnswered = false, latestKnown = v("2.0.0"))
        assertEquals(HomeSheet.WhatsNew, HomeSheets.pick(all))
        assertEquals(HomeSheet.Question, HomeSheets.pick(all.copy(lastSeenCode = 10100)))
        assertEquals(HomeSheet.UpdatePrompt, HomeSheets.pick(all.copy(lastSeenCode = 10100, questionAnswered = true)))
        assertNull(HomeSheets.pick(all.copy(shownThisSession = true)))
    }
}

class UpdateStatusTest {
    private val installed = ReleaseVersion(1, 0, 0)

    @Test fun neverChecked() = assertEquals(UpdateStatus.NeverChecked, UpdateStatus.of(installed, null, null, null))

    @Test fun upToDate() = assertEquals(UpdateStatus.UpToDate, UpdateStatus.of(installed, null, 100L, 100L))

    @Test fun available() {
        assertEquals(UpdateStatus.Available(ReleaseVersion(1, 1, 0)), UpdateStatus.of(installed, ReleaseVersion(1, 1, 0), 100L, 100L))
        // A stored version that is now installed is no longer "available".
        assertEquals(UpdateStatus.UpToDate, UpdateStatus.of(ReleaseVersion(1, 1, 0), ReleaseVersion(1, 1, 0), 100L, 100L))
    }

    @Test fun lastCheckedWhenTheLatestAttemptFailed() =
        assertEquals(UpdateStatus.LastChecked(100L), UpdateStatus.of(installed, null, 200L, 100L))
}
