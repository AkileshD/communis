package io.github.akileshd.communis.domain.usecase

import io.github.akileshd.communis.core.common.AccessibleTimeout
import io.github.akileshd.communis.core.common.ApplicationScope
import io.github.akileshd.communis.core.storage.ImageStore
import io.github.akileshd.communis.core.storage.audio.AudioStore
import io.github.akileshd.communis.core.storage.drawing.DrawingStore
import io.github.akileshd.communis.domain.model.DeleteEntryResult
import io.github.akileshd.communis.domain.repository.EntryRepository
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Delete with undo (DECISIONS.md #94, #98). A requested delete hides the entry everywhere at once
 * ([hidden]) and shows an undo snackbar ([lastRequest]); the real delete runs [UNDO_WINDOW_MS] later
 * on the application scope, so leaving the screen doesn't cancel it. Undo just un-hides. If the
 * process dies inside the window, the entry simply stays (never the other way round).
 */
@Singleton
class EntryDeletion @Inject constructor(
    private val entries: EntryRepository,
    private val images: ImageStore,
    private val audio: AudioStore,
    private val drawings: DrawingStore,
    private val timeout: AccessibleTimeout,
    @ApplicationScope private val scope: CoroutineScope,
) {
    /** What the undo snackbar is about; null when there is nothing to undo. */
    data class Request(val entryId: String, val title: String?)

    private val _hidden = MutableStateFlow<Set<String>>(emptySet())

    /** Entries waiting to be deleted: lists filter these out. */
    val hidden: StateFlow<Set<String>> = _hidden.asStateFlow()

    private val _lastRequest = MutableStateFlow<Request?>(null)
    val lastRequest: StateFlow<Request?> = _lastRequest.asStateFlow()

    sealed interface Failure {
        val entryId: String

        data class NotDeleted(override val entryId: String, val cause: Exception) : Failure
        data class FilesLeft(override val entryId: String, val cause: Exception) : Failure
    }

    private val _failure = MutableStateFlow<Failure?>(null)

    /** Last delete that went wrong, for a one-off message; [clearFailure] after showing it. */
    val failure: StateFlow<Failure?> = _failure.asStateFlow()

    fun clearFailure() {
        _failure.value = null
    }

    private val jobs = mutableMapOf<String, Job>()

    fun request(entryId: String, title: String?) {
        _hidden.update { it + entryId }
        _lastRequest.value = Request(entryId, title)
        // Longer when accessibility settings ask for more time to act (#106).
        val window = timeout.forActionMessage(UNDO_WINDOW_MS)
        val job = scope.launch {
            delay(window)
            commit(entryId)
        }
        synchronized(jobs) { jobs.put(entryId, job) }?.cancel()
    }

    /** The undo bar's close button: no undo wanted, so delete now instead of waiting. */
    fun deleteNow(entryId: String) {
        _lastRequest.update { if (it?.entryId == entryId) null else it }
        val pending = synchronized(jobs) { jobs.remove(entryId) } ?: return
        pending.cancel()
        scope.launch { commit(entryId) }
    }

    fun undo(entryId: String) {
        _hidden.update { it - entryId }
        _lastRequest.update { if (it?.entryId == entryId) null else it }
        synchronized(jobs) { jobs.remove(entryId) }?.cancel()
    }

    /** The snackbar went away without undo: keep the pending delete, just stop offering undo for it. */
    fun dismiss(entryId: String) {
        _lastRequest.update { if (it?.entryId == entryId) null else it }
    }

    private suspend fun commit(entryId: String) {
        try {
            val result = entries.delete(entryId)
            if (result is DeleteEntryResult.Deleted) {
                images.delete(result.orphanedImageIds)
                audio.delete(result.orphanedAudioIds)
                drawings.delete(result.orphanedDrawingIds)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            // The entry row is gone; only file cleanup failed. The startup sweep removes the file later.
            _failure.value = Failure.FilesLeft(entryId, e)
        } catch (e: RuntimeException) {
            // Database error: the entry shows again and the user is told.
            _failure.value = Failure.NotDeleted(entryId, e)
        } finally {
            synchronized(jobs) { jobs.remove(entryId) }
            _hidden.update { it - entryId }
        }
        _lastRequest.update { if (it?.entryId == entryId) null else it }
    }

    companion object {
        /** Base window; [AccessibleTimeout] can lengthen it (#100, #106). */
        const val UNDO_WINDOW_MS = 8_000L
    }
}
