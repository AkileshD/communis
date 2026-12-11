package io.github.akileshd.communis.domain.model

import java.time.Instant

/**
 * A stored voice note file (DECISIONS.md #122–#124): always AAC-LC mono in an .m4a container, in
 * app-private storage under its [id]. [waveform] holds at most [Waveform.MAX_BUCKETS] amplitudes
 * (0–255) so the block can be drawn without decoding the file.
 */
data class AudioRef(
    val id: String,
    val mimeType: String,
    val byteSize: Long,
    val durationMs: Long,
    val waveform: List<Int>,
    val source: AudioSource,
    val createdAt: Instant,
)

/** Values are persisted by name: never rename or remove one without a migration. */
enum class AudioSource { RECORDED, SHARED }

/** What callers provide when registering a newly stored audio file. */
data class NewAudioRef(
    val mimeType: String,
    val byteSize: Long,
    val durationMs: Long,
    val waveform: List<Int>,
    val source: AudioSource,
)

/** A timestamp on a voice note (#125). [label] is optional, at most [MAX_LABEL] characters, and searchable. */
data class VoiceMarker(
    val id: String,
    val audioId: String,
    val positionMs: Long,
    val label: String?,
    val createdAt: Instant,
) {
    companion object {
        const val MAX_LABEL = 80

        /** Trimmed, blank → null, cut to [MAX_LABEL] code points. */
        fun cleanLabel(raw: String?): String? {
            val t = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            if (t.codePointCount(0, t.length) <= MAX_LABEL) return t
            return t.substring(0, t.offsetByCodePoints(0, MAX_LABEL)).trimEnd()
        }
    }
}

/** A voice note as shown in a body: the file's facts and its markers, oldest position first. */
data class VoiceNote(val audio: AudioRef, val markers: List<VoiceMarker>)

/** A marker position recorded before the audio was stored (recording sheet). */
data class NewMarker(val positionMs: Long, val label: String? = null)
