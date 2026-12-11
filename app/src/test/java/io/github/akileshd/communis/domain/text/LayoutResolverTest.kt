package io.github.akileshd.communis.domain.text

import io.github.akileshd.communis.domain.model.ImageLayout
import io.github.akileshd.communis.domain.model.ImageLayout.Auto
import io.github.akileshd.communis.domain.text.LayoutResolver.Placement
import io.github.akileshd.communis.domain.text.LayoutResolver.Slot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Auto layouts, groups, scrapbook tilt and the wrap split (DECISIONS.md #136, #137). */
class LayoutResolverTest {
    private fun img(aspect: Float?, chosen: ImageLayout = Auto, id: String = "i") = Slot.Image(id, chosen, aspect)
    private val text = Slot.Text
    private val blank = Slot.Blank

    private fun layouts(vararg slots: Slot, fontScale: Float = 1f): List<ImageLayout?> {
        val r = LayoutResolver.resolve(slots.toList(), fontScale)
        return slots.indices.map { r[it]?.layout }
    }

    @Test fun autoPicksByShape() {
        assertEquals(listOf(ImageLayout.Full, null), layouts(img(1.5f), text))
        assertEquals(listOf(ImageLayout.Full, null), layouts(img(1.3f), text))
        assertEquals(listOf(ImageLayout.WrapRight, null), layouts(img(0.66f), text))
        assertEquals(listOf(ImageLayout.Inset, null), layouts(img(1f), text))
        assertEquals(listOf(ImageLayout.Inset), layouts(img(null)))
    }

    @Test fun portraitWithoutTextAfterItIsInset() {
        assertEquals(listOf(ImageLayout.Inset), layouts(img(0.6f)))
        assertEquals(listOf(ImageLayout.Inset, null), layouts(img(0.6f), Slot.Other))
        assertEquals(listOf(ImageLayout.WrapRight, null, null), layouts(img(0.6f), blank, text))
    }

    @Test fun wrapsAlternateSides() {
        assertEquals(
            listOf(ImageLayout.WrapRight, null, ImageLayout.WrapLeft, null, ImageLayout.WrapRight, null),
            layouts(img(0.7f), text, img(0.7f), text, img(0.7f), text),
        )
    }

    @Test fun largeFontsDontWrap() {
        assertEquals(listOf(ImageLayout.Inset, null), layouts(img(0.7f), text, fontScale = 2f))
        assertEquals(listOf(ImageLayout.WrapRight, null), layouts(img(0.7f), text, fontScale = 1.3f))
    }

    @Test fun twoTogetherMakeAPairWhateverTheirShape() {
        val r = LayoutResolver.resolve(listOf(text, img(2f), blank, img(0.5f), text))
        assertEquals(Placement(ImageLayout.Pair, 1, 2), r[1])
        assertEquals(Placement(ImageLayout.Pair, 1, 2), r[3])
    }

    @Test fun explicitLayoutsAreKept() {
        assertEquals(listOf(ImageLayout.Scrap, ImageLayout.WrapLeft, null), layouts(img(2f, ImageLayout.Scrap), img(2f, ImageLayout.WrapLeft), text))
        // An auto next to an explicit non-pair is judged alone.
        assertEquals(listOf(ImageLayout.Full, ImageLayout.Full), layouts(img(2f, ImageLayout.Full), img(2f)))
    }

    @Test fun pairsGroupInTwosAndThreesAndAFourthStartsAGroup() {
        val four = LayoutResolver.resolve(List(4) { img(1f, ImageLayout.Pair, "p$it") })
        assertEquals(listOf(0, 0, 0, 3), (0..3).map { four.getValue(it).groupStart })
        assertEquals(listOf(3, 3, 3, 1), (0..3).map { four.getValue(it).groupSize })
        // A group of one is drawn as an inset.
        assertEquals(ImageLayout.Inset, four.getValue(3).layout)
        val five = LayoutResolver.resolve(List(5) { img(1f, ImageLayout.Pair) })
        assertEquals(listOf(3, 3, 3, 2, 2), (0..4).map { five.getValue(it).groupSize })
        assertEquals(Placement(ImageLayout.Inset, 0, 1), LayoutResolver.resolve(listOf(img(1f, ImageLayout.Pair), text))[0])
    }

    @Test fun textOrVoiceSplitsRuns() {
        val r = LayoutResolver.resolve(listOf(img(1f, ImageLayout.Pair), text, img(1f, ImageLayout.Pair)))
        assertEquals(1, r.getValue(0).groupSize)
        assertEquals(1, r.getValue(2).groupSize)
        val v = LayoutResolver.resolve(listOf(img(1f), Slot.Other, img(1f)))
        assertEquals(ImageLayout.Inset, v.getValue(0).layout)
    }

    @Test fun autoJoinsAnExplicitPair() {
        val r = LayoutResolver.resolve(listOf(img(1f, ImageLayout.Pair), img(2f)))
        assertEquals(2, r.getValue(0).groupSize)
        assertEquals(ImageLayout.Pair, r.getValue(1).layout)
    }

    @Test fun noImagesNoPlacements() {
        assertTrue(LayoutResolver.resolve(listOf(text, blank)).isEmpty())
    }

    @Test fun scrapTiltIsFixedAndBounded() {
        val ids = (0 until 500).map { "%08x-1111-4111-8111-111111111111".format(it) }
        val tilts = ids.map { ScrapTilt.degreesFor(it) }
        assertTrue(tilts.all { it in -ScrapTilt.MAX..ScrapTilt.MAX })
        assertEquals(tilts, ids.map { ScrapTilt.degreesFor(it) })
        assertTrue(tilts.any { it < -1f } && tilts.any { it > 1f })
    }

    @Test fun wrapSplitKeepsLinesAboveThePictureBottom() {
        // 4 lines of ~20 chars, 29 px each; picture 70 px tall → 2 lines beside it.
        assertEquals(40, WrapSplit.split(listOf(20, 40, 60, 80), listOf(29f, 58f, 87f, 116f), 70f))
        // Under 16 characters a line → fall back.
        assertNull(WrapSplit.split(listOf(10, 20, 30), listOf(29f, 58f, 87f), 70f))
        // The picture is shorter than one line → fall back.
        assertNull(WrapSplit.split(listOf(30), listOf(29f), 10f))
    }
}
