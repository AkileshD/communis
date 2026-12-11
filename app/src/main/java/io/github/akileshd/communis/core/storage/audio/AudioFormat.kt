package io.github.akileshd.communis.core.storage.audio

/**
 * Containers accepted for shared audio (DECISIONS.md #124), detected from magic bytes only: the
 * sender's MIME claim never decides. Anything else is refused before `MediaExtractor` sees it.
 */
enum class AudioContainer {
    MP4, MP3, OGG, WAV, AMR, FLAC;

    companion object {
        /** Bytes needed by [detect]. */
        const val HEADER_BYTES = 16

        fun detect(header: ByteArray): AudioContainer? {
            fun at(i: Int) = if (i < header.size) header[i].toInt() and 0xFF else -1
            fun ascii(from: Int, len: Int): String? =
                if (from + len <= header.size) String(header, from, len, Charsets.US_ASCII) else null
            return when {
                ascii(4, 4) == "ftyp" -> MP4
                ascii(0, 3) == "ID3" -> MP3
                // MPEG audio frame sync: 11 set bits, a valid layer, not the reserved version/bitrate/rate.
                at(0) == 0xFF && (at(1) and 0xE0) == 0xE0 && (at(1) and 0x06) != 0 && (at(1) and 0x18) != 0x08 &&
                    (at(2) and 0xF0) != 0xF0 && (at(2) and 0x0C) != 0x0C -> MP3
                ascii(0, 4) == "OggS" -> OGG
                ascii(0, 4) == "RIFF" && ascii(8, 4) == "WAVE" -> WAV
                ascii(0, 5) == "#!AMR" -> AMR
                ascii(0, 4) == "fLaC" -> FLAC
                else -> null
            }
        }
    }
}

/** Why a shared audio file was refused; each maps to one calm message. */
enum class AudioRejection { NotAudio, TooLarge, TooLong, TooShort, Unreadable }

/** Limits for shared and recorded audio (#122, #124; the shared ones are provisional, open #41). */
object AudioLimits {
    const val MAX_INPUT_BYTES = 50L * 1024 * 1024
    const val MAX_SHARED_MS = 30L * 60 * 1000
    const val MIN_SHARED_MS = 500L
    const val MAX_RECORDING_MS = 5L * 60 * 1000
    const val WARN_BEFORE_END_MS = 30L * 1000
    const val MIN_SAMPLE_RATE = 8_000
    const val MAX_SAMPLE_RATE = 192_000
    const val MAX_CHANNELS = 8

    /** Checks what `MediaExtractor` reports for the chosen track; null if acceptable. */
    fun check(durationUs: Long?, sampleRate: Int?, channels: Int?): AudioRejection? {
        if (sampleRate == null || sampleRate !in MIN_SAMPLE_RATE..MAX_SAMPLE_RATE) return AudioRejection.Unreadable
        if (channels == null || channels !in 1..MAX_CHANNELS) return AudioRejection.Unreadable
        val ms = durationUs?.takeIf { it > 0 }?.div(1000) ?: return AudioRejection.Unreadable
        if (ms < MIN_SHARED_MS) return AudioRejection.TooShort
        if (ms > MAX_SHARED_MS) return AudioRejection.TooLong
        return null
    }
}
