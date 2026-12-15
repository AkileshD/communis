package io.github.akileshd.communis.core.storage

import io.github.akileshd.communis.core.common.ProcessStart
import io.github.akileshd.communis.core.storage.audio.AudioStore
import io.github.akileshd.communis.core.storage.camera.CameraFiles
import io.github.akileshd.communis.domain.repository.AudioRepository
import io.github.akileshd.communis.core.storage.drawing.DrawingStore
import io.github.akileshd.communis.domain.repository.DrawingRepository
import io.github.akileshd.communis.domain.repository.ImageRefRepository
import java.io.IOException
import java.time.Clock
import java.time.Duration
import javax.inject.Inject
import kotlinx.coroutines.CancellationException

/**
 * Startup sweep for orphaned images and voice notes (DECISIONS.md #96, #99, #123). If the app dies between storing an
 * image and saving its entry, a ref and/or file can be left behind. Removes refs no entry uses and
 * files no ref names, only when older than [GRACE] so an import in progress is never touched.
 * Import-folder files are removed when they predate this process (cold start sweep, #110).
 */
class OrphanImageSweeper @Inject constructor(
    private val refs: ImageRefRepository,
    private val images: ImageStore,
    private val audioRefs: AudioRepository,
    private val audio: AudioStore,
    private val camera: CameraFiles,
    private val drawingRefs: DrawingRepository,
    private val drawings: DrawingStore,
    private val clock: Clock,
    /** Held by a backup export or import (#198 a); then this start's sweep is skipped. */
    private val gate: SweepGate = SweepGate(),
    private val processStart: ProcessStart,
) {
    sealed interface Result {
        data class Swept(val refs: Int, val files: Int, val audioRefs: Int = 0, val audioFiles: Int = 0) : Result

        /** Nothing user-visible depends on the sweep; the next start tries again. [cause] is never logged with content. */
        data class Failed(val cause: Exception) : Result

        /** A backup is running; the next start sweeps. */
        data object Skipped : Result
    }

    suspend fun sweep(): Result {
        if (!gate.mutex.tryLock()) return Result.Skipped
        return try {
            sweepNow()
        } finally {
            gate.mutex.unlock()
        }
    }

    private suspend fun sweepNow(): Result = try {
        val before = clock.instant() - GRACE
        // Drawings first (#142): an unused one still holds its render and base, which the next step frees.
        drawings.delete(drawingRefs.deleteUnreferencedCreatedBefore(before))
        drawings.deleteStrayFiles(drawingRefs.allIds(), before)
        val orphanRefs = refs.deleteUnreferencedCreatedBefore(before)
        images.delete(orphanRefs)
        // Import temp files (incl. a pending share nobody took) can't outlive their process (#110).
        val strayFiles = images.deleteStrayFiles(refs.allIds(), before, processStart.instant())
        // Camera captures (#141). The 1 h grace matters: after process death the camera app's photo is
        // older than this process, and the restored editor is about to import it.
        camera.deleteOlderThan(before)
        // Voice notes (#123): same rules; ownership comes from the cross-refs, never from bodies (#126).
        val orphanAudio = audioRefs.deleteUnreferencedCreatedBefore(before)
        audio.delete(orphanAudio)
        val strayAudio = audio.deleteStrayFiles(audioRefs.allIds(), before)
        Result.Swept(orphanRefs.size, strayFiles, orphanAudio.size, strayAudio)
    } catch (e: CancellationException) {
        throw e
    } catch (e: IOException) {
        Result.Failed(e)
    } catch (e: RuntimeException) {
        // Database errors (SQLCipher's exceptions are runtime exceptions).
        Result.Failed(e)
    }

    companion object {
        val GRACE: Duration = Duration.ofHours(1)
    }
}
