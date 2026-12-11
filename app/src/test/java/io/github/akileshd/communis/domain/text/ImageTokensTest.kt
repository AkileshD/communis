package io.github.akileshd.communis.domain.text

import io.github.akileshd.communis.domain.model.ImageLayout
import io.github.akileshd.communis.domain.model.ImageLimit
import io.github.akileshd.communis.domain.model.ImageToken
import io.github.akileshd.communis.domain.text.BodyPieces.Piece
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The inline image token codec (DECISIONS.md #136) and body edits around images. */
class ImageTokensTest {
    private val a = "11111111-1111-4111-8111-111111111111"
    private val b = "22222222-2222-4222-8222-222222222222"
    private val c = "33333333-3333-4333-8333-333333333333"

    private fun line(t: ImageToken) = BodyTokens.imageToken(t)

    @Test fun roundTripsEveryLayoutWithAndWithoutCaption() {
        ImageLayout.entries.forEach { l ->
            listOf(null, "The tower", "100% | sure ] really").forEach { cap ->
                val t = ImageToken(a, l, cap)
                assertEquals(t, BodyTokens.imageOf(line(t)))
            }
        }
    }

    @Test fun formatIsStable() {
        assertEquals("[[image:$a|auto]]", line(ImageToken(a)))
        assertEquals("[[image:$a|wrap-left|cliff path]]", line(ImageToken(a, ImageLayout.WrapLeft, "cliff path")))
    }

    @Test fun escapingCoversEverySpecialCharacter() {
        assertEquals("a%25b%7Cc%5Dd%0Ae%0Df", BodyTokens.escapeCaption("a%b|c]d\ne\rf"))
        assertEquals("a%b|c]d\ne\rf", BodyTokens.unescapeCaption("a%25b%7Cc%5Dd%0Ae%0Df"))
        // Unknown or cut sequences stay literal; never an error.
        assertEquals("%zz %2 %", BodyTokens.unescapeCaption("%zz %2 %"))
    }

    @Test fun captionWithClosingBracketsCannotEndTheTokenEarly() {
        val t = ImageToken(a, ImageLayout.Full, "]]\n[[voice:$b]]")
        val encoded = line(t)
        assertFalse(encoded.contains('\n'))
        assertEquals(1, encoded.split("]]").size - 1)
        val back = BodyTokens.imageOf(encoded)
        // Line breaks become spaces (#146); the text survives.
        assertEquals("]] [[voice:$b]]", back?.caption)
        assertEquals(emptyList<String>(), BodyTokens.voiceIds(encoded))
    }

    @Test fun hostileLinesAreText() {
        listOf(
            "[[image:$a|full|a]b]]",
            "[[image:$a|full|a|b]]",
            "[[image:$a|full|x]] trailing",
            " [[image:$a]]",
            "[[image:not-a-uuid|full]]",
            "[[image:${a}0|full]]",
            "[[image:$a|full|line\nbreak]]",
            "[[image:$a",
            "[[IMAGE:$a]]",
        ).forEach { assertNull(it, BodyTokens.imageOf(it)) }
    }

    @Test fun unknownLayoutsReadAsAuto() {
        assertEquals(ImageLayout.Auto, BodyTokens.imageOf("[[image:$a|sideways]]")?.layout)
        assertEquals(ImageLayout.Auto, BodyTokens.imageOf("[[image:$a|FULL]]")?.layout)
        assertEquals(ImageLayout.Auto, BodyTokens.imageOf("[[image:$a]]")?.layout)
        assertEquals(ImageLayout.Auto, BodyTokens.imageOf("[[image:$a|]]")?.layout)
    }

    @Test fun veryLongCaptionsAreCutTo140CodePoints() {
        val long = "😀".repeat(10_000)
        val parsed = BodyTokens.imageOf("[[image:$a|inset|$long]]")
        assertEquals(BodyTokens.MAX_CAPTION, parsed?.caption?.let { it.codePointCount(0, it.length) })
        val encoded = line(ImageToken(a, ImageLayout.Inset, "x".repeat(500)))
        assertEquals(BodyTokens.MAX_CAPTION, BodyTokens.imageOf(encoded)?.caption?.length)
        assertNull(BodyTokens.imageOf("[[image:$a|" + "x".repeat(200_000) + "]]")?.caption)
    }

    @Test fun blankCaptionsAreDropped() {
        assertNull(BodyTokens.cleanCaption("   \n\t "))
        assertEquals("[[image:$a|auto]]", line(ImageToken(a, caption = "  ")))
        assertEquals("two words", BodyTokens.cleanCaption("  two \n\n  words "))
    }

    @Test fun invalidIdsCannotBecomeTokens() {
        assertThrows(IllegalArgumentException::class.java) { line(ImageToken("x]]\n")) }
    }

    @Test fun idsCountAndTokenLines() {
        val body = "intro\n${line(ImageToken(a))}\n[[voice:$c]]\n${line(ImageToken(b, ImageLayout.Pair))}\n${line(ImageToken(a, ImageLayout.Full))}\nsee [[image:$c]]"
        assertEquals(listOf(a, b), BodyTokens.imageIds(body))
        assertEquals(3, BodyTokens.imageCount(body))
        assertTrue(BodyTokens.isTokenLine(line(ImageToken(a))))
        assertEquals(listOf(c), BodyTokens.voiceIds(body))
    }

    @Test fun plainTextDropsImagesAndIndexesCaptionsAfterLabels() {
        val body = "Walk\n${line(ImageToken(a, caption = "the tower"))}\nhome"
        assertEquals("Walk\nhome", PlainText.fromMarkdown(body))
        assertEquals("Walk\nhome\nmark one\nthe tower", PlainText.forIndex(body, listOf("mark one"), listOf("the tower")))
    }

    @Test fun markdownParsesImageBlocks() {
        val t = ImageToken(a, ImageLayout.Scrap, "c")
        assertEquals(listOf(Markdown.Block.Paragraph(listOf(Markdown.Span("x"))), Markdown.Block.Image(t)), Markdown.parse("x\n${line(t)}"))
    }

    @Test fun piecesSplitAroundImages() {
        val t = ImageToken(a)
        assertEquals(listOf(Piece.Text("one"), Piece.Image(t), Piece.Text("two")), BodyPieces.parse("one\n${line(t)}\ntwo"))
    }

    @Test fun insertImagesAtCursorKeepsThemAdjacent() {
        val (body, after) = BodyPieces.insertImages("hello world", 0, 5, listOf(ImageToken(a), ImageToken(b)))
        assertEquals("hello\n${line(ImageToken(a))}\n${line(ImageToken(b))}\n world", body)
        assertEquals(4, after)
        assertEquals(Piece.Text(" world"), BodyPieces.parse(body)[after])
    }

    @Test fun replaceAndRemoveOneImage() {
        val body = "x\n${line(ImageToken(a))}\n${line(ImageToken(a))}\ny"
        val replaced = BodyPieces.replaceImage(body, 3, ImageToken(a, ImageLayout.Full, "second"))
        assertEquals("x\n${line(ImageToken(a))}\n${line(ImageToken(a, ImageLayout.Full, "second"))}\ny", replaced)
        assertEquals("x\n${line(ImageToken(a))}\ny", BodyPieces.removeImageAt(body, 3))
        assertEquals(body, BodyPieces.replaceImage(body, 0, ImageToken(b)))
        assertEquals("x\ny", BodyPieces.removeImageAt("x\n${line(ImageToken(a))}\ny", 1))
    }

    @Test fun moveUpAndDownSkipsBlankLines() {
        val ia = line(ImageToken(a))
        val ib = line(ImageToken(b))
        val body = "first\n\nsecond\n$ia\nthird\n$ib"
        val (up, upIndex) = requireNotNull(BodyPieces.moveImage(body, 1, up = true))
        assertEquals("first\n\n$ia\nsecond\nthird\n$ib", up)
        assertEquals(ImageToken(a), (BodyPieces.parse(up)[upIndex] as Piece.Image).token)
        val (down, _) = requireNotNull(BodyPieces.moveImage(body, 1, up = false))
        assertEquals("first\n\nsecond\nthird\n$ia\n$ib", down)
        // Past another image: they swap.
        val (swap, swapIndex) = requireNotNull(BodyPieces.moveImage(down, 1, up = false))
        assertEquals("first\n\nsecond\nthird\n$ib\n$ia", swap)
        assertEquals(ImageToken(a), (BodyPieces.parse(swap)[swapIndex] as Piece.Image).token)
        assertNull(BodyPieces.moveImage(swap, swapIndex, up = false))
        assertNull(BodyPieces.moveImage("$ia\ntext", 1, up = true))
        assertNull(BodyPieces.moveImage(body, 0, up = true))
    }

    @Test fun limitCounting() {
        assertEquals(12, ImageLimit.remaining(0))
        assertEquals(1, ImageLimit.remaining(11))
        assertEquals(0, ImageLimit.remaining(12))
        assertEquals(0, ImageLimit.remaining(40))
    }
}
