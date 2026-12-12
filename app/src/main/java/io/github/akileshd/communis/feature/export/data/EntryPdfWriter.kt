package io.github.akileshd.communis.feature.export.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.format.DateFormat
import android.text.style.MetricAffectingSpan
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.withTranslation
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.common.IoDispatcher
import io.github.akileshd.communis.core.designsystem.LightPalette
import io.github.akileshd.communis.core.storage.ImageStore
import io.github.akileshd.communis.domain.text.Markdown
import io.github.akileshd.communis.feature.export.domain.PageFlow
import io.github.akileshd.communis.feature.export.domain.PdfBlock
import io.github.akileshd.communis.feature.export.domain.PdfContent
import io.github.akileshd.communis.feature.export.domain.PdfPicture
import io.github.akileshd.communis.feature.voice.domain.VoiceTime
import java.io.IOException
import java.io.OutputStream
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Prints one entry as a PDF (DECISIONS.md #161). An interface so the ViewModel can be tested. */
interface PdfWriter {
    /** Writes the finished document to [out]. Throws `IOException`; nothing is kept anywhere else. */
    suspend fun write(content: PdfContent, out: OutputStream)
}

/**
 * A4 with the platform's [PdfDocument]: our bundled fonts, the paper colours of the light theme, text
 * as text (selectable, sharp), pictures at most [MAX_PIXELS] wide.
 */
class EntryPdfWriter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val images: ImageStore,
    @IoDispatcher private val io: CoroutineDispatcher,
) : PdfWriter {
    override suspend fun write(content: PdfContent, out: OutputStream) = withContext(io) {
        val printer = Printer()
        try {
            printer.print(content)
            printer.document.writeTo(out)
        } finally {
            printer.close()
        }
    }

    private inner class Printer {
        val document = PdfDocument()
        private var page: PdfDocument.Page? = null
        private var pages = 0
        private var y = TOP

        /** The document keeps references to pictures until it is written, so they are freed at the end. */
        private val bitmaps = mutableListOf<Bitmap>()

        private val serif = font(R.font.literata_regular)
        private val serifMedium = font(R.font.literata_medium)
        private val sans = font(R.font.intertight_medium)

        private val ink = LightPalette.ink.toArgb()
        private val reading = LightPalette.reading.toArgb()
        private val faint = LightPalette.faint.toArgb()

        private fun font(id: Int): Typeface = ResourcesCompat.getFont(context, id) ?: Typeface.SERIF

        private fun paint(face: Typeface, size: Float, colour: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
            typeface = face
            textSize = size
            color = colour
            // Joined letters ("Th", "fi") look fine but can't be searched or copied in the PDF.
            fontFeatureSettings = NO_LIGATURES
        }

        private fun canvas(): Canvas = (page ?: startPage()).canvas

        private fun startPage(): PdfDocument.Page {
            page?.let(document::finishPage)
            val next = document.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, ++pages).create())
            page = next
            y = TOP
            return next
        }

        fun print(content: PdfContent) {
            startPage()
            content.coverImageId?.let { id -> load(id, WIDTH)?.let { drawRow(listOf(it), WIDTH * COVER_SHARE, COVER_MAX_H, center = true) } }
            if (content.coverImageId != null) y += GAP * 2
            val locale = context.resources.configuration.locales[0]
            val date = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMMyyyy"), locale).format(content.date)
            text(date, paint(sans, SMALL, faint), LEAD_SMALL)
            content.title?.let {
                y += GAP / 2
                text(it, paint(serifMedium, TITLE, ink), LEAD_TITLE)
            }
            y += GAP * 2
            content.blocks.forEach(::block)
            page?.let(document::finishPage)
            page = null
        }

        private fun block(b: PdfBlock) {
            when (b) {
                PdfBlock.Gap -> y += GAP
                is PdfBlock.Text -> when (b.kind) {
                    PdfBlock.Kind.Paragraph -> text(b.spans.styled(), paint(serif, BODY, reading), LEAD_BODY)
                    PdfBlock.Kind.Quote -> text(b.spans.styled(), paint(serif, BODY, ink), LEAD_BODY, indent = INDENT)
                    PdfBlock.Kind.Bullet -> text(b.spans.styled(), paint(serif, BODY, reading), LEAD_BODY, indent = INDENT, bullet = true)
                }
                is PdfBlock.Voice -> {
                    text(context.getString(R.string.pdf_voice_note, VoiceTime.format(b.note.audio.durationMs)), paint(sans, SMALL, ink), LEAD_SMALL)
                    b.note.markers.forEach { m ->
                        text(listOfNotNull(VoiceTime.format(m.positionMs), m.label).joinToString("  "), paint(sans, SMALL, faint), LEAD_SMALL, indent = INDENT)
                    }
                    y += GAP / 2
                }
                is PdfBlock.Pictures -> pictures(b)
            }
        }

        private fun pictures(b: PdfBlock.Pictures) {
            val width = if (b.fullWidth) WIDTH else WIDTH * INSET_SHARE
            val loaded = b.pictures.mapNotNull { p -> load(p.imageId, width)?.let { p to it } }
            if (loaded.isEmpty()) return
            y += GAP / 2
            val caption = loaded.mapNotNull { (p: PdfPicture, _) -> p.caption }.joinToString(context.getString(R.string.caption_join))
            drawRow(loaded.map { it.second }, width, IMAGE_MAX_H, reserve = if (caption.isEmpty()) 0f else LEAD_SMALL + GAP / 2)
            if (caption.isNotEmpty()) {
                y += GAP / 2
                text(caption, paint(sans, SMALL, faint), LEAD_SMALL)
            }
            y += GAP
        }

        /** Pictures side by side at one height, together [width] wide, on one page with [reserve] under them. */
        private fun drawRow(row: List<Bitmap>, width: Float, maxHeight: Float, center: Boolean = false, reserve: Float = 0f) {
            val aspects = row.map { it.width.toFloat() / it.height }
            val inner = width - PICTURE_GAP * (row.size - 1)
            val height = minOf(inner / aspects.sum(), maxHeight)
            if (y + height + reserve > BOTTOM && y > TOP) startPage()
            val total = aspects.sumOf { (it * height).toDouble() }.toFloat() + PICTURE_GAP * (row.size - 1)
            var x = if (center) LEFT + (WIDTH - total) / 2 else LEFT
            row.forEachIndexed { i, bitmap ->
                val w = aspects[i] * height
                canvas().drawBitmap(bitmap, null, RectF(x, y, x + w, y + height), Paint(Paint.FILTER_BITMAP_FLAG))
                x += w + PICTURE_GAP
            }
            y += height
        }

        /** Stored pictures are our own JPEGs, at most 2560 px; smaller here keeps the file reasonable. */
        private fun load(id: String, width: Float): Bitmap? {
            val path = images.fileFor(id).path
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val want = minOf(MAX_PIXELS, width / POINTS_PER_INCH * DPI)
            val longest = max(bounds.outWidth, bounds.outHeight)
            val opts = BitmapFactory.Options().apply {
                inScaled = true
                inDensity = longest
                inTargetDensity = minOf(longest, want.roundToInt())
                inSampleSize = Integer.highestOneBit((longest / want).toInt().coerceAtLeast(1))
                inTargetDensity *= inSampleSize
            }
            return BitmapFactory.decodeFile(path, opts)?.also { bitmaps += it }
        }

        private fun text(text: CharSequence, paint: TextPaint, lead: Float, indent: Float = 0f, bullet: Boolean = false) {
            if (text.isBlank()) return
            val metrics = paint.fontMetrics
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, (WIDTH - indent).roundToInt())
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setIncludePad(false)
                .setLineSpacing(lead - (metrics.descent - metrics.ascent), 1f)
                .build()
            val bottoms = (0 until layout.lineCount).map { layout.getLineBottom(it).toFloat() }
            PageFlow.slices(bottoms, y, TOP, BOTTOM).forEach { slice ->
                if (slice.newPage) startPage()
                val from = layout.getLineTop(slice.first).toFloat()
                val to = bottoms[slice.end - 1]
                canvas().withTranslation(LEFT + indent, y - from) {
                    clipRect(-BLEED, from, WIDTH - indent + BLEED, to)
                    layout.draw(this)
                }
                if (bullet && slice.first == 0) canvas().drawText("•", LEFT + indent / 2, y + layout.getLineBaseline(0), paint)
                y += to - from
            }
        }

        private fun List<Markdown.Span>.styled(): CharSequence = SpannableStringBuilder().also { out ->
            forEach { s ->
                val start = out.length
                out.append(s.text)
                if (s.bold || s.italic) out.setSpan(Face(if (s.bold) serifMedium else serif, s.italic), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }

        fun close() {
            document.close()
            bitmaps.forEach { it.recycle() }
        }
    }

    /** Bold is our medium weight; the user's own italic is slanted, as on screen (no italic face is bundled, #80). */
    private class Face(private val face: Typeface, private val slanted: Boolean) : MetricAffectingSpan() {
        override fun updateDrawState(paint: TextPaint) = apply(paint)
        override fun updateMeasureState(paint: TextPaint) = apply(paint)
        private fun apply(paint: TextPaint) {
            paint.typeface = face
            if (slanted) paint.textSkewX = SLANT
        }
    }

    /** Points: A4 and a quiet book page. Print sizes, not screen tokens. */
    private companion object {
        const val PAGE_W = 595
        const val PAGE_H = 842
        const val LEFT = 64f
        const val WIDTH = PAGE_W - 2 * LEFT
        const val TOP = 64f
        const val BOTTOM = PAGE_H - 64f
        const val TITLE = 24f
        const val LEAD_TITLE = 30f
        const val BODY = 11f
        const val LEAD_BODY = 17.5f
        const val SMALL = 9f
        const val LEAD_SMALL = 13f
        const val GAP = 8f
        const val INDENT = 18f
        const val PICTURE_GAP = 6f
        const val BLEED = 6f
        const val COVER_SHARE = 0.7f
        const val COVER_MAX_H = 260f
        const val INSET_SHARE = 0.62f
        const val IMAGE_MAX_H = 420f
        const val SLANT = -0.22f
        const val NO_LIGATURES = "'liga' 0, 'clig' 0, 'dlig' 0"
        const val POINTS_PER_INCH = 72f
        const val DPI = 200f
        const val MAX_PIXELS = 1300f
    }
}
