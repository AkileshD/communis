package io.github.akileshd.communis.core.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageFormatTest {
    private fun bytes(vararg v: Int) = ByteArray(16).also { b -> v.forEachIndexed { i, x -> b[i] = x.toByte() } }
    private fun ascii(prefix: ByteArray = ByteArray(0), s: String) = (prefix + s.toByteArray(Charsets.US_ASCII)).copyOf(16)

    @Test fun detectsSupportedFormats() {
        assertEquals(ImageFormat.JPEG, ImageFormat.detect(bytes(0xFF, 0xD8, 0xFF, 0xE0)))
        assertEquals(ImageFormat.PNG, ImageFormat.detect(bytes(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)))
        assertEquals(ImageFormat.GIF, ImageFormat.detect(ascii(s = "GIF89a")))
        assertEquals(ImageFormat.WEBP, ImageFormat.detect(ascii(s = "RIFF\u0000\u0000\u0000\u0000WEBPVP8 ")))
        assertEquals(ImageFormat.HEIF, ImageFormat.detect(ascii(bytes(0, 0, 0, 0x18).copyOf(4), "ftypheic")))
        assertEquals(ImageFormat.HEIF, ImageFormat.detect(ascii(bytes(0, 0, 0, 0x18).copyOf(4), "ftypavif")))
    }

    @Test fun rejectsEverythingElse() {
        assertNull(ImageFormat.detect(ascii(s = "<svg xmlns=")))
        assertNull(ImageFormat.detect(ascii(s = "PK\u0003\u0004zip")))
        assertNull(ImageFormat.detect(ascii(bytes(0, 0, 0, 0x18).copyOf(4), "ftypmp42")))
        assertNull(ImageFormat.detect(ByteArray(0)))
        assertNull(ImageFormat.detect(bytes(0xFF, 0xD8)))
    }
}

class ImageScalingTest {
    @Test fun neverUpscales() {
        assertEquals(ImageScaling.Size(1200, 800), ImageScaling.fit(1200, 800))
        assertEquals(ImageScaling.Size(2560, 10), ImageScaling.fit(2560, 10))
    }

    @Test fun capsLongEdgeKeepingAspect() {
        assertEquals(ImageScaling.Size(2560, 1920), ImageScaling.fit(4000, 3000))
        assertEquals(ImageScaling.Size(1440, 2560), ImageScaling.fit(3024, 5376))
        val thin = ImageScaling.fit(100_000, 10)
        assertEquals(2560, thin.width)
        assertTrue("never zero", thin.height >= 1)
    }

    @Test fun sampleSizeKeepsAtLeastTargetEdge() {
        assertEquals(1, ImageScaling.sampleSize(2000, 1000))
        assertEquals(1, ImageScaling.sampleSize(5119, 100))
        assertEquals(2, ImageScaling.sampleSize(5120, 100))
        assertEquals(4, ImageScaling.sampleSize(12_000, 9_000))
        for (w in listOf(2561, 6000, 9000, 20_000)) {
            assertTrue(w / ImageScaling.sampleSize(w, 1) >= ImageScaling.MAX_EDGE)
        }
    }
}

class AccentColorTest {
    private val fallback = 0x123456

    @Test fun picksDominantColourAndIsOpaque() {
        val red = 0xFFC03020.toInt()
        val px = IntArray(100) { if (it < 70) red else 0xFF202020.toInt() }
        assertEquals(red, AccentColor.fromPixels(px, fallback))
    }

    @Test fun prefersColourOverSimilarAmountOfGrey() {
        val blue = 0xFF2050C0.toInt()
        val px = IntArray(100) { if (it < 45) blue else 0xFF808080.toInt() }
        assertEquals(blue, AccentColor.fromPixels(px, fallback))
    }

    @Test fun ignoresTransparentPixelsAndFallsBack() {
        assertEquals(0xFF123456.toInt(), AccentColor.fromPixels(IntArray(10) { 0x00FF0000 }, fallback))
        assertEquals(0xFF123456.toInt(), AccentColor.fromPixels(IntArray(0), fallback))
    }
}
