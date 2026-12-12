package io.github.akileshd.communis.core.storage

import io.github.akileshd.communis.domain.model.ImageRef
import io.github.akileshd.communis.domain.model.ImageSource
import io.github.akileshd.communis.testing.FakeImageRefRepository
import io.github.akileshd.communis.domain.model.AudioSource
import io.github.akileshd.communis.domain.model.NewAudioRef
import io.github.akileshd.communis.testing.FakeAudioRepository
import io.github.akileshd.communis.testing.T0
import io.github.akileshd.communis.testing.FakeAudioStore
import io.github.akileshd.communis.testing.FakeCameraFiles
import io.github.akileshd.communis.testing.FakeDrawingRepository
import io.github.akileshd.communis.testing.FakeDrawingStore
import io.github.akileshd.communis.testing.FakeImageStore
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class OrphanImageSweeperTest {
    private val drawingStore = FakeDrawingStore()
    private val drawings = FakeDrawingRepository(FakeImageRefRepository())
    private val camera = FakeCameraFiles(java.io.File("/nonexistent/camera"))
    private val now = Instant.parse("2026-12-09T12:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val refs = FakeImageRefRepository()
    private val store = FakeImageStore(refs)

    private fun ref(id: String, age: Duration) =
        ImageRef(id, ImageSource.DEVICE, 10, 10, "image/jpeg", 1, now - age).also { refs.refs[id] = it }

    @Test fun removesOldOrphansOnly() = runTest {
        ref("used", Duration.ofDays(3))
        ref("orphan-old", Duration.ofHours(2))
        ref("orphan-new", Duration.ofMinutes(5)) // maybe an import in progress
        refs.referenced = { it == "used" }
        store.files += mapOf(
            "used" to now - Duration.ofDays(3),
            "orphan-old" to now - Duration.ofHours(2),
            "orphan-new" to now - Duration.ofMinutes(5),
            "no-ref-old" to now - Duration.ofDays(1),
            "no-ref-new" to now - Duration.ofMinutes(1),
        )
        val result = OrphanImageSweeper(refs, store, FakeAudioRepository(), FakeAudioStore(), camera, drawings, drawingStore, clock) { now - Duration.ofSeconds(30) }.sweep()
        assertEquals(OrphanImageSweeper.Result.Swept(refs = 1, files = 1), result)
        assertEquals(setOf("used", "orphan-new"), refs.refs.keys)
        assertEquals(listOf("orphan-old"), store.deleted)
        // orphan-old's file goes with its ref; no-ref-old is a stray file; recent files stay.
        assertEquals(setOf("used", "orphan-new", "no-ref-new"), store.files.keys)
    }

    /** A pending share copied in this process stays; anything from an earlier process goes at cold start. */
    @Test fun importFolderSweptByProcessStart() = runTest {
        val started = now - Duration.ofSeconds(30)
        store.importFiles += mapOf(
            "earlier-process" to started - Duration.ofSeconds(1),
            "this-process" to started + Duration.ofSeconds(5),
        )
        val result = OrphanImageSweeper(refs, store, FakeAudioRepository(), FakeAudioStore(), camera, drawings, drawingStore, clock) { started }.sweep()
        // Camera captures get the 1 h grace, not the process start: a restored editor may be importing one (#141).
        assertEquals(clock.instant() - OrphanImageSweeper.GRACE, camera.olderThan)
        assertEquals(OrphanImageSweeper.Result.Swept(refs = 0, files = 1), result)
        assertEquals(started, store.lastImportBefore)
        assertEquals(setOf("this-process"), store.importFiles.keys)
    }

    /** Voice notes follow the same rules: old unreferenced refs and old stray files go (#123). */
    @Test fun removesOldUnreferencedAudio() = runTest {
        val audioRefs = FakeAudioRepository()
        val audio = FakeAudioStore(audioRefs)
        val used = audioRefs.add(NewAudioRef("audio/mp4", 1, 1000, emptyList(), AudioSource.RECORDED), emptyList()).id
        val orphan = audioRefs.add(NewAudioRef("audio/mp4", 1, 1000, emptyList(), AudioSource.SHARED), emptyList()).id
        audioRefs.referenced = { it == used }
        audio.files += mapOf(used to T0, orphan to T0, "stray-old" to now - Duration.ofHours(2), "stray-new" to now - Duration.ofMinutes(1))
        // FakeAudioRepository stamps T0, which is more than the grace time before now.
        val result = OrphanImageSweeper(refs, store, audioRefs, audio, camera, drawings, drawingStore, clock) { now }.sweep()
        assertEquals(OrphanImageSweeper.Result.Swept(refs = 0, files = 0, audioRefs = 1, audioFiles = 1), result)
        assertEquals(setOf(used), audioRefs.refs.keys)
        assertEquals(listOf(orphan), audio.deleted)
        assertEquals(setOf(used, "stray-new"), audio.files.keys)
    }

    @Test fun unusedDrawingsGoWithTheirStrokesFilesAndUsedOnesStay() = runTest {
        val clock = Clock.fixed(T0.plusSeconds(7200), ZoneOffset.UTC)
        val refs = FakeImageRefRepository().apply { referenced = { it == "used" } }
        val repo = FakeDrawingRepository(refs)
        repo.create("used", null, "r1", 0.75f, 1)
        repo.create("loose", null, "r2", 0.75f, 1)
        OrphanImageSweeper(refs, FakeImageStore(refs), FakeAudioRepository(), FakeAudioStore(), camera, repo, drawingStore, clock) { clock.instant() }.sweep()
        assertEquals(listOf("loose"), drawingStore.deleted)
        assertEquals(setOf("used"), drawingStore.strayKnown)
    }
}
