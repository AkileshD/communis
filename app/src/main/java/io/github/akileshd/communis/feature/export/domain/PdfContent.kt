package io.github.akileshd.communis.feature.export.domain

import io.github.akileshd.communis.domain.model.Entry
import io.github.akileshd.communis.domain.model.ImageLayout
import io.github.akileshd.communis.domain.model.InlineImage
import io.github.akileshd.communis.domain.model.VoiceNote
import io.github.akileshd.communis.domain.text.LayoutResolver
import io.github.akileshd.communis.domain.text.Markdown
import java.text.Normalizer
import java.time.LocalDate

/** One entry as the PDF prints it (DECISIONS.md #161), free of Android classes. */
data class PdfContent(
    val title: String?,
    val date: LocalDate,
    /** The photo cover; a designed cover isn't printed. */
    val coverImageId: String?,
    val blocks: List<PdfBlock>,
) {
    companion object {
        /**
         * Pictures keep their place and grouping; a wrap prints as an inset, since text doesn't flow
         * beside pictures on paper here. Unknown pictures and voice notes print nothing, as on screen.
         */
        fun of(entry: Entry, images: Map<String, InlineImage>, notes: Map<String, VoiceNote>): PdfContent {
            val parsed = Markdown.parse(entry.body)
            val placements = LayoutResolver.resolve(
                parsed.map { b ->
                    when (b) {
                        is Markdown.Block.Image -> images[b.token.id]?.let { LayoutResolver.Slot.Image(b.token.id, b.token.layout, it.aspect) } ?: LayoutResolver.Slot.Blank
                        is Markdown.Block.Paragraph -> LayoutResolver.Slot.Text
                        Markdown.Block.Blank -> LayoutResolver.Slot.Blank
                        else -> LayoutResolver.Slot.Other
                    }
                },
                fontScale = LayoutResolver.WRAP_MAX_FONT_SCALE,
            )
            fun picture(i: Int): PdfPicture? = (parsed[i] as? Markdown.Block.Image)?.token?.let { t ->
                images[t.id]?.let { img -> img.aspect?.let { PdfPicture(img.imageId, it, t.caption) } }
            }
            val blocks = parsed.mapIndexedNotNull { i, b ->
                when (b) {
                    is Markdown.Block.Paragraph -> PdfBlock.Text(b.spans, PdfBlock.Kind.Paragraph)
                    is Markdown.Block.Quote -> PdfBlock.Text(b.spans, PdfBlock.Kind.Quote)
                    is Markdown.Block.Bullet -> PdfBlock.Text(b.spans, PdfBlock.Kind.Bullet)
                    Markdown.Block.Blank -> PdfBlock.Gap
                    is Markdown.Block.Voice -> notes[b.audioId]?.let(PdfBlock::Voice)
                    is Markdown.Block.Image -> placements[i]?.takeIf { it.groupStart == i }?.let { place ->
                        val members = if (place.groupSize > 1) placements.filterValues { it.groupStart == i }.keys.sorted() else listOf(i)
                        PdfBlock.Pictures(members.mapNotNull(::picture), fullWidth = place.groupSize > 1 || place.layout == ImageLayout.Full)
                    }
                }
            }
            return PdfContent(entry.title, entry.experiencedOn, entry.coverImageId, blocks)
        }

        /** A file name any file system takes: the title without reserved characters, else the date. */
        fun fileName(title: String?, date: LocalDate): String {
            val clean = Normalizer.normalize(title.orEmpty(), Normalizer.Form.NFC)
                .map { if (it.isISOControl() || it in RESERVED) ' ' else it }.joinToString("")
                .replace(Regex("""\s+"""), " ").trim(' ', '.')
            val cut = if (clean.codePointCount(0, clean.length) <= MAX_NAME) clean else clean.substring(0, clean.offsetByCodePoints(0, MAX_NAME)).trim(' ', '.')
            return cut.ifEmpty { "communis $date" } + ".pdf"
        }

        private const val RESERVED = "/\\:*?\"<>|"
        private const val MAX_NAME = 80
    }
}

data class PdfPicture(val imageId: String, val aspect: Float, val caption: String?)

sealed interface PdfBlock {
    enum class Kind { Paragraph, Quote, Bullet }

    data class Text(val spans: List<Markdown.Span>, val kind: Kind) : PdfBlock

    /** One picture, or 2–3 side by side. */
    data class Pictures(val pictures: List<PdfPicture>, val fullWidth: Boolean) : PdfBlock
    data class Voice(val note: VoiceNote) : PdfBlock
    data object Gap : PdfBlock
}

/** Breaking text over pages (#161). All values in points. */
object PageFlow {
    /** Lines [first] until [end] (exclusive) go on one page; [newPage]: start a page before them. */
    data class Slice(val first: Int, val end: Int, val newPage: Boolean)

    /**
     * Splits a text whose lines end at [lineBottoms] (from its own top), starting at [y] on a page
     * that runs from [top] to [bottom]. A paragraph never leaves a single line behind at the foot of
     * a page. A line taller than a page still gets one, so this always ends.
     */
    fun slices(lineBottoms: List<Float>, y: Float, top: Float, bottom: Float): List<Slice> {
        val out = mutableListOf<Slice>()
        var first = 0
        var at = y
        var newPage = false
        while (first < lineBottoms.size) {
            val start = if (first == 0) 0f else lineBottoms[first - 1]
            var end = first
            while (end < lineBottoms.size && at + (lineBottoms[end] - start) <= bottom) end++
            val fresh = at <= top
            val lonely = end - first == 1 && first == 0 && lineBottoms.size > 1
            if (!fresh && (end == first || lonely)) {
                newPage = true
                at = top
                continue
            }
            if (end == first) end++
            out += Slice(first, end, newPage)
            first = end
            newPage = true
            at = top
        }
        return out
    }
}
