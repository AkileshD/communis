package io.github.akileshd.communis.core.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.core.net.toUri
import androidx.exifinterface.media.ExifInterface
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.akileshd.communis.core.common.IdGenerator
import io.github.akileshd.communis.core.common.IoDispatcher
import io.github.akileshd.communis.core.storage.camera.AppCameraFiles
import io.github.akileshd.communis.domain.model.ImageSource
import io.github.akileshd.communis.domain.model.NewImageRef
import io.github.akileshd.communis.domain.repository.ImageRefRepository
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

@Singleton
class AppImageStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val imageRefs: ImageRefRepository,
    private val ids: IdGenerator,
    @IoDispatcher private val io: CoroutineDispatcher,
) : ImageStore {
    private val imagesDir: File get() = File(context.filesDir, IMAGES_DIR)
    private val importDir: File get() = File(context.cacheDir, IMPORT_DIR)
    private val cameraDir: File get() = File(context.cacheDir, AppCameraFiles.CAMERA_DIR)

    override fun fileFor(id: String): File {
        // Ids are UUIDs we generated; refuse anything that could escape the directory.
        require(ID_PATTERN.matches(id)) { "invalid image id" }
        return File(imagesDir, id)
    }

    override suspend fun delete(ids: Collection<String>) = withContext(io) {
        ids.forEach { id -> fileFor(id).delete() }
    }

    override suspend fun deleteStrayFiles(knownIds: Set<String>, before: Instant, importBefore: Instant): Int = withContext(io) {
        val cutoff = before.toEpochMilli()
        val importCutoff = importBefore.toEpochMilli()
        val stray = imagesDir.listFiles().orEmpty().filter { it.isFile && it.name !in knownIds && it.lastModified() < cutoff }
        val stale = importDir.listFiles().orEmpty().filter { it.isFile && it.lastModified() < importCutoff }
        (stray + stale).count { it.delete() }
    }

    override fun newImportFile(): File {
        importDir.mkdirs()
        return File(importDir, ids.newId())
    }

    override suspend fun import(uri: String, source: ImageSource): ImportImageResult = withContext(io) {
        val input = newImportFile()
        try {
            val stream = context.contentResolver.openInputStream(uri.toUri()) ?: throw IOException("cannot open input")
            val header = stream.use { BoundedCopy.copy(it, input, MAX_INPUT_BYTES) { h -> ImageFormat.detect(h) != null } }
                ?: return@withContext ImportImageResult.Unsupported
            process(input, header, source)
        } catch (e: ImageTooLargeException) {
            ImportImageResult.TooLarge
        } catch (e: IOException) {
            ImportImageResult.Failed(e)
        } catch (e: SecurityException) {
            ImportImageResult.Failed(e)
        } catch (e: IllegalArgumentException) {
            ImportImageResult.Failed(e)
        } finally {
            input.delete()
        }
    }

    override suspend fun importFile(file: File, source: ImageSource): ImportImageResult = withContext(io) {
        try {
            // Only files in our own import folder (a pending share, a drawing's render) or the camera folder, never anything else.
            if (file.canonicalFile.parentFile !in setOf(importDir.canonicalFile, cameraDir.canonicalFile)) return@withContext ImportImageResult.Failed(IOException("not an import file"))
            if (!file.isFile) return@withContext ImportImageResult.Failed(IOException("missing import file"))
            if (file.length() > MAX_INPUT_BYTES) return@withContext ImportImageResult.TooLarge
            val header = file.inputStream().use { inp ->
                val buf = ByteArray(ImageFormat.HEADER_BYTES)
                var read = 0
                while (read < buf.size) {
                    val n = inp.read(buf, read, buf.size - read)
                    if (n < 0) break
                    read += n
                }
                buf.copyOf(read)
            }
            process(file, header, source)
        } catch (e: IOException) {
            ImportImageResult.Failed(e)
        } catch (e: SecurityException) {
            ImportImageResult.Failed(e)
        } finally {
            file.delete()
        }
    }

    override suspend fun checkBackupImage(file: File): BackupImageCheck = withContext(io) {
        try {
            val header = file.inputStream().use { inp -> ByteArray(ImageFormat.HEADER_BYTES).let { buf -> buf.copyOf(maxOf(0, inp.read(buf))) } }
            if (ImageFormat.detect(header) != ImageFormat.JPEG) return@withContext BackupImageCheck.Refused
            val metadata = file.inputStream().buffered().use { JpegSegments.hasMetadata(it) } ?: return@withContext BackupImageCheck.Refused
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext BackupImageCheck.Refused
            // Always a full bounded decode: an image is accepted only once it has decoded (CLAUDE.md §5).
            val bitmap = decodeBounded(file, ImageFormat.JPEG) ?: return@withContext BackupImageCheck.TooLarge
            try {
                if (metadata || maxOf(bounds.outWidth, bounds.outHeight) > ImageScaling.MAX_EDGE) {
                    val out = File(file.parentFile, file.name + REENCODE_SUFFIX)
                    try {
                        FileOutputStream(out).use { o ->
                            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, o)) throw IOException("encode failed")
                            o.fd.sync()
                        }
                        if (!out.renameTo(file)) throw IOException("could not replace image")
                    } finally {
                        out.delete()
                    }
                }
            } finally {
                bitmap.recycle()
            }
            val dims = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, dims)
            if (dims.outWidth <= 0 || dims.outHeight <= 0) return@withContext BackupImageCheck.Refused
            BackupImageCheck.Ok(dims.outWidth, dims.outHeight, file.length())
        } catch (e: ImageTooLargeException) {
            BackupImageCheck.TooLarge
        } catch (e: OutOfMemoryError) {
            BackupImageCheck.TooLarge
        } catch (e: IOException) {
            BackupImageCheck.Refused
        } catch (e: IllegalArgumentException) {
            BackupImageCheck.Refused
        }
    }

    /** Magic bytes, pixel limit, bounded decode, downscale, re-encode (metadata dropped), register. */
    private suspend fun process(input: File, header: ByteArray, source: ImageSource): ImportImageResult {
        imagesDir.mkdirs()
        val format = header.takeIf { it.size >= ImageFormat.HEADER_BYTES }?.let(ImageFormat::detect)
            ?: return ImportImageResult.Unsupported
        val output = File(importDir, ids.newId() + ".jpg")
        try {
            val bitmap = decodeBounded(input, format) ?: return ImportImageResult.TooLarge
            val accent: Int
            try {
                accent = accentOf(bitmap)
                FileOutputStream(output).use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) throw IOException("encode failed")
                    out.fd.sync()
                }
            } finally {
                bitmap.recycle()
            }
            val dims = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(output.path, dims)
            val ref = imageRefs.add(
                NewImageRef(source, dims.outWidth, dims.outHeight, MIME_JPEG, output.length()),
            )
            if (!output.renameTo(fileFor(ref.id))) {
                imageRefs.deleteIfUnreferenced(ref.id)
                throw IOException("could not move image into place")
            }
            return ImportImageResult.Success(ref, accent)
        } catch (e: ImageTooLargeException) {
            return ImportImageResult.TooLarge
        } catch (e: IOException) {
            return ImportImageResult.Failed(e)
        } catch (e: IllegalArgumentException) {
            return ImportImageResult.Failed(e)
        } catch (e: OutOfMemoryError) {
            return ImportImageResult.TooLarge
        } finally {
            output.delete()
        }
    }

    /** Decodes to at most [ImageScaling.MAX_EDGE], upright, ARGB_8888 and opaque. Null if over the pixel limit. */
    private fun decodeBounded(file: File, format: ImageFormat): Bitmap? {
        // Header-only read first, on every API level: refuse huge images before any pixel decode.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth > 0 && bounds.outHeight > 0 && bounds.outWidth.toLong() * bounds.outHeight > MAX_SOURCE_PIXELS) {
            return null
        }
        val decoded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) decodeModern(file) else decodeLegacy(file, format)
        return decoded?.let(::opaqueArgb)
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun decodeModern(file: File): Bitmap? {
        var tooLarge = false
        val bitmap = try {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                val w = info.size.width
                val h = info.size.height
                if (w <= 0 || h <= 0 || w.toLong() * h > MAX_SOURCE_PIXELS) {
                    tooLarge = true
                    throw ImageTooLargeException()
                }
                val target = ImageScaling.fit(w, h)
                decoder.setTargetSize(target.width, target.height)
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = false
            }
        } catch (e: ImageTooLargeException) {
            if (tooLarge) return null else throw e
        }
        return bitmap
    }

    private fun decodeLegacy(file: File, format: ImageFormat): Bitmap? {
        if (format == ImageFormat.HEIF) throw IOException("HEIF needs Android 9")
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (w <= 0 || h <= 0) throw IOException("undecodable image")
        if (w.toLong() * h > MAX_SOURCE_PIXELS) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = ImageScaling.sampleSize(w, h)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val sampled = BitmapFactory.decodeFile(file.path, opts) ?: throw IOException("undecodable image")
        val target = ImageScaling.fit(sampled.width, sampled.height)
        val scaled = if (target.width != sampled.width || target.height != sampled.height) {
            sampled.scale(target.width, target.height).also { if (it !== sampled) sampled.recycle() }
        } else {
            sampled
        }
        // ImageDecoder applies EXIF orientation itself; BitmapFactory does not.
        val exif = if (format == ImageFormat.JPEG || format == ImageFormat.WEBP) ExifInterface(file.path) else null
        val rotation = exif?.rotationDegrees ?: 0
        val flipped = exif?.isFlipped ?: false
        if (rotation == 0 && !flipped) return scaled
        val matrix = Matrix().apply {
            if (flipped) postScale(-1f, 1f)
            postRotate(rotation.toFloat())
        }
        return Bitmap.createBitmap(scaled, 0, 0, scaled.width, scaled.height, matrix, true)
            .also { if (it !== scaled) scaled.recycle() }
    }

    /** JPEG has no alpha: flatten onto white so transparent areas don't turn black. */
    private fun opaqueArgb(src: Bitmap): Bitmap {
        if (!src.hasAlpha() && src.config == Bitmap.Config.ARGB_8888) return src
        val out = createBitmap(src.width, src.height)
        Canvas(out).apply {
            drawColor(FLATTEN_BACKGROUND)
            drawBitmap(src, 0f, 0f, null)
        }
        src.recycle()
        return out
    }

    override suspend fun accentOf(id: String): Int? = withContext(io) {
        val opts = BitmapFactory.Options().apply { inSampleSize = ACCENT_SAMPLE_SIZE }
        BitmapFactory.decodeFile(fileFor(id).path, opts)?.let { b ->
            try {
                accentOf(b)
            } finally {
                b.recycle()
            }
        }
    }

    private fun accentOf(bitmap: Bitmap): Int {
        val w = ACCENT_SAMPLE
        val h = (ACCENT_SAMPLE.toLong() * bitmap.height / bitmap.width).toInt().coerceIn(1, ACCENT_SAMPLE * 4)
        val small = bitmap.scale(w, h)
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        if (small !== bitmap) small.recycle()
        return AccentColor.fromPixels(pixels, fallback = ACCENT_FALLBACK)
    }

    companion object {
        const val IMAGES_DIR = "images"
        private const val IMPORT_DIR = "import"
        private const val MIME_JPEG = "image/jpeg"
        private const val JPEG_QUALITY = 90
        private const val REENCODE_SUFFIX = ".reencode"

        /** Largest file accepted from the picker. */
        const val MAX_INPUT_BYTES = 50L * 1024 * 1024

        /** Largest source image (decoded dimensions) accepted: 120 MP. */
        const val MAX_SOURCE_PIXELS = 120_000_000L
        private const val ACCENT_SAMPLE = 24
        private const val ACCENT_SAMPLE_SIZE = 8

        /** Pipeline constants, not UI colours: JPEG flattening background and a neutral accent fallback. */
        private const val FLATTEN_BACKGROUND = 0xFFFFFFFF.toInt()
        private const val ACCENT_FALLBACK = 0xFF8C867B.toInt()
        private val ID_PATTERN = Regex("[0-9a-fA-F-]{36}")
    }
}
