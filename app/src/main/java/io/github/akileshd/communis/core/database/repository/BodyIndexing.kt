package io.github.akileshd.communis.core.database.repository

import io.github.akileshd.communis.core.database.CommunisDatabase
import io.github.akileshd.communis.core.database.entity.DraftAudioCrossRef
import io.github.akileshd.communis.core.database.entity.DraftImageCrossRef
import io.github.akileshd.communis.core.database.entity.EntryAudioCrossRef
import io.github.akileshd.communis.core.database.entity.EntryImageCrossRef
import io.github.akileshd.communis.domain.details.EntryDetails
import io.github.akileshd.communis.domain.text.BodyTokens
import io.github.akileshd.communis.domain.text.PlainText

/**
 * Keeps a body's cross-refs and `bodyPlain` in step with its tokens (DECISIONS.md #125, #126,
 * #136, #139). Every function must run inside the caller's transaction.
 */
internal class BodyIndexing(db: CommunisDatabase) {
    private val audio = db.audioDao()
    private val images = db.imageRefDao()
    private val drawings = db.drawingDao()

    /** What a body owns: known voice ids, known image-token ids, and the image refs those name. */
    data class Owned(val voiceIds: List<String>, val tokenIds: List<String>, val imageIds: List<String>)

    suspend fun owned(body: String): Owned {
        val voiceIds = BodyTokens.voiceIds(body).let { ids ->
            if (ids.isEmpty()) ids else audio.existingIds(ids).toSet().let { known -> ids.filter { it in known } }
        }
        val tokenIds = BodyTokens.imageIds(body)
        if (tokenIds.isEmpty()) return Owned(voiceIds, emptyList(), emptyList())
        val plainImages = images.existingIds(tokenIds).toSet()
        val byDrawing = drawings.byIds(tokenIds).associateBy { it.id }
        val knownTokens = tokenIds.filter { it in plainImages || it in byDrawing }
        // A drawing token owns its render and its base photo (#139, #142).
        val imageIds = knownTokens.flatMap { id ->
            byDrawing[id]?.let { listOfNotNull(it.renderImageId, it.baseImageId) } ?: listOf(id)
        }.distinct()
        return Owned(voiceIds, knownTokens, imageIds)
    }

    /**
     * `bodyPlain` = plain body + the labels of the body's markers (token order, then position) +
     * the captions of its known images (token order, #136).
     */
    suspend fun bodyPlain(body: String, owned: Owned): String {
        val labels = if (owned.voiceIds.isEmpty()) {
            emptyList()
        } else {
            val byAudio = audio.markersFor(owned.voiceIds).groupBy { it.audioId }
            owned.voiceIds.flatMap { id -> byAudio[id].orEmpty().mapNotNull { it.label } }
        }
        val known = owned.tokenIds.toSet()
        val captions = BodyTokens.images(body).filter { it.id in known }.mapNotNull { it.caption }
        if (labels.isEmpty() && captions.isEmpty()) return PlainText.fromMarkdown(body)
        return PlainText.forIndex(body, labels, captions)
    }

    suspend fun bodyPlain(body: String): String = bodyPlain(body, owned(body))

    /**
     * `detailsPlain` (#174): the stamp words and the favourite moment's note, one per line, for the
     * FTS index only; null when there are none. Never part of the word count, which reads `bodyPlain`.
     */
    fun detailsPlain(details: EntryDetails): String? = details.indexText

    /** Replaces the entry's cross-refs; returns the audio and image ids it no longer names. */
    suspend fun replaceEntryRefs(entryId: String, owned: Owned): Pair<List<String>, List<String>> {
        val audioBefore = audio.audioIdsForEntry(entryId)
        audio.clearEntryRefs(entryId)
        if (owned.voiceIds.isNotEmpty()) audio.insertEntryRefs(owned.voiceIds.map { EntryAudioCrossRef(entryId, it) })
        val imagesBefore = images.imageIdsForEntry(entryId)
        images.clearEntryRefs(entryId)
        if (owned.imageIds.isNotEmpty()) images.insertEntryRefs(owned.imageIds.map { EntryImageCrossRef(entryId, it) })
        return (audioBefore - owned.voiceIds.toSet()) to (imagesBefore - owned.imageIds.toSet())
    }

    suspend fun replaceDraftRefs(draftId: String, owned: Owned) {
        audio.clearDraftRefs(draftId)
        if (owned.voiceIds.isNotEmpty()) audio.insertDraftRefs(owned.voiceIds.map { DraftAudioCrossRef(draftId, it) })
        images.clearDraftRefs(draftId)
        if (owned.imageIds.isNotEmpty()) images.insertDraftRefs(owned.imageIds.map { DraftImageCrossRef(draftId, it) })
    }

    /** Of [ids], removes the audio nothing names any more and returns it. */
    suspend fun removeUnreferencedAudio(ids: Collection<String>): List<String> = ids.filter { audio.deleteIfUnreferenced(it) > 0 }

    /** What [removeUnreferencedImages] removed: image refs (delete their files) and drawings (delete their strokes files). */
    data class Removed(val imageIds: List<String>, val drawingIds: List<String>)

    /**
     * Of [imageIds] (and the drawings whose render is among them), removes what nothing uses any
     * more: drawings first (they hold their images with RESTRICT), then images.
     */
    suspend fun removeUnreferencedImages(imageIds: Collection<String>): Removed {
        if (imageIds.isEmpty()) return Removed(emptyList(), emptyList())
        val candidates = imageIds.toMutableSet()
        val goneDrawings = mutableListOf<String>()
        drawings.byRenderIds(imageIds.toList()).forEach { d ->
            if (drawings.deleteIfUnreferenced(d.id) > 0) {
                goneDrawings += d.strokesFile
                d.baseImageId?.let { candidates += it }
            }
        }
        val goneImages = candidates.filter { images.deleteIfUnreferenced(it) > 0 }
        return Removed(goneImages, goneDrawings)
    }
}
