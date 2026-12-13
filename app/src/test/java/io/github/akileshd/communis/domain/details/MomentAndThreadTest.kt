package io.github.akileshd.communis.domain.details

import io.github.akileshd.communis.domain.details.MomentTime.Parsed
import io.github.akileshd.communis.domain.details.ThreadRules.LinkResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import io.github.akileshd.communis.domain.text.EntryText
import io.github.akileshd.communis.domain.text.PlainText
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MomentTimeTest {
    @Test fun acceptsShortAndLongForms() {
        assertEquals(Parsed.Valid(760), MomentTime.parse("12:40"))
        assertEquals(Parsed.Valid(4360), MomentTime.parse("72:40"))
        assertEquals(Parsed.Valid(4360), MomentTime.parse("1:12:40"))
        assertEquals(Parsed.Valid(0), MomentTime.parse("0:00"))
        assertEquals(Parsed.Valid(5), MomentTime.parse(" 0:05 "))
        assertEquals(Parsed.Valid(3600), MomentTime.parse("01:00:00"))
    }

    @Test fun boundaries() {
        assertEquals(Parsed.Valid(MomentTime.MAX_SECONDS), MomentTime.parse("99:59:59"))
        assertEquals(Parsed.Valid(MomentTime.MAX_SECONDS), MomentTime.parse("5999:59"))
        assertEquals(Parsed.Invalid, MomentTime.parse("100:00:00"))
        assertEquals(Parsed.Invalid, MomentTime.parse("6000:00"))
        assertEquals(Parsed.Valid(59), MomentTime.parse("0:59"))
        assertEquals(Parsed.Invalid, MomentTime.parse("0:60"))
        assertEquals(Parsed.Invalid, MomentTime.parse("1:60:00"))
        assertEquals(Parsed.Invalid, MomentTime.parse("1:00:60"))
    }

    @Test fun rejectsEverythingElse() {
        listOf("-1:00", "1:-5", "12", "12:4", "12:400", "1:2:03", "a:00", "1:0a", "1h12m", "1:12:40:00", ":40", "12:", "１２:４０", "1.5:00", "+1:00")
            .forEach { assertEquals(it, Parsed.Invalid, MomentTime.parse(it)) }
        assertEquals(Parsed.Empty, MomentTime.parse("   "))
    }

    @Test fun formatsMinutesUnderAnHourElseHours() {
        assertEquals("12:40", MomentTime.format(760))
        assertEquals("0:05", MomentTime.format(5))
        assertEquals("1:12:40", MomentTime.format(4360))
        assertEquals("99:59:59", MomentTime.format(MomentTime.MAX_SECONDS))
        assertEquals("0:00", MomentTime.format(-3))
        // Every format parses back to itself.
        listOf(0, 59, 60, 3599, 3600, 4360, MomentTime.MAX_SECONDS).forEach {
            assertEquals(Parsed.Valid(it), MomentTime.parse(MomentTime.format(it)))
        }
    }

    @Test fun noteIsOneLineAndAtMost80() {
        assertEquals("the bell", MomentTime.cleanNote("  the\nbell "))
        assertNull(MomentTime.cleanNote("  "))
        assertNull(MomentTime.cleanNote(null))
        assertEquals(80, MomentTime.cleanNote("x".repeat(200))!!.length)
    }
}

class ThreadRulesTest {
    private var n = 0
    private val newId = { "t${++n}" }

    @Test fun linkingTwoSinglesMakesANewThread() {
        val r = ThreadRules.link(mapOf("a" to null, "b" to null), "a", "b", newId)
        assertEquals(LinkResult.Changes(mapOf("a" to "t1", "b" to "t1")), r)
    }

    @Test fun linkingIntoAThreadTakesTheTargetsThread() {
        val current = mapOf("a" to null, "b" to "T", "c" to "T")
        assertEquals(LinkResult.Changes(mapOf("a" to "T")), ThreadRules.link(current, "a", "b", newId))
    }

    @Test fun linkingAThreadMemberToASingleKeepsTheMembersThread() {
        val current = mapOf("a" to "T", "c" to "T", "b" to null)
        assertEquals(LinkResult.Changes(mapOf("b" to "T")), ThreadRules.link(current, "a", "b", newId))
    }

    @Test fun twoThreadsMergeIntoTheTargets() {
        val current = mapOf("a" to "A", "a2" to "A", "b" to "B", "b2" to "B")
        assertEquals(LinkResult.Changes(mapOf("a" to "B", "a2" to "B")), ThreadRules.link(current, "a", "b", newId))
    }

    @Test fun alreadyTogetherChangesNothing() {
        assertEquals(LinkResult.Changes(emptyMap()), ThreadRules.link(mapOf("a" to "T", "b" to "T"), "a", "b", newId))
    }

    @Test fun linkToSelfIsRefused() {
        assertEquals(LinkResult.SelfLink, ThreadRules.link(mapOf("a" to null), "a", "a", newId))
    }

    @Test fun unlinkTakesOnlyThatEntryOut() {
        val current = mapOf("a" to "T", "b" to "T", "c" to "T")
        assertEquals(mapOf("a" to null), ThreadRules.unlink(current, "a"))
    }

    @Test fun unlinkLeavingOneClearsTheThread() {
        assertEquals(mapOf("a" to null, "b" to null), ThreadRules.unlink(mapOf("a" to "T", "b" to "T"), "a"))
        assertEquals(emptyMap<String, String?>(), ThreadRules.unlink(mapOf("a" to null), "a"))
    }

    @Test fun deleteLeavingOneClearsTheOtherOnly() {
        assertEquals(mapOf("b" to null), ThreadRules.remove(mapOf("a" to "T", "b" to "T"), "a"))
        assertEquals(emptyMap<String, String?>(), ThreadRules.remove(mapOf("a" to "T", "b" to "T", "c" to "T"), "a"))
        assertEquals(emptyMap<String, String?>(), ThreadRules.remove(mapOf("a" to null), "a"))
    }
}

class DetailsSummaryTest {
    private val words = object : DetailsSummary.Words {
        override fun stamps(count: Int) = if (count == 1) "1 stamp" else "$count stamps"
        override fun experience(experience: Experience) = if (experience == Experience.FIRST) "First time" else "Again"
        override val unfinished = "Unfinished"
        override val linked = "Linked"
        override val comfortPile = "Comfort pile"
        override val separator = " · "
    }

    private fun text(d: EntryDetails, linked: Boolean = false, comfort: Boolean = false) =
        DetailsSummary.text(DetailsSummary.parts(d, linked, comfort), words)

    @Test fun nothingSetIsEmpty() = assertEquals("", text(EntryDetails.EMPTY))

    @Test fun ownerExample() {
        val d = EntryDetails(listOf(Stamp.Fixed(FixedStamp.CRIED), Stamp.Custom("cozy")), Experience.AGAIN, moment = FavouriteMoment(4360))
        assertEquals("2 stamps · Again · 1:12:40", text(d))
    }

    @Test fun everythingInRowOrder() {
        val d = EntryDetails(listOf(Stamp.Custom("x")), Experience.FIRST, unfinished = true, moment = FavouriteMoment(760, "bell"))
        assertEquals("1 stamp · First time · Unfinished · 12:40 · Linked · Comfort pile", text(d, linked = true, comfort = true))
    }

    @Test fun indexTextHasStampWordsAndNoteOnly() {
        val d = EntryDetails(listOf(Stamp.Fixed(FixedStamp.STAYED), Stamp.Custom("cozy")), Experience.AGAIN, true, FavouriteMoment(10, "the bell"))
        assertEquals("Stayed with me\ncozy\nthe bell", d.indexText)
        assertNull(EntryDetails(experience = Experience.AGAIN, unfinished = true, moment = FavouriteMoment(10)).indexText)
    }

    /** #174: the marks are searchable, but the word count (and every bodyPlain use) never sees them. */
    @Test fun detailsAreIndexedApartFromTheWordCount() {
        val body = "Toilets and trees. A cassette of Lou Reed."
        val plain = PlainText.fromMarkdown(body)
        val details = EntryDetails(listOf(Stamp.Fixed(FixedStamp.CRIED), Stamp.Custom("slow mornings")), moment = FavouriteMoment(760, "the funicular scene"))
        val words = EntryText.wordCount(plain)
        assertEquals(8, words)
        val index = requireNotNull(details.indexText)
        assertTrue("cried" in index.lowercase() && "funicular" in index)
        assertFalse("Cried" in plain || "funicular" in plain)
        // The same body with no marks counts the same.
        assertEquals(words, EntryText.wordCount(PlainText.fromMarkdown(body)))
    }
}
