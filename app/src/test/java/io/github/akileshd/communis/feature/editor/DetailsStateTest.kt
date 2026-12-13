package io.github.akileshd.communis.feature.editor

import io.github.akileshd.communis.domain.details.FavouriteMoment
import io.github.akileshd.communis.domain.details.FixedStamp
import io.github.akileshd.communis.domain.details.Stamp
import io.github.akileshd.communis.feature.editor.details.DetailsUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Details row's pure edits (#166–#177). */
class DetailsStateTest {
    @Test fun momentErrorWaitsForTheFieldToBeLeftUnlessALetterIsTyped() {
        val partial = DetailsUi().withMomentText("1:1")
        assertTrue(partial.momentInvalid)
        assertFalse(partial.momentErrorVisible(timeFocused = true))
        assertTrue(partial.momentErrorVisible(timeFocused = false))
        val letter = DetailsUi().withMomentText("12:4x")
        assertTrue(letter.momentErrorVisible(timeFocused = true))
        assertFalse(DetailsUi().withMomentText("1:12:40").momentErrorVisible(timeFocused = false))
        assertFalse(DetailsUi().momentErrorVisible(timeFocused = false))
    }

    @Test fun theNoteIsKeptOnlyWithATime() {
        val noted = DetailsUi().withMomentNote("the bell")
        assertNull(noted.details.moment)
        assertFalse(noted.canNote)
        val timed = noted.withMomentText("72:40")
        assertEquals(FavouriteMoment(4360, "the bell"), timed.details.moment)
        assertTrue(timed.canNote)
    }

    @Test fun anOwnWordMatchingAFixedStampBecomesIt() {
        val d = DetailsUi().withOwnWord("  cried ").addOwnWord()
        assertEquals(listOf(Stamp.Fixed(FixedStamp.CRIED)), d.details.stamps)
        assertEquals("", d.ownWord)
    }

    @Test fun ownWordsPastTheLimitCantBeTyped() {
        val d = DetailsUi().withOwnWord("a".repeat(24))
        assertEquals(24, d.ownWord.length)
        assertEquals(d, d.withOwnWord("a".repeat(25)))
    }

    @Test fun suggestionsLeaveOutWordsOnTheEntryAndFixedWords() {
        val d = DetailsUi().withOwnWords(listOf("cozy", "Cried", "rain")).addSuggestion("cozy")
        assertEquals(listOf("rain"), d.suggestions)
    }
}
