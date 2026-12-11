package io.github.akileshd.communis.domain.text

import io.github.akileshd.communis.domain.model.ImageLayout
import kotlin.math.abs

/**
 * Turns each inline image's chosen layout into the one it is drawn with (DECISIONS.md #136, #137).
 * Pure: the entry view and the editor both describe their body as [Slot]s and draw [Placement]s.
 *
 * **Auto**: an image next to another Auto or Pair image → pair; else landscape (aspect ≥ 1.3) →
 * full; portrait (≤ 0.8) with text after it → wrap, alternating sides (right first), unless the
 * font scale is so large that the wrap column would fall back anyway (≥ [WRAP_MAX_FONT_SCALE]) →
 * inset; everything else → inset. Images are next to each other when only blank lines separate them.
 *
 * **Groups**: consecutive pair images group in order, 2 = pair, 3 = strip; a 4th starts a new
 * group. A group of one is drawn as an inset.
 */
object LayoutResolver {
    const val LANDSCAPE_MIN = 1.3f
    const val PORTRAIT_MAX = 0.8f

    /** From this font scale up a wrap column could not keep 16 characters a line on a phone. */
    const val WRAP_MAX_FONT_SCALE = 1.5f
    const val MAX_GROUP = 3

    sealed interface Slot {
        /** [aspect] = width / height of what is shown; null when unknown. */
        data class Image(val id: String, val chosen: ImageLayout, val aspect: Float?) : Slot

        /** A line of text (paragraph, quote, bullet). */
        data object Text : Slot

        /** A blank line (doesn't separate images). */
        data object Blank : Slot

        /** Anything else (a voice note): separates images. */
        data object Other : Slot
    }

    /**
     * [layout] never is [ImageLayout.Auto]. Images of one group share [groupStart] (the slot index
     * of its first image) and [groupSize]; a single image has itself and 1.
     */
    data class Placement(val layout: ImageLayout, val groupStart: Int, val groupSize: Int) {
        val isGroupStart: Boolean get() = groupSize > 1
    }

    fun resolve(slots: List<Slot>, fontScale: Float = 1f): Map<Int, Placement> {
        val imageIdx = slots.indices.filter { slots[it] is Slot.Image }
        if (imageIdx.isEmpty()) return emptyMap()
        // Runs of images with only blank lines between them.
        val runs = mutableListOf<MutableList<Int>>()
        imageIdx.forEach { i ->
            val run = runs.lastOrNull()
            val prev = run?.last()
            if (prev != null && (prev + 1 until i).all { slots[it] is Slot.Blank }) run.add(i) else runs += mutableListOf(i)
        }
        val layouts = mutableMapOf<Int, ImageLayout>()
        var autoWraps = 0
        runs.forEach { run ->
            run.forEachIndexed { pos, i ->
                val img = slots[i] as Slot.Image
                layouts[i] = if (img.chosen != ImageLayout.Auto) {
                    img.chosen
                } else {
                    val neighbours = listOfNotNull(run.getOrNull(pos - 1), run.getOrNull(pos + 1)).map { (slots[it] as Slot.Image).chosen }
                    val aspect = img.aspect
                    when {
                        neighbours.any { it == ImageLayout.Auto || it == ImageLayout.Pair } -> ImageLayout.Pair
                        aspect != null && aspect >= LANDSCAPE_MIN -> ImageLayout.Full
                        aspect != null && aspect <= PORTRAIT_MAX && textFollows(slots, i) && fontScale < WRAP_MAX_FONT_SCALE ->
                            if (autoWraps++ % 2 == 0) ImageLayout.WrapRight else ImageLayout.WrapLeft
                        else -> ImageLayout.Inset
                    }
                }
            }
        }
        val out = mutableMapOf<Int, Placement>()
        runs.forEach { run ->
            var group = mutableListOf<Int>()
            fun close() {
                if (group.size == 1) out[group[0]] = Placement(ImageLayout.Inset, group[0], 1)
                if (group.size > 1) group.forEach { out[it] = Placement(ImageLayout.Pair, group[0], group.size) }
                group = mutableListOf()
            }
            run.forEach { i ->
                val l = layouts.getValue(i)
                if (l == ImageLayout.Pair) {
                    if (group.size == MAX_GROUP) close()
                    group += i
                } else {
                    close()
                    out[i] = Placement(l, i, 1)
                }
            }
            close()
        }
        return out
    }

    /** True if the next non-blank slot after [i] is text (something to wrap). */
    fun textFollows(slots: List<Slot>, i: Int): Boolean {
        var j = i + 1
        while (j < slots.size && slots[j] is Slot.Blank) j++
        return slots.getOrNull(j) is Slot.Text
    }
}

/** Scrapbook tilt (#137): fixed per image id, between −[MAX] and +[MAX] degrees, never random per frame. */
object ScrapTilt {
    const val MAX = 2.5f
    private const val STEPS = 1000

    fun degreesFor(id: String): Float {
        // A stable FNV-1a hash of the id (String.hashCode is stable too, but spreads short ids poorly).
        var h = 0x811C9DC5.toInt()
        id.forEach { c ->
            h = h xor c.code
            h *= 0x01000193
        }
        val unit = abs(h % (STEPS + 1)).toFloat() / STEPS // 0..1
        return -MAX + unit * 2 * MAX
    }
}

/**
 * The wrap split (#137, mockup C): given where each measured line of the paragraph ends and its
 * bottom, the text beside the picture is everything up to the last line that ends above the
 * picture's bottom. Falls back (null) when that column would hold fewer than [MIN_CHARS_PER_LINE]
 * characters a line.
 */
object WrapSplit {
    const val MIN_CHARS_PER_LINE = 16

    /** [lineEnds] and [lineBottoms] per line, in the same order. Returns the split offset or null. */
    fun split(lineEnds: List<Int>, lineBottoms: List<Float>, imageHeight: Float): Int? {
        var lastBeside = -1
        lineBottoms.forEachIndexed { i, bottom -> if (bottom <= imageHeight) lastBeside = i }
        if (lastBeside < 0) return null
        val split = lineEnds[lastBeside]
        val perLine = split / (lastBeside + 1)
        return if (perLine < MIN_CHARS_PER_LINE) null else split
    }
}
