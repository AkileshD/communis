package io.github.akileshd.communis.core.storage.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Magic bytes and limits for shared audio (DECISIONS.md #124). */
class AudioFormatTest {
    private fun bytes(vararg b: Int) = ByteArray(16).also { b.forEachIndexed { i, v -> it[i] = v.toByte() } }
    private fun ascii(s: String, at: Int = 0) = ByteArray(16).also { s.toByteArray(Charsets.US_ASCII).copyInto(it, at) }

    @Test fun detectsEachAcceptedContainer() {
        assertEquals(AudioContainer.MP4, AudioContainer.detect(ascii("ftypM4A ", at = 4)))
        assertEquals(AudioContainer.MP3, AudioContainer.detect(ascii("ID3\u0004")))
        assertEquals(AudioContainer.MP3, AudioContainer.detect(bytes(0xFF, 0xFB, 0x90, 0xC0)))
        assertEquals(AudioContainer.OGG, AudioContainer.detect(ascii("OggS")))
        assertEquals(AudioContainer.WAV, AudioContainer.detect(ascii("RIFF\u0000\u0000\u0000\u0000WAVE")))
        assertEquals(AudioContainer.AMR, AudioContainer.detect(ascii("#!AMR\n")))
        assertEquals(AudioContainer.FLAC, AudioContainer.detect(ascii("fLaC")))
    }

    @Test fun refusesEverythingElse() {
        assertNull(AudioContainer.detect(ByteArray(0)))
        assertNull(AudioContainer.detect(ascii("hello, world")))
        assertNull(AudioContainer.detect(bytes(0x89, 'P'.code, 'N'.code, 'G'.code)))
        assertNull(AudioContainer.detect(bytes(0xFF, 0xD8, 0xFF, 0xE0))) // JPEG
        assertNull(AudioContainer.detect(ascii("RIFF\u0000\u0000\u0000\u0000AVI ")))
        assertNull(AudioContainer.detect(ascii("ftyp"))) // at the wrong offset
        assertNull(AudioContainer.detect(ascii("ft"))) // too short
    }

    @Test fun refusesInvalidMpegFrameHeaders() {
        assertNull(AudioContainer.detect(bytes(0xFF, 0xF9, 0x90, 0xC0))) // layer bits 00 (reserved)
        assertNull(AudioContainer.detect(bytes(0xFF, 0xEB, 0x90, 0xC0))) // version 01 (reserved)
        assertNull(AudioContainer.detect(bytes(0xFF, 0xFB, 0xF0, 0xC0))) // bitrate index 1111
        assertNull(AudioContainer.detect(bytes(0xFF, 0xFB, 0x9C, 0xC0))) // sample rate 11
        assertNull(AudioContainer.detect(byteArrayOf(0xFF.toByte(), 0xFB.toByte()))) // cut off
    }

    @Test fun limits() {
        assertNull(AudioLimits.check(durationUs = 60_000_000, sampleRate = 44_100, channels = 2))
        assertNull(AudioLimits.check(500_000, 8_000, 1))
        assertNull(AudioLimits.check(30 * 60 * 1_000_000L, 192_000, 8))
        assertEquals(AudioRejection.TooShort, AudioLimits.check(499_000, 44_100, 1))
        assertEquals(AudioRejection.TooLong, AudioLimits.check(30 * 60 * 1_000_000L + 1_000, 44_100, 1))
        assertEquals(AudioRejection.Unreadable, AudioLimits.check(null, 44_100, 1))
        assertEquals(AudioRejection.Unreadable, AudioLimits.check(0, 44_100, 1))
        assertEquals(AudioRejection.Unreadable, AudioLimits.check(1_000_000, 7_999, 1))
        assertEquals(AudioRejection.Unreadable, AudioLimits.check(1_000_000, 192_001, 1))
        assertEquals(AudioRejection.Unreadable, AudioLimits.check(1_000_000, 44_100, 0))
        assertEquals(AudioRejection.Unreadable, AudioLimits.check(1_000_000, 44_100, 9))
        assertEquals(AudioRejection.Unreadable, AudioLimits.check(1_000_000, null, 1))
    }
}
