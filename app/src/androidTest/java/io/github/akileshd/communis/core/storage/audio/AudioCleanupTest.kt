package io.github.akileshd.communis.core.storage.audio

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.akileshd.communis.core.common.UuidIdGenerator
import io.github.akileshd.communis.core.database.MutableClock
import io.github.akileshd.communis.core.database.SandboxContext
import io.github.akileshd.communis.core.database.inMemoryEncryptedDb
import io.github.akileshd.communis.core.database.repository.RoomAudioRepository
import io.github.akileshd.communis.core.database.repository.RoomDrawingRepository
import io.github.akileshd.communis.core.database.repository.RoomEntryRepository
import io.github.akileshd.communis.core.database.repository.RoomImageRefRepository
import io.github.akileshd.communis.core.storage.AppImageStore
import io.github.akileshd.communis.core.storage.OrphanImageSweeper
import io.github.akileshd.communis.core.storage.camera.AppCameraFiles
import io.github.akileshd.communis.core.storage.drawing.AppDrawingStore
import io.github.akileshd.communis.domain.model.EntryContent
import io.github.akileshd.communis.domain.text.BodyTokens
import io.github.akileshd.communis.domain.usecase.EntryDeletion
import io.github.akileshd.communis.testaudio.TestAudioFiles
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Audio files never outlive what uses them (DECISIONS.md #123, #126). */
@RunWith(AndroidJUnit4::class)
class AudioCleanupTest {
    private val db = inMemoryEncryptedDb()
    private val clock = MutableClock()
    private val audioRefs = RoomAudioRepository(db, clock, UuidIdGenerator())
    private val imageRefs = RoomImageRefRepository(db, clock, UuidIdGenerator())
    private val entries = RoomEntryRepository(db, clock, UuidIdGenerator())
    private val sandbox = SandboxContext("audio-cleanup")
    private val store = AppAudioStore(sandbox, audioRefs, UuidIdGenerator(), Dispatchers.IO)
    private val images = AppImageStore(sandbox, imageRefs, UuidIdGenerator(), Dispatchers.IO)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val made = mutableListOf<String>()

    @After fun tearDown() {
        scope.cancel()
        db.close()
        sandbox.delete()
    }

    private fun shared(): String = runBlocking {
        val f = File(sandbox.cacheDir, "import/cleanup-${made.size}.m4a").apply { parentFile?.mkdirs() }
        TestAudioFiles.m4a(f, 1_000, 44_100, 1, false)
        val r = store.importShared(f) {} as AudioImportResult.Success
        r.audio.id.also(made::add)
    }

    @Test fun sweepRemovesUnreferencedAudioAndStrayFilesAfterTheGrace() = runBlocking {
        val used = shared()
        val orphan = shared()
        entries.create(EntryContent("T", BodyTokens.voiceToken(used), LocalDate.of(2026, 1, 1)))
        val stray = File(sandbox.filesDir, "audio/00000000-0000-4000-8000-00000000beef").apply { writeBytes(byteArrayOf(1)) }
        // Older than the sweep's cutoff on the test clock (after the 2 h advance below, minus the 1 h grace).
        stray.setLastModified(clock.now.toEpochMilli() - 3600_000L)
        val sweeper = OrphanImageSweeper(imageRefs, images, audioRefs, store, AppCameraFiles(sandbox, UuidIdGenerator(), Dispatchers.IO), RoomDrawingRepository(db, clock), AppDrawingStore(sandbox, Dispatchers.IO), clock) { clock.now }

        val early = sweeper.sweep() as OrphanImageSweeper.Result.Swept
        assertEquals("inside the grace time nothing goes", 0, early.audioRefs)
        assertTrue(store.fileFor(orphan).exists())

        clock.advance(2 * 3600)
        val swept = sweeper.sweep() as OrphanImageSweeper.Result.Swept
        assertEquals(1, swept.audioRefs)
        assertFalse(store.fileFor(orphan).exists())
        assertNull(audioRefs.get(orphan))
        assertFalse(stray.exists())
        assertTrue(store.fileFor(used).exists())
        assertTrue(audioRefs.get(used) != null)
    }

    @Test fun deletingAnEntryRemovesItsAudioAfterTheUndoWindow() = runBlocking {
        val id = shared()
        val e = entries.create(EntryContent("T", "x\n${BodyTokens.voiceToken(id)}", LocalDate.of(2026, 1, 1)))
        val deletion = EntryDeletion(entries, images, store, AppDrawingStore(sandbox, Dispatchers.IO), { 300L }, scope)
        deletion.request(e.id, e.title)
        Thread.sleep(100)
        assertTrue("kept during the undo window", store.fileFor(id).exists())
        val end = System.currentTimeMillis() + 5_000
        while (store.fileFor(id).exists() && System.currentTimeMillis() < end) Thread.sleep(50)
        assertFalse(store.fileFor(id).exists())
        assertNull(audioRefs.get(id))
        assertNull(entries.getEntry(e.id))
    }

    @Test fun undoKeepsTheAudio() = runBlocking {
        val id = shared()
        val e = entries.create(EntryContent("T", BodyTokens.voiceToken(id), LocalDate.of(2026, 1, 1)))
        val deletion = EntryDeletion(entries, images, store, AppDrawingStore(sandbox, Dispatchers.IO), { 300L }, scope)
        deletion.request(e.id, e.title)
        deletion.undo(e.id)
        Thread.sleep(800)
        assertTrue(store.fileFor(id).exists())
        assertTrue(entries.getEntry(e.id) != null)
    }
}
