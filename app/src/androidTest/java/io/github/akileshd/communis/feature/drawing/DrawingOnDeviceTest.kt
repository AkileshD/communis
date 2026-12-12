package io.github.akileshd.communis.feature.drawing

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.akileshd.communis.core.common.UuidIdGenerator
import io.github.akileshd.communis.core.database.MutableClock
import io.github.akileshd.communis.core.database.SandboxContext
import io.github.akileshd.communis.core.database.inMemoryEncryptedDb
import io.github.akileshd.communis.core.database.repository.RoomAudioRepository
import io.github.akileshd.communis.core.database.repository.RoomDrawingRepository
import io.github.akileshd.communis.core.database.repository.RoomEntryRepository
import io.github.akileshd.communis.core.database.repository.RoomImageRefRepository
import io.github.akileshd.communis.core.designsystem.DrawingColors
import io.github.akileshd.communis.core.storage.AppImageStore
import io.github.akileshd.communis.core.storage.ImportImageResult
import io.github.akileshd.communis.core.storage.audio.AppAudioStore
import io.github.akileshd.communis.core.storage.drawing.AppDrawingRenderer
import io.github.akileshd.communis.core.storage.drawing.AppDrawingStore
import io.github.akileshd.communis.domain.model.DrawPage
import io.github.akileshd.communis.domain.model.DrawingContent
import io.github.akileshd.communis.domain.model.EntryContent
import io.github.akileshd.communis.domain.model.ImageSource
import io.github.akileshd.communis.domain.model.ImageToken
import io.github.akileshd.communis.domain.model.Stroke
import io.github.akileshd.communis.domain.text.BodyTokens
import io.github.akileshd.communis.domain.usecase.EntryDeletion
import io.github.akileshd.communis.feature.drawing.domain.SaveDrawing
import java.io.File
import java.time.LocalDate
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Drawings with real files, the real renderer and the encrypted database, in a sandbox (DECISIONS.md #142). */
@RunWith(AndroidJUnit4::class)
class DrawingOnDeviceTest {
    private val db = inMemoryEncryptedDb()
    private val clock = MutableClock()
    private val ids = UuidIdGenerator()
    private val sandbox = SandboxContext("drawings")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val refs = RoomImageRefRepository(db, clock, ids)
    private val entries = RoomEntryRepository(db, clock, ids)
    private val drawings = RoomDrawingRepository(db, clock)
    private val images = AppImageStore(sandbox, refs, ids, Dispatchers.IO)
    private val files = AppDrawingStore(sandbox, Dispatchers.IO)
    private val save = SaveDrawing(drawings, files, AppDrawingRenderer(images, Dispatchers.IO), images, refs)

    @After fun tearDown() {
        scope.cancel()
        db.close()
        sandbox.delete()
    }

    /** A bold line across the middle of the page. */
    private fun across(color: Int) = Stroke(color, 0.1f, floatArrayOf(0.1f, 0.5f, 0.5f, 0.5f, 0.9f, 0.5f))

    private fun shown(id: String): Bitmap = requireNotNull(BitmapFactory.decodeFile(images.fileFor(id).path))

    private fun assertColour(want: Int, got: Int) =
        listOf(Color.red(want) - Color.red(got), Color.green(want) - Color.green(got), Color.blue(want) - Color.blue(got))
            .forEach { assertTrue("${Integer.toHexString(want)} vs ${Integer.toHexString(got)}", abs(it) <= 8) }

    private fun fileCount(dir: String) = File(sandbox.filesDir, dir).listFiles().orEmpty().size

    @Test fun strokesSurviveTheRoundTripOnDisk() = runBlocking<Unit> {
        val id = ids.newId()
        val content = DrawingContent(DrawPage.Image, List(200) { across(it % 7) })
        files.write(id, content)
        assertEquals(content, files.read(id))
        files.write(id, DrawingContent(DrawPage.Paper, emptyList()))
        assertEquals(0, files.read(id)?.strokes?.size)
        assertEquals("no temp file left", 1, fileCount(AppDrawingStore.DRAWINGS_DIR))
        files.fileFor(id).appendBytes(byteArrayOf(0))
        assertNull("trailing bytes are refused", files.read(id))
        assertNull(files.read(ids.newId()))
    }

    @Test fun aBlankPageRendersItsColourAndStrokes() = runBlocking<Unit> {
        val id = ids.newId()
        val saved = requireNotNull(save(id, null, 0.75f, DrawingContent(DrawPage.Paper, listOf(across(DrawingColors.MARIGOLD)))))
        val ref = requireNotNull(refs.get(saved.renderImageId))
        assertEquals(ImageSource.DRAWING, ref.source)
        assertEquals(1920 to 2560, ref.width to ref.height)
        val b = shown(saved.renderImageId)
        assertColour(DrawingColors.Paper.toArgb(), b.getPixel(b.width / 2, b.height / 4))
        assertColour(DrawingColors.on(DrawingColors.MARIGOLD, DrawPage.Paper).toArgb(), b.getPixel(b.width / 2, b.height / 2))
        assertEquals("the render's import file is gone", 0, File(sandbox.cacheDir, "import").listFiles().orEmpty().size)
    }

    @Test fun drawingOnAPhotoLeavesItUntouchedAndReEditingReplacesOnlyTheRender() = runBlocking<Unit> {
        val source = images.newImportFile()
        Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(30, 120, 200)) }
            .let { b -> source.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        val photo = (images.importFile(source, ImageSource.DEVICE) as ImportImageResult.Success).image
        val before = images.fileFor(photo.id).readBytes()
        val id = ids.newId()
        val first = requireNotNull(save(id, photo.id, 800f / 600f, DrawingContent(DrawPage.Image, listOf(across(DrawingColors.PAPER)))))
        val b = shown(first.renderImageId)
        assertEquals(800 to 600, b.width to b.height)
        assertColour(Color.rgb(30, 120, 200), b.getPixel(400, 60))
        assertColour(DrawingColors.Paper.toArgb(), b.getPixel(400, 300))
        // Shown in one entry's body and as another's cover.
        val inBody = entries.create(EntryContent("A", BodyTokens.imageToken(ImageToken(id)), LocalDate.of(2026, 12, 1)))
        val asCover = entries.create(EntryContent("B", "b", LocalDate.of(2026, 12, 1), coverImageId = first.renderImageId))

        val second = requireNotNull(save(id, photo.id, 800f / 600f, DrawingContent(DrawPage.Image, emptyList())))
        assertTrue(second.renderImageId != first.renderImageId)
        assertFalse("the old render is gone", images.fileFor(first.renderImageId).exists())
        assertNull(refs.get(first.renderImageId))
        assertEquals(second.renderImageId, entries.getEntry(asCover.id)?.coverImageId)
        assertEquals(setOf(second.renderImageId, photo.id), db.imageRefDao().imageIdsForEntry(inBody.id).toSet())
        assertEquals(id, drawings.byRender(second.renderImageId)?.id)
        assertTrue("the photo is byte-for-byte the same", before.contentEquals(images.fileFor(photo.id).readBytes()))
    }

    @Test fun deletingAnEntryRemovesItsDrawingFilesAfterTheUndoWindow() = runBlocking<Unit> {
        val id = ids.newId()
        requireNotNull(save(id, null, 0.75f, DrawingContent(DrawPage.Night, listOf(across(1)))))
        val e = entries.create(EntryContent("T", BodyTokens.imageToken(ImageToken(id)), LocalDate.of(2026, 12, 1)))
        val audio = AppAudioStore(sandbox, RoomAudioRepository(db, clock, ids), ids, Dispatchers.IO)
        val deletion = EntryDeletion(entries, images, audio, files, { 400L }, scope)
        // Undone in time: everything stays.
        deletion.request(e.id, e.title)
        deletion.undo(e.id)
        delay(700)
        assertTrue(files.fileFor(id).exists())
        deletion.request(e.id, e.title)
        delay(100)
        assertTrue("kept during the undo window", files.fileFor(id).exists())
        val end = System.currentTimeMillis() + 5_000
        while (files.fileFor(id).exists() && System.currentTimeMillis() < end) delay(50)
        assertFalse(files.fileFor(id).exists())
        assertNull(drawings.get(id))
        assertTrue(refs.allIds().isEmpty())
        assertEquals(0, fileCount(AppImageStore.IMAGES_DIR))
    }

    @Test fun unusedDrawingsAreSweptAndUsedOnesKept() = runBlocking<Unit> {
        val used = ids.newId()
        val loose = ids.newId()
        listOf(used, loose).forEach { requireNotNull(save(it, null, 0.75f, DrawingContent(DrawPage.Paper, listOf(across(0))))) }
        entries.create(EntryContent("T", BodyTokens.imageToken(ImageToken(used)), LocalDate.of(2026, 12, 1)))
        val later = clock.now.plusSeconds(7200)
        assertEquals(listOf(loose), drawings.deleteUnreferencedCreatedBefore(later))
        assertEquals(1, refs.deleteUnreferencedCreatedBefore(later).size)
        assertEquals(setOf(used), drawings.allIds())
        assertTrue(drawings.deleteUnreferencedCreatedBefore(later).isEmpty())
    }
}
