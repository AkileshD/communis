package io.github.akileshd.communis.core.database.repository

import io.github.akileshd.communis.core.database.dao.AudioDao
import io.github.akileshd.communis.core.database.entity.DraftAudioCrossRef
import io.github.akileshd.communis.core.database.entity.EntryAudioCrossRef
import io.github.akileshd.communis.domain.text.BodyTokens
import io.github.akileshd.communis.domain.text.PlainText

/**
 * Keeps voice-note cross-refs and `bodyPlain` in step with a body (DECISIONS.md #125, #126).
 * Every function must run inside the caller's transaction.
 */
internal class AudioIndexing(private val audio: AudioDao) {
    /** The body's voice ids that exist (unknown tokens render as nothing and own nothing). */
    suspend fun knownVoiceIds(body: String): List<String> {
        val ids = BodyTokens.voiceIds(body)
        if (ids.isEmpty()) return emptyList()
        val known = audio.existingIds(ids).toSet()
        return ids.filter { it in known }
    }

    /** `bodyPlain` = plain body + the labels of the body's markers, in token order then position. */
    suspend fun bodyPlain(body: String, voiceIds: List<String>): String {
        if (voiceIds.isEmpty()) return PlainText.fromMarkdown(body)
        val byAudio = audio.markersFor(voiceIds).groupBy { it.audioId }
        val labels = voiceIds.flatMap { id -> byAudio[id].orEmpty().mapNotNull { it.label } }
        return PlainText.forIndex(body, labels)
    }

    /** Replaces the entry's cross-refs; returns the audio ids it no longer names. */
    suspend fun replaceEntryRefs(entryId: String, voiceIds: List<String>): List<String> {
        val before = audio.audioIdsForEntry(entryId)
        audio.clearEntryRefs(entryId)
        if (voiceIds.isNotEmpty()) audio.insertEntryRefs(voiceIds.map { EntryAudioCrossRef(entryId, it) })
        return before - voiceIds.toSet()
    }

    suspend fun replaceDraftRefs(draftId: String, voiceIds: List<String>) {
        audio.clearDraftRefs(draftId)
        if (voiceIds.isNotEmpty()) audio.insertDraftRefs(voiceIds.map { DraftAudioCrossRef(draftId, it) })
    }

    /** Of [ids], removes those nothing names any more and returns them. */
    suspend fun removeUnreferenced(ids: Collection<String>): List<String> = ids.filter { audio.deleteIfUnreferenced(it) > 0 }
}
