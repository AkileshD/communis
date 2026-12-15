package io.github.akileshd.communis.feature.backup.data

import io.github.akileshd.communis.core.storage.BackupImageCheck
import io.github.akileshd.communis.core.storage.ImageStore
import io.github.akileshd.communis.core.storage.audio.AudioContainer
import io.github.akileshd.communis.core.storage.audio.AudioLimits
import io.github.akileshd.communis.core.storage.audio.AudioTranscoder
import io.github.akileshd.communis.core.storage.drawing.StrokesCodec
import java.io.File
import javax.inject.Inject

/**
 * Checks each media file of a backup before anything is stored (ARCHITECTURE.md → Backup,
 * CLAUDE.md §5): images through the image pipeline, audio like the share path (one AAC track,
 * mono, a sane length), strokes with the app's strict CMDR parser. Sizes come from the files.
 */
class BackupMediaCheck @Inject constructor(private val images: ImageStore) {
    suspend fun image(file: File): BackupImageCheck = images.checkBackupImage(file)

    /** Null when refused. */
    fun audio(file: File): AudioFacts? {
        val header = file.inputStream().use { inp -> ByteArray(AudioContainer.HEADER_BYTES).let { buf -> buf.copyOf(maxOf(0, inp.read(buf))) } }
        if (AudioContainer.detect(header) != AudioContainer.MP4) return null
        val probe = AudioTranscoder.probe(file) ?: return null
        if (probe.trackCount != 1 || probe.mime != AAC_MIME || probe.channels != 1) return null
        val rate = probe.sampleRate ?: return null
        if (rate !in AudioLimits.MIN_SAMPLE_RATE..AudioLimits.MAX_SAMPLE_RATE) return null
        val ms = probe.durationUs?.div(US_PER_MS) ?: return null
        if (ms <= 0 || ms > AudioLimits.MAX_SHARED_MS + DURATION_SLACK_MS) return null
        return AudioFacts(file.length(), ms)
    }

    /** The stroke count, or null when the file isn't a valid CMDR v1 strokes file. */
    fun strokes(file: File): Int? {
        if (file.length() > StrokesCodec.MAX_BYTES) return null
        return (StrokesCodec.decode(file.readBytes()) as? StrokesCodec.Result.Ok)?.content?.strokes?.size
    }

    private companion object {
        const val AAC_MIME = "audio/mp4a-latm"
        const val US_PER_MS = 1000L
        const val DURATION_SLACK_MS = 2_000L
    }
}
