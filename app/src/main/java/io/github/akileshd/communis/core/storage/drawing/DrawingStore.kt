package io.github.akileshd.communis.core.storage.drawing

import io.github.akileshd.communis.domain.model.DrawingContent
import java.io.File
import java.time.Instant

/** Strokes files of drawings (`filesDir/drawings/<uuid>`, DECISIONS.md #142). */
interface DrawingStore {
    /** Location of a drawing's strokes file. Refuses anything that isn't one of our ids. */
    fun fileFor(id: String): File

    /** Writes (or replaces) drawing [id]'s strokes: temp file, then renamed into place. Throws `IOException`. */
    suspend fun write(id: String, content: DrawingContent)

    /** Reads and fully validates drawing [id]'s strokes; null if missing, unreadable or refused by [StrokesCodec]. */
    suspend fun read(id: String): DrawingContent?

    /** Deletes strokes files. Missing files are ignored. */
    suspend fun delete(ids: Collection<String>)

    /** Deletes strokes files whose name is not in [knownIds], last modified before [before]. Returns how many. */
    suspend fun deleteStrayFiles(knownIds: Set<String>, before: Instant): Int
}
