package io.github.akileshd.communis.feature.editor.domain

import io.github.akileshd.communis.core.storage.ImageStore
import io.github.akileshd.communis.core.storage.ImportImageResult
import io.github.akileshd.communis.domain.model.Entry
import io.github.akileshd.communis.domain.model.EntryContent
import io.github.akileshd.communis.domain.model.ImageSource
import io.github.akileshd.communis.domain.model.UpdateEntryResult
import io.github.akileshd.communis.domain.repository.EntryRepository
import io.github.akileshd.communis.domain.repository.ImageRefRepository
import java.time.LocalDate
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

/** The cover the user picked in the save sheet. */
sealed interface CoverChoice {
    /** Editing only: keep whatever the entry has now. */
    data object Keep : CoverChoice

    /** The designed default cover (DECISIONS.md #63). */
    data object Default : CoverChoice

    /** A content Uri from the Photo Picker. */
    data class Picked(val uri: String) : CoverChoice
}

data class SaveRequest(
    /** Null creates a new entry. */
    val entryId: String?,
    val draftId: String?,
    val title: String?,
    val body: String,
    val experiencedOn: LocalDate,
    val cover: CoverChoice,
)

sealed interface SaveEntryResult {
    data class Saved(val entryId: String) : SaveEntryResult
    data object ImageUnsupported : SaveEntryResult
    data object ImageTooLarge : SaveEntryResult
    data object ImageFailed : SaveEntryResult
    data object EntryMissing : SaveEntryResult

    /** The database write failed; the draft is untouched. */
    data class Failed(val cause: Throwable) : SaveEntryResult
}

/**
 * Save flow: import the picked image (if any), write the entry and consume its draft in one
 * transaction, then delete image files nothing uses any more. On failure, a freshly imported
 * image is removed again so no orphan is left behind.
 */
class SaveEntry @Inject constructor(
    private val entries: EntryRepository,
    private val imageRefs: ImageRefRepository,
    private val images: ImageStore,
) {
    suspend operator fun invoke(request: SaveRequest): SaveEntryResult {
        val existing: Entry? = request.entryId?.let { entries.getEntry(it) ?: return SaveEntryResult.EntryMissing }
        var importedId: String? = null
        val (coverId, accent) = when (val cover = request.cover) {
            CoverChoice.Keep -> existing?.coverImageId to existing?.accentColor
            CoverChoice.Default -> null to null
            is CoverChoice.Picked -> when (val r = images.import(cover.uri, ImageSource.DEVICE)) {
                is ImportImageResult.Success -> {
                    importedId = r.image.id
                    r.image.id to r.accentColor
                }
                ImportImageResult.Unsupported -> return SaveEntryResult.ImageUnsupported
                ImportImageResult.TooLarge -> return SaveEntryResult.ImageTooLarge
                is ImportImageResult.Failed -> return SaveEntryResult.ImageFailed
            }
        }
        val content = EntryContent(
            title = request.title,
            body = request.body,
            experiencedOn = request.experiencedOn,
            coverImageId = coverId,
            defaultCoverKey = existing?.defaultCoverKey,
            accentColor = accent,
        )
        return try {
            if (existing == null) {
                SaveEntryResult.Saved(entries.create(content, request.draftId).id)
            } else {
                when (val r = entries.update(existing.id, content, request.draftId)) {
                    is UpdateEntryResult.Updated -> {
                        images.delete(r.orphanedImageIds)
                        SaveEntryResult.Saved(r.entry.id)
                    }
                    UpdateEntryResult.NotFound -> {
                        importedId?.let { discardImport(it) }
                        SaveEntryResult.EntryMissing
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: RuntimeException) {
            importedId?.let { discardImport(it) }
            SaveEntryResult.Failed(e)
        }
    }

    private suspend fun discardImport(id: String) {
        if (imageRefs.deleteIfUnreferenced(id)) images.delete(listOf(id))
    }
}
