package io.github.akileshd.communis.feature.editor.domain

import io.github.akileshd.communis.core.storage.ImageStore
import io.github.akileshd.communis.core.storage.ImportImageResult
import io.github.akileshd.communis.core.storage.audio.AudioStore
import io.github.akileshd.communis.core.storage.drawing.DrawingStore
import io.github.akileshd.communis.domain.details.EntryDetails
import io.github.akileshd.communis.domain.model.DraftCover
import io.github.akileshd.communis.domain.model.NewEntryRelations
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
    /** Keep the image already chosen: the draft's pending cover if any, else the entry's current one. */
    data object Keep : CoverChoice

    /** The designed default cover (DECISIONS.md #63). */
    data object Default : CoverChoice

    /** A content Uri from the Photo Picker or the clipboard. */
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
    /** An image already imported for this draft (share, paste, web; DECISIONS.md #111). */
    val draftCover: DraftCover? = null,
    /** A letter to later (#160). */
    val opensOn: LocalDate? = null,
    /** The Details row's marks (#166–#170). */
    val details: EntryDetails = EntryDetails.EMPTY,
    /** A new entry's link and Comfort pile choice (#175); ignored when updating. */
    val relations: NewEntryRelations = NewEntryRelations(),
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
    private val audio: AudioStore,
    private val drawings: DrawingStore,
) {
    suspend operator fun invoke(request: SaveRequest): SaveEntryResult {
        val existing: Entry? = request.entryId?.let { entries.getEntry(it) ?: return SaveEntryResult.EntryMissing }
        var importedId: String? = null
        val (coverId, accent) = when (val cover = request.cover) {
            CoverChoice.Keep -> request.draftCover?.let { it.imageId to it.accentColor }
                ?: (existing?.coverImageId to existing?.accentColor)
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
            opensOn = request.opensOn,
            details = request.details,
        )
        val result = try {
            if (existing == null) {
                SaveEntryResult.Saved(entries.create(content, request.draftId, request.relations).id)
            } else {
                when (val r = entries.update(existing.id, content, request.draftId)) {
                    is UpdateEntryResult.Updated -> {
                        images.delete(r.orphanedImageIds)
                        audio.delete(r.orphanedAudioIds)
                        drawings.delete(r.orphanedDrawingIds)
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
        // The draft (and its pending cover) is gone with the save; drop that image if it wasn't used.
        val pending = request.draftCover?.imageId
        if (result is SaveEntryResult.Saved && pending != null && pending != coverId) discardImport(pending)
        return result
    }

    private suspend fun discardImport(id: String) {
        // Also takes a drawing with it when [id] is its render (#142).
        val removed = imageRefs.removeUnusedInline(listOf(id))
        images.delete(removed.imageIds)
        drawings.delete(removed.drawingIds)
    }
}
