package io.github.akileshd.communis.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.akileshd.communis.core.common.UuidIdGenerator
import io.github.akileshd.communis.core.database.repository.RoomAudioRepository
import io.github.akileshd.communis.core.database.repository.RoomDraftRepository
import io.github.akileshd.communis.core.database.repository.RoomEntryRepository
import io.github.akileshd.communis.domain.model.AudioSource
import io.github.akileshd.communis.domain.model.DeleteEntryResult
import io.github.akileshd.communis.domain.model.DraftContent
import io.github.akileshd.communis.domain.model.EntryContent
import io.github.akileshd.communis.domain.model.NewAudioRef
import io.github.akileshd.communis.domain.model.NewMarker
import io.github.akileshd.communis.domain.model.SaveDraftResult
import io.github.akileshd.communis.domain.model.UpdateEntryResult
import io.github.akileshd.communis.domain.text.BodyTokens
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Voice-note ownership and search on the encrypted database (DECISIONS.md #125, #126). */
@RunWith(AndroidJUnit4::class)
class AudioRepositoryTest {
    private val db = inMemoryEncryptedDb()
    private val clock = MutableClock()
    private val audio = RoomAudioRepository(db, clock, UuidIdGenerator())
    private val entries = RoomEntryRepository(db, clock, UuidIdGenerator())
    private val drafts = RoomDraftRepository(db, clock, UuidIdGenerator())

    @After fun tearDown() = db.close()

    private suspend fun note(vararg markers: NewMarker) =
        audio.add(NewAudioRef("audio/mp4", 1000, 60_000, listOf(0, 128, 400, -5), AudioSource.RECORDED), markers.toList())

    private fun content(body: String) = EntryContent("T", body, LocalDate.of(2026, 1, 1))

    private suspend fun entryRefs(entryId: String) = db.audioDao().audioIdsForEntry(entryId).toSet()

    @Test fun addStoresAClampedWaveformAndMarkers() = runTest {
        val ref = note(NewMarker(42_000, "  the twist "), NewMarker(99_000, null))
        assertEquals(listOf(0, 128, 255, 0), audio.get(ref.id)?.waveform)
        val markers = audio.observeNotes(listOf(ref.id)).first().getValue(ref.id).markers
        assertEquals(listOf(42_000L, 60_000L), markers.map { it.positionMs })
        assertEquals(listOf("the twist", null), markers.map { it.label })
    }

    @Test fun savingAnEntryOwnsItsVoiceNotesAndIndexesLabels() = runTest {
        val a = note(NewMarker(1_000, "the twist"))
        val unknown = "99999999-9999-4999-8999-999999999999"
        val body = "Saw it\n${BodyTokens.voiceToken(a.id)}\n${BodyTokens.voiceToken(unknown)}\nafter"
        val e = entries.create(content(body))
        assertEquals(setOf(a.id), entryRefs(e.id))
        assertEquals("Saw it\nafter\nthe twist", e.bodyPlain)
        assertEquals(listOf(e.id), entries.search("twist").first().map { it.id })
        assertFalse("in use", audio.deleteIfUnreferenced(a.id))
    }

    @Test fun renamingAMarkerReindexesWithoutTouchingUpdatedAt() = runTest {
        val a = note(NewMarker(1_000, "first"))
        val e = entries.create(content(BodyTokens.voiceToken(a.id)))
        val marker = audio.observeNotes(listOf(a.id)).first().getValue(a.id).markers.single()
        clock.advance(60)
        assertTrue(audio.renameMarker(marker.id, "lighthouse"))
        val after = entries.getEntry(e.id)
        assertEquals("lighthouse", after?.bodyPlain)
        assertEquals(e.updatedAt, after?.updatedAt)
        assertEquals(listOf(e.id), entries.search("lighthouse").first().map { it.id })
        assertTrue(entries.search("first").first().isEmpty())
        audio.addMarker(a.id, 2_000, "harbour")
        assertEquals(listOf(e.id), entries.search("harbour").first().map { it.id })
        audio.deleteMarker(marker.id)
        assertTrue(entries.search("lighthouse").first().isEmpty())
    }

    @Test fun updateReturnsDroppedAudioThatNothingElseUses() = runTest {
        val a = note()
        val b = note()
        val e = entries.create(content("${BodyTokens.voiceToken(a.id)}\n${BodyTokens.voiceToken(b.id)}"))
        val result = entries.update(e.id, content("x\n${BodyTokens.voiceToken(b.id)}")) as UpdateEntryResult.Updated
        assertEquals(listOf(a.id), result.orphanedAudioIds)
        assertEquals(null, audio.get(a.id))
        assertEquals(setOf(b.id), entryRefs(e.id))
    }

    @Test fun deleteReturnsTheEntrysAndItsDraftsAudio() = runTest {
        val a = note()
        val d = note()
        val e = entries.create(content(BodyTokens.voiceToken(a.id)))
        drafts.save(null, DraftContent(e.id, "T", "${BodyTokens.voiceToken(a.id)}\n${BodyTokens.voiceToken(d.id)}", LocalDate.of(2026, 1, 1)))
        val result = entries.delete(e.id) as DeleteEntryResult.Deleted
        assertEquals(setOf(a.id, d.id), result.orphanedAudioIds.toSet())
        assertTrue(audio.allIds().isEmpty())
    }

    @Test fun draftsOwnTheirVoiceNotesUntilDiscarded() = runTest {
        val a = note()
        val saved = drafts.save(null, DraftContent(null, null, BodyTokens.voiceToken(a.id), LocalDate.of(2026, 1, 1))) as SaveDraftResult.Saved
        assertFalse(audio.deleteIfUnreferenced(a.id))
        clock.advance(7200)
        assertTrue("sweep keeps audio a draft uses", audio.deleteUnreferencedCreatedBefore(clock.now).isEmpty())
        drafts.save(saved.draft.id, DraftContent(null, null, "no more voice", LocalDate.of(2026, 1, 1)))
        assertEquals(listOf(a.id), audio.deleteUnreferencedCreatedBefore(clock.now))
    }

    @Test fun sweepHonoursTheGraceTime() = runTest {
        val a = note()
        assertTrue(audio.deleteUnreferencedCreatedBefore(clock.now.minusSeconds(1)).isEmpty())
        assertEquals(listOf(a.id), audio.deleteUnreferencedCreatedBefore(clock.now.plusSeconds(1)))
    }
}
