package io.github.akileshd.communis.feature.voice

import io.github.akileshd.communis.feature.voice.domain.MicAccess
import io.github.akileshd.communis.feature.voice.domain.MicAction
import io.github.akileshd.communis.feature.voice.domain.VoiceTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mic permission flow (DECISIONS.md #122) and the clock text. */
class MicAccessTest {
    @Test fun offHidesTheMicWhateverThePermission() {
        assertEquals(MicAction.Hidden, MicAccess.onTap(enabled = false, granted = true, askedBefore = true))
        assertEquals(MicAction.Hidden, MicAccess.onTap(enabled = false, granted = false, askedBefore = false))
    }

    @Test fun grantedRecords() {
        assertEquals(MicAction.Record, MicAccess.onTap(enabled = true, granted = true, askedBefore = false))
        assertEquals(MicAction.Record, MicAccess.onTap(enabled = true, granted = true, askedBefore = true))
    }

    @Test fun asksOnlyTheFirstTime() {
        assertEquals(MicAction.Ask, MicAccess.onTap(enabled = true, granted = false, askedBefore = false))
        assertEquals(MicAction.ShowDenied, MicAccess.onTap(enabled = true, granted = false, askedBefore = true))
    }

    @Test fun promptResult() {
        assertEquals(MicAction.Record, MicAccess.afterPrompt(true))
        assertEquals(MicAction.ShowDenied, MicAccess.afterPrompt(false))
    }

    @Test fun revokeOnlyWhenTurnedOffOnApi33Plus() {
        assertTrue(MicAccess.shouldRevoke(enabledBefore = true, enabledAfter = false, sdkInt = 33))
        assertTrue(MicAccess.shouldRevoke(enabledBefore = true, enabledAfter = false, sdkInt = 37))
        assertFalse(MicAccess.shouldRevoke(enabledBefore = true, enabledAfter = false, sdkInt = 32))
        assertFalse(MicAccess.shouldRevoke(enabledBefore = false, enabledAfter = false, sdkInt = 37))
        assertFalse(MicAccess.shouldRevoke(enabledBefore = false, enabledAfter = true, sdkInt = 37))
    }

    @Test fun clockText() {
        assertEquals("0:00", VoiceTime.format(-5))
        assertEquals("0:42", VoiceTime.format(42_999))
        assertEquals("4:59", VoiceTime.format(299_000))
        assertEquals("1:02:03", VoiceTime.format(3_723_000))
        assertEquals(2 to 14, VoiceTime.minutesSeconds(134_500))
    }
}
