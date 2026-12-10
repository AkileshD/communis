package io.github.akileshd.communis.domain.model

import io.github.akileshd.communis.domain.model.SearchExcerpt.Segment
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchExcerptTest {
    private val s = SearchExcerpt.MATCH_START
    private val e = SearchExcerpt.MATCH_END

    @Test fun plainTextIsOneSegment() = assertEquals(listOf(Segment("no matches here", false)), SearchExcerpt.parse("no matches here"))

    @Test fun emptyIsEmpty() = assertEquals(emptyList<Segment>(), SearchExcerpt.parse(""))

    @Test fun markedTermsBecomeMatchedSegments() = assertEquals(
        listOf(Segment("…the ", false), Segment("Frieren", true), Segment(" episode ", false), Segment("10", true), Segment("…", false)),
        SearchExcerpt.parse("…the ${s}Frieren$e episode ${s}10$e…"),
    )

    @Test fun matchAtStartAndEnd() = assertEquals(
        listOf(Segment("Amélie", true), Segment(" and ", false), Segment("Perfect", true)),
        SearchExcerpt.parse("${s}Amélie$e and ${s}Perfect$e"),
    )

    @Test fun adjacentMatchesMerge() =
        assertEquals(listOf(Segment("ab", true)), SearchExcerpt.parse("${s}a$e${s}b$e"))

    @Test fun strayEndMarkerIsDropped() =
        assertEquals(listOf(Segment("ab", false)), SearchExcerpt.parse("a${e}b"))

    @Test fun unclosedStartMarksTheRest() =
        assertEquals(listOf(Segment("a", false), Segment("bc", true)), SearchExcerpt.parse("a${s}bc"))

    @Test fun nestedStartIsIgnored() =
        assertEquals(listOf(Segment("ab", true), Segment("c", false)), SearchExcerpt.parse("$s${s}ab${e}c"))

    @Test fun lineBreaksBecomeSpaces() =
        assertEquals(listOf(Segment("one two three", false)), SearchExcerpt.parse("one\ntwo\r\nthree".replace("\r\n", "\n")))
}
