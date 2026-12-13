package io.github.akileshd.communis.core.database

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FtsQueryTest {
    @Test fun blankYieldsNull() {
        assertNull(FtsQuery.build(""))
        assertNull(FtsQuery.build("   "))
        assertNull(FtsQuery.build("\"*()-:^"))
    }

    @Test fun wordsBecomeLowercasePrefixTerms() = assertEquals("spirited* away*", FtsQuery.build("Spirited Away"))

    @Test fun operatorsAreNeutralised() = assertEquals("cats* or* not* dogs*", FtsQuery.build("cats OR NOT dogs"))

    @Test fun syntaxCharactersAreDropped() =
        assertEquals("title* foo* bar* baz*", FtsQuery.build("title:foo \"bar\" -baz*"))

    @Test fun duplicatesRemoved() = assertEquals("a*", FtsQuery.build("a A a"))

    @Test fun unicodeKept() = assertEquals("amélie* 千と千尋*", FtsQuery.build("Amélie 千と千尋"))

    @Test fun limitsTermsAndLength() {
        val many = (1..40).joinToString(" ") { "w$it" }
        assertEquals(FtsQuery.MAX_TERMS, FtsQuery.build(many)?.split(" ")?.size)
        val long = "x".repeat(500)
        assertEquals("x".repeat(FtsQuery.MAX_TERM_LENGTH) + "*", FtsQuery.build(long))
    }

    @Test fun titleQueryPutsEveryTermOnTheTitleColumn() {
        assertEquals("title:frieren* title:10*", FtsQuery.buildTitles("Frieren, episode-10".replace("episode-", "")))
        assertEquals("title:or* title:near*", FtsQuery.buildTitles("OR NEAR"))
        assertEquals(null, FtsQuery.buildTitles("!!"))
    }
}
