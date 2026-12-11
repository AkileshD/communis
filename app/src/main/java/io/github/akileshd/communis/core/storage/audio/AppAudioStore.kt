package io.github.akileshd.communis.core.storage.audio

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.akileshd.communis.core.common.IdGenerator
import io.github.akileshd.communis.core.common.IoDispatcher
import io.github.akileshd.communis.domain.model.AudioRef
import io.github.akileshd.communis.domain.model.AudioSource
import io.github.akileshd.communis.domain.model.NewAudioRef
import io.github.akileshd.communis.domain.model.NewMarker
import io.github.akileshd.communis.domain.repository.AudioRepository
import java.io.File
import java.io.IOException
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

@Singleton
class AppAudioStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val audioRefs: AudioRepository,
    private val ids: IdGenerator,
    @IoDispatcher private val io: CoroutineDispatcher,
) : AudioStore {
    private val audioDir: File get() = File(context.filesDir, AUDIO_DIR)
    private val importDir: File get() = File(context.cacheDir, IMPORT_DIR)

    override fun fileFor(id: String): File {
        // Ids are UUIDs we generated; refuse anything that could escape the directory.
        require(ID_PATTERN.matches(id)) { "invalid audio id" }
        return File(audioDir, id)
    }

    override fun newRecordingFile(): File {
        importDir.mkdirs()
        return File(importDir, ids.newId() + ".m4a")
    }

    override suspend fun commitRecording(temp: File, peaks: List<Int>, markers: List<NewMarker>): CommitResult = withContext(io) {
        var moved = false
        try {
            if (!temp.isFile || temp.canonicalFile.parentFile != importDir.canonicalFile) return@withContext CommitResult.Empty
            val probe = AudioTranscoder.probe(temp) ?: return@withContext CommitResult.Empty
            val durationMs = probe.durationUs?.div(1000)?.takeIf { it > 0 } ?: return@withContext CommitResult.Empty
            if (probe.mime != AAC_MIME) return@withContext CommitResult.Failed(IOException("not AAC"))
            val ref = store(temp, durationMs, peaks, AudioSource.RECORDED, markers)
            moved = true
            CommitResult.Saved(ref)
        } catch (e: IOException) {
            CommitResult.Failed(e)
        } finally {
            if (!moved) temp.delete()
        }
    }

    override suspend fun importShared(file: File, onProgress: (Float) -> Unit): AudioImportResult = withContext(io) {
        val output = File(importDir, ids.newId() + ".m4a")
        try {
            if (file.canonicalFile.parentFile != importDir.canonicalFile || !file.isFile) {
                return@withContext AudioImportResult.Refused(AudioRejection.Unreadable)
            }
            if (file.length() > AudioLimits.MAX_INPUT_BYTES) return@withContext AudioImportResult.Refused(AudioRejection.TooLarge)
            if (file.length() == 0L) return@withContext AudioImportResult.Refused(AudioRejection.NotAudio)
            val header = file.inputStream().use { inp ->
                val buf = ByteArray(AudioContainer.HEADER_BYTES)
                var read = 0
                while (read < buf.size) {
                    val n = inp.read(buf, read, buf.size - read)
                    if (n < 0) break
                    read += n
                }
                buf.copyOf(read)
            }
            AudioContainer.detect(header) ?: return@withContext AudioImportResult.Refused(AudioRejection.NotAudio)
            val probe = AudioTranscoder.probe(file) ?: return@withContext AudioImportResult.Refused(AudioRejection.NotAudio)
            AudioLimits.check(probe.durationUs, probe.sampleRate, probe.channels)?.let {
                return@withContext AudioImportResult.Refused(it)
            }
            val out = AudioTranscoder.transcode(file, probe, output, onProgress)
            if (out.durationMs < AudioLimits.MIN_SHARED_MS) return@withContext AudioImportResult.Refused(AudioRejection.TooShort)
            // The container's claim was checked first; the decoded length is the truth.
            if (out.durationMs > AudioLimits.MAX_SHARED_MS + DURATION_SLACK_MS) {
                return@withContext AudioImportResult.Refused(AudioRejection.TooLong)
            }
            val ref = store(output, out.durationMs, out.peaks, AudioSource.SHARED, emptyList())
            AudioImportResult.Success(ref)
        } catch (e: IOException) {
            AudioImportResult.Refused(AudioRejection.Unreadable)
        } catch (e: SecurityException) {
            AudioImportResult.Refused(AudioRejection.Unreadable)
        } finally {
            output.delete()
            file.delete()
        }
    }

    /** Registers the ref, then renames the file into place; undoes the ref if the move fails. */
    private suspend fun store(file: File, durationMs: Long, peaks: List<Int>, source: AudioSource, markers: List<NewMarker>): AudioRef {
        audioDir.mkdirs()
        val ref = audioRefs.add(NewAudioRef(AudioSpec.MIME, file.length(), durationMs, Waveform.bucket(peaks), source), markers)
        if (!file.renameTo(fileFor(ref.id))) {
            audioRefs.deleteIfUnreferenced(ref.id)
            throw IOException("could not move audio into place")
        }
        return ref
    }

    override suspend fun delete(ids: Collection<String>) = withContext(io) {
        ids.forEach { id -> fileFor(id).delete() }
    }

    override suspend fun deleteStrayFiles(knownIds: Set<String>, before: Instant): Int = withContext(io) {
        val cutoff = before.toEpochMilli()
        audioDir.listFiles().orEmpty().filter { it.isFile && it.name !in knownIds && it.lastModified() < cutoff }.count { it.delete() }
    }

    companion object {
        const val AUDIO_DIR = "audio"
        private const val IMPORT_DIR = "import"
        private const val AAC_MIME = "audio/mp4a-latm"
        private const val DURATION_SLACK_MS = 2_000L
        private val ID_PATTERN = Regex("[0-9a-fA-F-]{36}")
    }
}
