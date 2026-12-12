package io.github.akileshd.communis.feature.export

import io.github.akileshd.communis.domain.model.AudioRef
import io.github.akileshd.communis.domain.model.AudioSource
import io.github.akileshd.communis.domain.model.ImageLayout
import io.github.akileshd.communis.domain.model.ImageToken
import io.github.akileshd.communis.domain.model.InlineImage
import io.github.akileshd.communis.domain.model.VoiceNote
import io.github.akileshd.communis.domain.text.BodyTokens
import io.github.akileshd.communis.feature.export.domain.PageFlow
import io.github.akileshd.communis.feature.export.domain.PageFlow.Slice
import io.github.akileshd.communis.feature.export.domain.PdfBlock
import io.github.akileshd.communis.feature.export.domain.PdfContent
import io.github.akileshd.communis.testing.T0
import io.github.akileshd.communis.testing.entryOn
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What goes into the PDF, its file name, and page breaks (DECISIONS.md #161). */
class PdfContentTest {
    private val day = LocalDate.of(2026, 12, 12)
    private fun id(n: Int) = "00000000-0000-4000-8000-%012d".format(n)
    private fun token(n: Int, layout: ImageLayout = ImageLayout.Auto, caption: String? = null) = BodyTokens.imageToken(ImageToken(id(n), layout, caption))
    private fun image(n: Int, w: Int, h: Int) = id(n) to InlineImage(id(n), id(n), w, h, drawing = false)

    @Test fun blocksFollowTheBodyWithPicturesGroupedAndUnknownOnesLeftOut() {
        val voice = id(50)
        val body = listOf("One **bold**", "", token(1), "> said", token(2, caption = "a"), token(3, caption = "b"), "- dot", token(9), "[[voice:$voice]]", "[[voice:${id(51)}]]").joinToString("\n")
        val images = mapOf(image(1, 1600, 900), image(2, 600, 900), image(3, 900, 900))
        val note = VoiceNote(AudioRef(voice, "audio/mp4", 1, 134_000, emptyList(), AudioSource.RECORDED, T0), emptyList())
        val c = PdfContent.of(entryOn("e", day, "T", body), images, mapOf(voice to note))
        assertEquals(
            listOf("Text", "Gap", "Pictures", "Text", "Pictures", "Text", "Voice"),
            c.blocks.map { it::class.simpleName },
        )
        val single = c.blocks[2] as PdfBlock.Pictures
        assertTrue("a landscape runs the full width", single.fullWidth && single.pictures.size == 1)
        val pair = c.blocks[4] as PdfBlock.Pictures
        assertEquals(listOf("a", "b"), pair.pictures.map { it.caption })
        assertEquals(PdfBlock.Kind.Quote, (c.blocks[3] as PdfBlock.Text).kind)
    }

    @Test fun aWrapPrintsAsAnInset() {
        val c = PdfContent.of(entryOn("e", day, "T", token(1) + "\ntext"), mapOf(image(1, 600, 900)), emptyMap())
        assertFalse((c.blocks[0] as PdfBlock.Pictures).fullWidth)
        val chosen = PdfContent.of(entryOn("e", day, "T", token(1, ImageLayout.WrapLeft) + "\ntext"), mapOf(image(1, 600, 900)), emptyMap())
        assertFalse((chosen.blocks[0] as PdfBlock.Pictures).fullWidth)
    }

    @Test fun fileNamesAreSafeEverywhere() {
        assertEquals("Perfect Days.pdf", PdfContent.fileName("Perfect Days", day))
        assertEquals("a b c d.pdf", PdfContent.fileName(" a/b\\c:\n*?\"<>|d. ", day))
        assertEquals("communis 2026-12-12.pdf", PdfContent.fileName(null, day))
        assertEquals("communis 2026-12-12.pdf", PdfContent.fileName("../..", day))
        assertEquals(84, PdfContent.fileName("x".repeat(400), day).length)
        assertEquals("Frieren 葬送.pdf", PdfContent.fileName("Frieren 葬送", day))
    }

    private val ten = (1..10).map { it * 10f }

    @Test fun textFillsThePageAndGoesOnOnTheNext() {
        assertEquals(listOf(Slice(0, 10, false)), PageFlow.slices(ten, 0f, 0f, 100f))
        assertEquals(listOf(Slice(0, 3, false), Slice(3, 7, true), Slice(7, 10, true)), PageFlow.slices(ten, 10f, 0f, 40f))
    }

    @Test fun oneLineIsNeverLeftAlone() {
        // Room for one line only: the paragraph starts on the next page. A one-line paragraph may stay.
        assertEquals(listOf(Slice(0, 10, true)), PageFlow.slices(ten, 88f, 0f, 100f))
        assertEquals(listOf(Slice(0, 1, false)), PageFlow.slices(listOf(10f), 88f, 0f, 100f))
        assertEquals(listOf(Slice(0, 1, true)), PageFlow.slices(listOf(10f), 95f, 0f, 100f))
    }

    @Test fun aLineTallerThanThePageStillEnds() {
        assertEquals(listOf(Slice(0, 1, false), Slice(1, 2, true)), PageFlow.slices(listOf(500f, 1000f), 0f, 0f, 100f))
        assertTrue(PageFlow.slices(emptyList(), 0f, 0f, 100f).isEmpty())
    }
}
