package io.github.akileshd.communis.domain.text

import org.junit.Assert.assertEquals
import org.junit.Test

class PlainTextTest {
    @Test fun keepsPlainText() = assertEquals("just words, 5 * 3 = 15", PlainText.fromMarkdown("just words, 5 * 3 = 15"))

    @Test fun stripsBold() = assertEquals("a bold move", PlainText.fromMarkdown("a **bold** move"))

    @Test fun stripsUnderscoreBold() = assertEquals("a bold move", PlainText.fromMarkdown("a __bold__ move"))

    @Test fun stripsItalic() = assertEquals("so quiet here", PlainText.fromMarkdown("so *quiet* _here_"))

    @Test fun keepsUnderscoresInsideWords() = assertEquals("snake_case_name", PlainText.fromMarkdown("snake_case_name"))

    @Test fun stripsQuotePrefix() = assertEquals("to be\nor not", PlainText.fromMarkdown("> to be\n>> or not"))

    @Test fun stripsListMarkers() = assertEquals("one\ntwo\nthree", PlainText.fromMarkdown("- one\n* two\n  + three"))

    @Test fun stripsCombined() = assertEquals("the end was good", PlainText.fromMarkdown("> - the **end** was *good*"))

    @Test fun keepsUnicode() = assertEquals("Amélie, 千と千尋", PlainText.fromMarkdown("**Amélie**, _千と千尋_"))

    @Test fun emptyStaysEmpty() = assertEquals("", PlainText.fromMarkdown(""))

    /** Search excerpts use U+0002/U+0003 as match markers; stored plain text must never contain them. */
    @Test fun stripsExcerptMarkerCharacters() =
        assertEquals("Frieren, episode 10\nbold", PlainText.fromMarkdown("Frie\u0002ren, epi\u0003sode 10\n**bo\u0003ld**"))
}
