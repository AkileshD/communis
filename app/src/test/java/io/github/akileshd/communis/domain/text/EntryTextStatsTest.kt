package io.github.akileshd.communis.domain.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EntryTextStatsTest {
    @Test
    fun wordCountCountsWordsNotPunctuation() {
        assertEquals(0, EntryText.wordCount(""))
        assertEquals(0, EntryText.wordCount("  \n — … "))
        assertEquals(5, EntryText.wordCount("Next time is next time."))
        assertEquals(4, EntryText.wordCount("Frieren,  episode 10\n\nwow"))
        assertEquals(3, EntryText.wordCount("Amélie l'été 2001"))
    }

    @Test
    fun wordCountOnPlainTextIgnoresMarkup() {
        assertEquals(4, EntryText.wordCount(PlainText.fromMarkdown("> **Now** is _now_.\n- yes")))
    }

    @Test
    fun highlightIsTheFirstQuoteBlock() {
        val body = "I watched it on the train.\n\n> Next time is next time.\n> Now is **now**.\n\nMore.\n\n> Second quote"
        assertEquals("Next time is next time. Now is now.", EntryText.highlight(body))
    }

    @Test
    fun noQuoteMeansNoHighlight() {
        assertNull(EntryText.highlight("Just text.\n- a list"))
        assertNull(EntryText.highlight(">   \n"))
    }

    @Test fun excerptDoesNotRepeatTheLineUsedAsTheTitle() {
        assertEquals("one\ntwo", EntryText.excerpt("T", " one\ntwo ", 100))
        assertEquals("two", EntryText.excerpt(null, "one\ntwo", 100))
        assertEquals("", EntryText.excerpt("  ", "only line", 100))
        val long = "word ".repeat(40).trim()
        assertEquals("a cut title still needs its line", long, EntryText.excerpt(null, long, 500))
        assertEquals("on", EntryText.excerpt("T", "one", 2))
    }
}
