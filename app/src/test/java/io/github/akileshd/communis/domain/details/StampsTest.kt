package io.github.akileshd.communis.domain.details

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StampsTest {
    private val cried = Stamp.Fixed(FixedStamp.CRIED)
    private fun own(word: String) = Stamp.Custom(word)

    @Test fun roundTripKeepsOrderAndKinds() {
        val list = listOf(own("cozy"), cried, Stamp.Fixed(FixedStamp.SLOW_BURN), own("rainy day"))
        assertEquals(list, StampCodec.decode(StampCodec.encode(list)))
    }

    @Test fun emptyListIsStoredAsNull() {
        assertNull(StampCodec.encode(emptyList()))
        assertEquals(emptyList<Stamp>(), StampCodec.decode(null))
    }

    @Test fun escapingSurvivesSeparatorsAndPercent() {
        val tricky = listOf(own("a|b"), own("100%"), own("f:CRIED"), own("%7C"))
        val stored = StampCodec.encode(tricky)!!
        assertEquals(tricky, StampCodec.decode(stored))
        // Exactly four items: no '|' inside a word reaches the stored text unescaped.
        assertEquals(4, stored.removePrefix("s1:").split('|').size)
    }

    @Test fun encodeKeepsAtMostFiveAndDropsDuplicatesIgnoringCase() {
        val list = listOf(own("One"), own("one"), own("two"), own("three"), own("four"), own("five"), own("six"))
        assertEquals(listOf("One", "two", "three", "four", "five"), StampCodec.decode(StampCodec.encode(list)).map { it.word })
    }

    @Test fun decodeEnforcesTheLimitsToo() {
        val stored = "s1:" + (1..9).joinToString("|") { "c:w$it" } + "|c:W1"
        assertEquals((1..5).map { "w$it" }, StampCodec.decode(stored).map { it.word })
    }

    @Test fun wordLimitIs24CodePoints() {
        assertEquals("a".repeat(24), Stamps.cleanWord("a".repeat(24)))
        assertNull(Stamps.cleanWord("a".repeat(25)))
        // Emoji are one code point each, two chars.
        assertEquals("😀".repeat(24), Stamps.cleanWord("😀".repeat(24)))
        assertNull(StampCodec.decode("s1:c:" + "a".repeat(25)).firstOrNull())
    }

    @Test fun wordsAreOneLineTrimmedAndNotBlank() {
        assertEquals("rainy day", Stamps.cleanWord("  rainy\n\tday  "))
        assertNull(Stamps.cleanWord("   "))
        assertNull(Stamps.cleanWord("\n\r"))
    }

    @Test fun unknownFixedKeysAreDropped() {
        assertEquals(listOf(cried), StampCodec.decode("s1:f:BEST|f:CRIED|f:5_STARS"))
    }

    @Test fun ownWordMatchingAFixedStampBecomesIt() {
        assertEquals(cried, Stamps.own("cried"))
        assertEquals(Stamp.Fixed(FixedStamp.STAYED), Stamps.own(" Stayed WITH me "))
        assertEquals(listOf(cried), StampCodec.decode("s1:c:CRIED|f:CRIED"))
    }

    @Test fun hostileStringsNeverThrow() {
        val hostile = listOf(
            "", "s1:", "s1:|||", "s2:f:CRIED", "f:CRIED", "s1:c:%", "s1:c:%2", "s1:c:%ZZ", "s1:c:%25%", "s1:x:y",
            "s1:c:" + "\u0000".repeat(30), "s1:" + "c:a|".repeat(100_000), "s1:f:", "s1:c:", "\uD800s1:c:a", "s1:c:\uDC00",
        )
        hostile.forEach { StampCodec.decode(it) }
        assertEquals(emptyList<Stamp>(), StampCodec.decode("s2:f:CRIED"))
        assertEquals(emptyList<Stamp>(), StampCodec.decode("s1:c:%ZZ"))
        assertEquals(listOf("a"), StampCodec.decode("s1:" + "c:a|".repeat(100_000)).map { it.word })
    }

    @Test fun sixthStampIsRefusedAndDuplicatesIgnored() {
        val five = listOf(own("a"), own("b"), own("c"), own("d"), own("e"))
        assertEquals(Stamps.AddResult.Full, Stamps.add(five, cried))
        assertEquals(Stamps.AddResult.Duplicate, Stamps.add(five, own("A")))
        // Taking one off is always possible, also when full.
        assertEquals(Stamps.AddResult.Added(five.drop(1)), Stamps.toggle(five, own("a")))
        assertEquals(Stamps.AddResult.Added(listOf(cried)), Stamps.toggle(emptyList(), cried))
    }

    @Test fun suggestionsAreNewestFirstDistinctAndAtMostEight() {
        val recent = listOf(
            listOf(own("cozy"), cried),
            listOf(own("Cozy"), own("rain")),
            (1..10).map { own("w$it") },
        )
        val out = Stamps.suggestions(recent, current = listOf(own("RAIN")))
        assertEquals(listOf("cozy", "w1", "w2", "w3", "w4", "w5", "w6", "w7"), out)
        assertTrue(Stamps.suggestions(emptyList()).isEmpty())
    }
}
