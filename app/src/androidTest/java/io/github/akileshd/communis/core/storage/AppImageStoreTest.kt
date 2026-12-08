package io.github.akileshd.communis.core.storage

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.akileshd.communis.core.common.UuidIdGenerator
import io.github.akileshd.communis.core.database.MutableClock
import io.github.akileshd.communis.core.database.appContext
import io.github.akileshd.communis.core.database.inMemoryEncryptedDb
import io.github.akileshd.communis.core.database.repository.RoomImageRefRepository
import io.github.akileshd.communis.domain.model.ImageSource
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.util.zip.CRC32
import java.util.zip.DeflaterOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppImageStoreTest {
    private val db = inMemoryEncryptedDb()
    private val refs = RoomImageRefRepository(db, MutableClock(), UuidIdGenerator())
    private val store = AppImageStore(appContext, refs, UuidIdGenerator(), Dispatchers.IO)
    private val inputs = mutableListOf<File>()
    private val imported = mutableListOf<String>()

    @After fun tearDown() {
        inputs.forEach { it.delete() }
        imported.forEach { store.fileFor(it).delete() }
        db.close()
    }

    private fun input(name: String, write: (File) -> Unit): String {
        val f = File(appContext.cacheDir, "test-$name").also(inputs::add)
        write(f)
        return Uri.fromFile(f).toString()
    }

    private fun bitmapFile(w: Int, h: Int, format: Bitmap.CompressFormat, fill: (Bitmap) -> Unit = { it.eraseColor(Color.rgb(40, 90, 160)) }) =
        { f: File ->
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also(fill)
            f.outputStream().use { bmp.compress(format, 90, it) }
            bmp.recycle()
        }

    private suspend fun importOk(uri: String): ImportImageResult.Success {
        val r = store.import(uri, ImageSource.DEVICE)
        assertTrue("expected success, got $r", r is ImportImageResult.Success)
        return (r as ImportImageResult.Success).also { imported += it.image.id }
    }

    @Test fun largeJpegIsDownscaledRotatedAndStrippedOfMetadata() = runTest {
        val uri = input("big.jpg") { f ->
            bitmapFile(4000, 3000, Bitmap.CompressFormat.JPEG)(f)
            ExifInterface(f.path).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
                setLatLong(48.8584, 2.2945)
                setAttribute(ExifInterface.TAG_MAKE, "TestCam")
                saveAttributes()
            }
        }
        val r = importOk(uri)
        // Rotated upright: portrait, long edge capped at 2560.
        assertEquals(1920, r.image.width)
        assertEquals(2560, r.image.height)
        assertEquals("image/jpeg", r.image.mimeType)
        val out = store.fileFor(r.image.id)
        assertTrue(out.exists())
        assertEquals(out.length(), r.image.byteSize)
        assertEquals(ImageFormat.JPEG, ImageFormat.detect(out.readBytes().copyOf(16)))
        val exif = ExifInterface(out.path)
        assertNull("GPS removed", exif.latLong)
        assertNull("camera make removed", exif.getAttribute(ExifInterface.TAG_MAKE))
        val o = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_UNDEFINED)
        assertTrue("no rotation left to apply", o == ExifInterface.ORIENTATION_UNDEFINED || o == ExifInterface.ORIENTATION_NORMAL)
        assertEquals(r.image, refs.get(r.image.id))
    }

    @Test fun smallImageKeepsSizeAndGetsAccent() = runTest {
        val r = importOk(input("small.png", bitmapFile(300, 200, Bitmap.CompressFormat.PNG)))
        assertEquals(300, r.image.width)
        assertEquals(200, r.image.height)
        val a = r.accentColor
        assertEquals(0xFF, Color.alpha(a))
        assertTrue("accent is the fill colour", Color.blue(a) > Color.red(a))
    }

    @Test fun transparencyIsFlattenedOntoWhite() = runTest {
        val r = importOk(input("alpha.png", bitmapFile(64, 64, Bitmap.CompressFormat.PNG) { it.eraseColor(Color.TRANSPARENT) }))
        val decoded = BitmapFactory.decodeFile(store.fileFor(r.image.id).path)
        val px = decoded.getPixel(32, 32)
        assertTrue("white, not black: ${Integer.toHexString(px)}", Color.red(px) > 240 && Color.green(px) > 240 && Color.blue(px) > 240)
    }

    @Test fun nonImageIsRejectedAndNothingIsStored() = runTest {
        val before = refsCount()
        val r = store.import(input("fake.jpg") { it.writeText("<svg xmlns='http://www.w3.org/2000/svg'/>") }, ImageSource.DEVICE)
        assertEquals(ImportImageResult.Unsupported, r)
        assertEquals(before, refsCount())
    }

    @Test fun hugeDimensionsAreRejectedBeforeDecoding() = runTest {
        val r = store.import(input("huge.png") { it.writeBytes(pngHeader(20_000, 20_000)) }, ImageSource.DEVICE)
        assertEquals(ImportImageResult.TooLarge, r)
    }

    @Test fun truncatedImageFailsCleanly() = runTest {
        val r = store.import(input("trunc.jpg") { f -> f.writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) + ByteArray(40)) }, ImageSource.DEVICE)
        assertTrue("got $r", r is ImportImageResult.Failed)
    }

    @Test fun fileForRejectsPathTricks() {
        listOf("../x", "/etc/passwd", "a/b", "").forEach { id ->
            val failed = runCatching { store.fileFor(id) }.isFailure
            assertTrue("accepted '$id'", failed)
        }
    }

    private fun refsCount(): Int = db.query("SELECT COUNT(*) FROM image_refs", null).use { it.moveToFirst(); it.getInt(0) }

    /** A tiny, well-formed PNG whose IHDR claims [w] x [h] (a "pixel bomb"): a few KB on disk. */
    private fun pngHeader(w: Int, h: Int): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 0x0D, 0x0A, 0x1A, 0x0A))
        fun chunk(type: String, body: ByteArray) {
            val t = type.toByteArray(Charsets.US_ASCII)
            val crc = CRC32().apply { update(t); update(body) }.value.toInt()
            DataOutputStream(out).apply { writeInt(body.size); write(t); write(body); writeInt(crc) }
        }
        chunk("IHDR", ByteArrayOutputStream().also { b ->
            DataOutputStream(b).apply { writeInt(w); writeInt(h); write(byteArrayOf(8, 6, 0, 0, 0)) }
        }.toByteArray())
        val compressed = ByteArrayOutputStream().also { b -> DeflaterOutputStream(b).use { it.write(ByteArray(4096)) } }.toByteArray()
        chunk("IDAT", compressed)
        chunk("IEND", ByteArray(0))
        return out.toByteArray()
    }
}
