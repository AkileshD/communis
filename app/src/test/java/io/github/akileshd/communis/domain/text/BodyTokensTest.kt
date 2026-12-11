package io.github.akileshd.communis.domain.text

import io.github.akileshd.communis.domain.text.BodyPieces.Piece
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Voice tokens in the body (DECISIONS.md #126). */
class BodyTokensTest {
    private val a = "11111111-1111-4111-8111-111111111111"
    private val b = "22222222-2222-4222-8222-222222222222"

    @Test fun tokenOnItsOwnLineIsRecognised() {
        assertEquals("[[voice:$a]]", BodyTokens.voiceToken(a))
        assertEquals(a, BodyTokens.voiceIdOf("[[voice:$a]]"))
        assertTrue(BodyTokens.isTokenLine("[[voice:$a]]"))
    }

    @Test fun tokensInsideTextOrMalformedArePlainText() {
        assertNull(BodyTokens.voiceIdOf("see [[voice:$a]]"))
        assertNull(BodyTokens.voiceIdOf(" [[voice:$a]]"))
        assertNull(BodyTokens.voiceIdOf("[[voice:$a]] "))
        assertNull(BodyTokens.voiceIdOf("[[voice:not-a-uuid]]"))
        assertNull(BodyTokens.voiceIdOf("[[voice:${a}0]]"))
        assertNull(BodyTokens.voiceIdOf("[[image:$a]]"))
        assertFalse(BodyTokens.isTokenLine(""))
    }

    @Test fun invalidIdCannotBecomeAToken() {
        assertThrows(IllegalArgumentException::class.java) { BodyTokens.voiceToken("]]\n[[voice:x") }
    }

    @Test fun voiceIdsAreOrderedAndDistinct() {
        val body = "intro\n[[voice:$b]]\nmid\n[[voice:$a]]\n[[voice:$b]]\ninline [[voice:$a]] no"
        assertEquals(listOf(b, a), BodyTokens.voiceIds(body))
        assertEquals(emptyList<String>(), BodyTokens.voiceIds("no tokens here"))
    }

    @Test fun parseSplitsAroundVoiceNotes() {
        assertEquals(listOf(Piece.Text("only text")), BodyPieces.parse("only text"))
        assertEquals(
            listOf(Piece.Text("one\ntwo"), Piece.Voice(a), Piece.Text("three")),
            BodyPieces.parse("one\ntwo\n[[voice:$a]]\nthree"),
        )
        assertEquals(
            listOf(Piece.Text(""), Piece.Voice(a), Piece.Text(""), Piece.Voice(b), Piece.Text("")),
            BodyPieces.parse("[[voice:$a]]\n[[voice:$b]]"),
        )
    }

    @Test fun parseThenSerializeKeepsTheBody() {
        listOf(
            "",
            "plain\n\nparagraphs",
            "a\n[[voice:$a]]\nb",
            "[[voice:$a]]\ntext after",
            "text before\n[[voice:$a]]",
            "x\n\n[[voice:$a]]\n\ny",
        ).forEach { assertEquals(it, BodyPieces.serialize(BodyPieces.parse(it))) }
    }

    @Test fun replaceTextChangesOnlyThatPiece() {
        val body = "a\n[[voice:$a]]\nb"
        assertEquals("a\n[[voice:$a]]\nchanged", BodyPieces.replaceText(body, 2, "changed"))
        assertEquals("[[voice:$a]]\nb", BodyPieces.replaceText(body, 0, ""))
        assertThrows(IllegalArgumentException::class.java) { BodyPieces.replaceText(body, 1, "x") }
    }

    @Test fun insertVoiceSplitsAtTheCursorOnItsOwnLine() {
        val (body, after) = BodyPieces.insertVoice("hello world", 0, 5, a)
        assertEquals("hello\n[[voice:$a]]\n world", body)
        assertEquals(2, after)
    }

    @Test fun insertVoiceAtLineBreakAbsorbsOneNewline() {
        val (body, _) = BodyPieces.insertVoice("line one\nline two", 0, 9, a)
        assertEquals("line one\n[[voice:$a]]\nline two", body)
        val (end, idx) = BodyPieces.insertVoice("text\n", 0, 5, a)
        assertEquals("text\n[[voice:$a]]", end)
        assertEquals(2, idx)
    }

    @Test fun insertVoiceInLaterPieceAndOutOfRange() {
        val start = "a\n[[voice:$a]]\nb"
        val (body, after) = BodyPieces.insertVoice(start, 2, 1, b)
        assertEquals("a\n[[voice:$a]]\nb\n[[voice:$b]]", body)
        assertEquals(4, after)
        // A voice index or a missing one falls back to the end of the last text piece.
        val (fallback, _) = BodyPieces.insertVoice(start, 1, 0, b)
        assertEquals(body, fallback)
        // The cursor is clamped.
        assertEquals("x\n[[voice:$a]]", BodyPieces.insertVoice("x", 0, 99, a).first)
    }

    @Test fun removeVoiceJoinsTheTextAround() {
        assertEquals("a\nb", BodyPieces.removeVoice("a\n[[voice:$a]]\nb", a))
        assertEquals("b", BodyPieces.removeVoice("[[voice:$a]]\nb", a))
        assertEquals("a\n[[voice:$b]]", BodyPieces.removeVoice("a\n[[voice:$a]]\n[[voice:$b]]", a))
        assertEquals("", BodyPieces.removeVoice("[[voice:$a]]\n[[voice:$a]]", a))
        assertEquals("untouched", BodyPieces.removeVoice("untouched", a))
    }

    @Test fun plainTextDropsTokensAndIndexAddsLabels() {
        val md = "**Seen** today\n[[voice:$a]]\nafter"
        assertEquals("Seen today\nafter", PlainText.fromMarkdown(md))
        assertEquals("Seen today\nafter\nthe twist\nending", PlainText.forIndex(md, listOf("the twist", "  ", "ending")))
        assertEquals(PlainText.fromMarkdown(md), PlainText.forIndex(md, emptyList()))
        assertEquals("only a label", PlainText.forIndex("[[voice:$a]]", listOf("only a label")))
    }
}
