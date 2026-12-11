package io.github.akileshd.communis.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.akileshd.communis.core.common.UuidIdGenerator
import io.github.akileshd.communis.core.database.entity.DrawingEntity
import io.github.akileshd.communis.core.database.repository.RoomDraftRepository
import io.github.akileshd.communis.core.database.repository.RoomEntryRepository
import io.github.akileshd.communis.core.database.repository.RoomImageRefRepository
import io.github.akileshd.communis.domain.model.DeleteEntryResult
import io.github.akileshd.communis.domain.model.DraftContent
import io.github.akileshd.communis.domain.model.EntryContent
import io.github.akileshd.communis.domain.model.ImageLayout
import io.github.akileshd.communis.domain.model.ImageSource
import io.github.akileshd.communis.domain.model.ImageToken
import io.github.akileshd.communis.domain.model.NewImageRef
import io.github.akileshd.communis.domain.model.SaveDraftResult
import io.github.akileshd.communis.domain.model.UpdateEntryResult
import io.github.akileshd.communis.domain.text.BodyTokens
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Image ownership through body cross-refs, captions in search, and the sweep (DECISIONS.md #136, #139). */
@RunWith(AndroidJUnit4::class)
class ImageCrossRefTest {
    private val db = inMemoryEncryptedDb()
    private val clock = MutableClock()
    private val entries = RoomEntryRepository(db, clock, UuidIdGenerator())
    private val drafts = RoomDraftRepository(db, clock, UuidIdGenerator())
    private val images = RoomImageRefRepository(db, clock, UuidIdGenerator())

    @After fun tearDown() = db.close()

    private suspend fun newImage(source: ImageSource = ImageSource.DEVICE) = images.add(NewImageRef(source, 900, 1200, "image/jpeg", 10)).id
    private fun token(id: String, caption: String? = null, layout: ImageLayout = ImageLayout.Auto) = BodyTokens.imageToken(ImageToken(id, layout, caption))
    private fun content(body: String) = EntryContent("T", body, LocalDate.of(2026, 12, 1))
    private val later: Instant get() = clock.now.plusSeconds(7200)

    @Test fun bodyImagesAreOwnedAndCaptionsAreSearchable() = runTest {
        val a = newImage(ImageSource.CAMERA)
        val e = entries.create(content("A walk\n" + token(a, "the lighthouse tower") + "\n" + token("99999999-9999-4999-8999-999999999999", "ghost")))
        assertEquals(listOf(a), db.imageRefDao().imageIdsForEntry(e.id))
        assertEquals("A walk\nthe lighthouse tower", e.bodyPlain)
        assertEquals(listOf(e.id), entries.search("lighthouse").first().map { it.id })
        assertTrue(entries.search("ghost").first().isEmpty())
        // A kept image is never swept, whatever its age.
        assertTrue(images.deleteUnreferencedCreatedBefore(later).isEmpty())
        assertFalse(images.deleteIfUnreferenced(a))
        // RESTRICT holds even against a direct delete.
        assertTrue(runCatching { db.openHelper.writableDatabase.execSQL("DELETE FROM image_refs WHERE id = '$a'") }.isFailure)
    }

    @Test fun anUnreferencedImageIsSwept() = runTest {
        val kept = newImage()
        val loose = newImage()
        entries.create(content(token(kept)))
        assertEquals(listOf(loose), images.deleteUnreferencedCreatedBefore(later))
        assertEquals(setOf(kept), images.allIds())
    }

    @Test fun takingAnImageOutOfTheBodyFreesIt() = runTest {
        val a = newImage()
        val b = newImage()
        val e = entries.create(content(token(a) + "\n" + token(b)))
        val r = entries.update(e.id, content("just " + "\n" + token(b))) as UpdateEntryResult.Updated
        assertEquals(listOf(a), r.orphanedImageIds)
        assertEquals(setOf(b), images.allIds())
    }

    @Test fun draftsOwnTheirImagesUntilSavedOrDiscarded() = runTest {
        val a = newImage()
        val saved = drafts.save(null, DraftContent(null, "x", "d\n" + token(a), LocalDate.of(2026, 12, 2))) as SaveDraftResult.Saved
        assertEquals(listOf(a), db.imageRefDao().imageIdsForDraft(saved.draft.id))
        assertTrue(images.deleteUnreferencedCreatedBefore(later).isEmpty())
        // Saving moves ownership to the entry in one transaction.
        val e = entries.create(content("d\n" + token(a)), saved.draft.id)
        assertEquals(listOf(a), db.imageRefDao().imageIdsForEntry(e.id))
        assertTrue(images.deleteUnreferencedCreatedBefore(later).isEmpty())
        // A discarded draft lets go.
        val other = newImage()
        val d2 = drafts.save(null, DraftContent(null, null, token(other), LocalDate.of(2026, 12, 2))) as SaveDraftResult.Saved
        drafts.discard(d2.draft.id)
        assertEquals(listOf(other), images.removeUnusedInline(listOf(other)).imageIds)
    }

    @Test fun drawingsKeepTheirRenderAndBaseAndGoWithTheEntry() = runTest {
        val base = newImage()
        val render = newImage(ImageSource.DRAWING)
        val drawingId = "dddddddd-dddd-4ddd-8ddd-dddddddddddd"
        db.drawingDao().insert(DrawingEntity(drawingId, base, render, 0.75f, drawingId, 4, clock.now, clock.now))
        val e = entries.create(content(token(drawingId, "sketch")))
        assertEquals(setOf(base, render), db.imageRefDao().imageIdsForEntry(e.id).toSet())
        assertEquals("sketch", e.bodyPlain)
        val shown = images.inline(listOf(drawingId)).getValue(drawingId)
        assertEquals(render, shown.imageId)
        assertEquals(base, shown.baseImageId)
        assertTrue(shown.drawing)
        assertTrue(images.deleteUnreferencedCreatedBefore(later).isEmpty())
        val gone = entries.delete(e.id) as DeleteEntryResult.Deleted
        assertEquals(listOf(drawingId), gone.orphanedDrawingIds)
        assertEquals(setOf(base, render), gone.orphanedImageIds.toSet())
        assertTrue(images.allIds().isEmpty())
        assertEquals(null, db.drawingDao().getById(drawingId))
    }
}
