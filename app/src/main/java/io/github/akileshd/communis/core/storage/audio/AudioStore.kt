package io.github.akileshd.communis.core.storage.audio

import io.github.akileshd.communis.domain.model.AudioRef
import io.github.akileshd.communis.domain.model.NewMarker
import java.io.File
import java.time.Instant

/** App-private audio files (`filesDir/audio/<uuid>`) and the shared-audio import (ARCHITECTURE.md → Storage → Audio). */
interface AudioStore {
    /** Location of a stored note, for the player. */
    fun fileFor(id: String): File

    /** A new temp file in the import folder for a recording in progress. */
    fun newRecordingFile(): File

    /**
     * Registers a finished recording: checks it is a readable AAC track, moves it into place and
     * stores its waveform (from [peaks]) and [markers]. Always deletes [temp] if it fails.
     */
    suspend fun commitRecording(temp: File, peaks: List<Int>, markers: List<NewMarker>): CommitResult

    /**
     * Shared audio (#124): [file] must be a pending share in the import folder. Magic bytes,
     * `MediaExtractor` checks, first audio track only, decode → mono → 44.1 kHz → AAC-LC .m4a
     * (no metadata), waveform, register. [onProgress] gets 0..1. Cancellable; every temp file and
     * [file] itself are deleted whatever happens.
     */
    suspend fun importShared(file: File, onProgress: (Float) -> Unit = {}): AudioImportResult

    /** Deletes audio files (e.g. orphaned notes). Missing files are ignored. */
    suspend fun delete(ids: Collection<String>)

    /** Deletes files in the audio folder that no ref names and that are older than [before]. */
    suspend fun deleteStrayFiles(knownIds: Set<String>, before: Instant): Int
}

sealed interface CommitResult {
    data class Saved(val audio: AudioRef) : CommitResult

    /** Nothing usable was recorded (too short, or the file is unreadable). */
    data object Empty : CommitResult
    data class Failed(val cause: Throwable) : CommitResult
}

sealed interface AudioImportResult {
    data class Success(val audio: AudioRef) : AudioImportResult
    data class Refused(val why: AudioRejection) : AudioImportResult
}
