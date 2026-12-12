package io.github.akileshd.communis.feature.export

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.akileshd.communis.core.common.UuidIdGenerator
import io.github.akileshd.communis.core.database.MutableClock
import io.github.akileshd.communis.core.database.SandboxContext
import io.github.akileshd.communis.core.database.inMemoryEncryptedDb
import io.github.akileshd.communis.core.database.repository.RoomEntryRepository
import io.github.akileshd.communis.core.database.repository.RoomImageRefRepository
import io.github.akileshd.communis.core.storage.AppImageStore
import io.github.akileshd.communis.core.storage.ImportImageResult
import io.github.akileshd.communis.domain.model.EntryContent
import io.github.akileshd.communis.domain.model.ImageSource
import io.github.akileshd.communis.domain.model.ImageToken
import io.github.akileshd.communis.domain.text.BodyTokens
import io.github.akileshd.communis.feature.export.data.EntryPdfWriter
import io.github.akileshd.communis.feature.export.domain.PdfContent
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The PDF as another app would open it (DECISIONS.md #161): real fonts, pictures and pages, in a sandbox. */
@RunWith(AndroidJUnit4::class)
class EntryPdfWriterTest {
    private val db = inMemoryEncryptedDb()
    private val ids = UuidIdGenerator()
    private val sandbox = SandboxContext("pdf")
    private val refs = RoomImageRefRepository(db, MutableClock(), ids)
    private val entries = RoomEntryRepository(db, MutableClock(), ids)
    private val images = AppImageStore(sandbox, refs, ids, Dispatchers.IO)
    private val writer = EntryPdfWriter(sandbox, images, Dispatchers.IO)

    @After fun tearDown() {
        db.close()
        sandbox.delete()
    }

    private suspend fun picture(w: Int, h: Int, colour: Int): String {
        val file = images.newImportFile()
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(colour) }.let { b -> file.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        return (images.importFile(file, ImageSource.DEVICE) as ImportImageResult.Success).image.id
    }

    private suspend fun pages(title: String?, body: String, cover: String? = null): List<Bitmap> {
        val entry = entries.create(EntryContent(title, body, LocalDate.of(2026, 12, 12), coverImageId = cover))
        val file = File(sandbox.cacheDir, "out.pdf")
        file.outputStream().use { writer.write(PdfContent.of(entry, refs.inline(BodyTokens.imageIds(body)), emptyMap()), it) }
        assertEquals("%PDF", file.inputStream().use { String(it.readNBytes(4)) })
        return PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { pdf ->
            (0 until pdf.pageCount).map { i ->
                pdf.openPage(i).use { p ->
                    assertEquals(595 to 842, p.width to p.height)
                    Bitmap.createBitmap(p.width, p.height, Bitmap.Config.ARGB_8888).also {
                        it.eraseColor(Color.WHITE)
                        p.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }
            }
        }
    }

    private fun Bitmap.count(match: (Int) -> Boolean): Int {
        val px = IntArray(width * height)
        getPixels(px, 0, width, 0, 0, width, height)
        return px.count(match)
    }

    private fun Bitmap.inked() = count { Color.red(it) < 200 && Color.green(it) < 200 && Color.blue(it) < 200 }

    private fun near(colour: Int): (Int) -> Boolean = {
        kotlin.math.abs(Color.red(it) - Color.red(colour)) + kotlin.math.abs(Color.green(it) - Color.green(colour)) + kotlin.math.abs(Color.blue(it) - Color.blue(colour)) < 24
    }

    @Test fun aShortEntryIsOnePageWithTextInsideTheMargins() = runBlocking<Unit> {
        val page = pages("Perfect Days", "Next time is next time.\n\n> Now is now.\n\n- tapes\n- **trees** and _light_").single()
        assertTrue(page.inked() > 500)
        for (x in 0 until 50) for (y in 0 until page.height) assertEquals("margin at $x,$y", Color.WHITE, page.getPixel(x, y))
    }

    @Test fun longTextRunsOverPagesWithoutLosingAny() = runBlocking<Unit> {
        val para = "It was the good kind of quiet, the kind you only notice afterwards, when you are home with cold hands. ".repeat(6).trim()
        val one = pages(null, para)
        val many = pages(null, List(12) { para }.joinToString("\n\n"))
        assertEquals(1, one.size)
        assertTrue("pages: ${many.size}", many.size >= 3)
        many.forEach { p -> for (y in p.height - 50 until p.height) for (x in 0 until p.width) assertEquals(Color.WHITE, p.getPixel(x, y)) }
        // The same amount of ink per paragraph, so no line was cut or dropped (the date line aside).
        val perParagraph = one.sumOf { it.inked() }.toDouble()
        assertEquals(perParagraph * 12, many.sumOf { it.inked() }.toDouble(), perParagraph)
    }

    @Test fun picturesPrintWhereTheyStandAndTheCoverComesFirst() = runBlocking<Unit> {
        val red = Color.rgb(200, 40, 40)
        val green = Color.rgb(40, 160, 60)
        val blue = Color.rgb(40, 60, 200)
        val cover = picture(800, 600, red)
        val a = picture(900, 600, green)
        val b = picture(600, 900, blue)
        val body = "text\n${BodyTokens.imageToken(ImageToken(a, caption = "both"))}\n${BodyTokens.imageToken(ImageToken(b))}"
        val all = pages("T", body, cover)
        assertTrue(all[0].count(near(red)) > 20_000)
        val green1 = all.sumOf { it.count(near(green)) }.toDouble()
        val blue1 = all.sumOf { it.count(near(blue)) }.toDouble()
        assertTrue(green1 > 10_000 && blue1 > 5_000)
        // Same height side by side: areas follow the shapes (1.5 to 0.667).
        assertEquals(2.25, green1 / blue1, 0.1)
    }
}
