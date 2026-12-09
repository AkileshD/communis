package io.github.akileshd.communis.core.storage

import io.github.akileshd.communis.domain.repository.ImageRefRepository
import java.io.IOException
import java.time.Clock
import java.time.Duration
import javax.inject.Inject
import kotlinx.coroutines.CancellationException

/**
 * Startup sweep for orphaned images (DECISIONS.md #96, #99). If the app dies between storing an
 * image and saving its entry, a ref and/or file can be left behind. Removes refs no entry uses and
 * files no ref names, only when older than [GRACE] so an import in progress is never touched.
 */
class OrphanImageSweeper @Inject constructor(
    private val refs: ImageRefRepository,
    private val images: ImageStore,
    private val clock: Clock,
) {
    sealed interface Result {
        data class Swept(val refs: Int, val files: Int) : Result

        /** Nothing user-visible depends on the sweep; the next start tries again. [cause] is never logged with content. */
        data class Failed(val cause: Exception) : Result
    }

    suspend fun sweep(): Result = try {
        val before = clock.instant() - GRACE
        val orphanRefs = refs.deleteUnreferencedCreatedBefore(before)
        images.delete(orphanRefs)
        val strayFiles = images.deleteStrayFiles(refs.allIds(), before)
        Result.Swept(orphanRefs.size, strayFiles)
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
