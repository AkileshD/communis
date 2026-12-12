package io.github.akileshd.communis.core.storage.drawing

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.akileshd.communis.core.common.IoDispatcher
import io.github.akileshd.communis.domain.model.DrawingContent
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

@Singleton
class AppDrawingStore @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val io: CoroutineDispatcher,
) : DrawingStore {
    private val dir: File get() = File(context.filesDir, DRAWINGS_DIR)

    override fun fileFor(id: String): File {
        require(ID_PATTERN.matches(id)) { "invalid drawing id" }
        return File(dir, id)
    }

    override suspend fun write(id: String, content: DrawingContent) = withContext(io) {
        val target = fileFor(id)
        dir.mkdirs()
        val temp = File(dir, "$id$TEMP_SUFFIX")
        try {
            FileOutputStream(temp).use { out ->
                out.write(StrokesCodec.encode(content))
                out.fd.sync()
            }
            if (!temp.renameTo(target)) throw IOException("could not move strokes into place")
        } finally {
            temp.delete()
        }
    }

    override suspend fun read(id: String): DrawingContent? = withContext(io) {
        val file = fileFor(id)
        if (!file.isFile || file.length() > StrokesCodec.MAX_BYTES) return@withContext null
        val bytes = try {
            file.readBytes()
        } catch (e: IOException) {
            return@withContext null
        }
        (StrokesCodec.decode(bytes) as? StrokesCodec.Result.Ok)?.content
    }

    override suspend fun delete(ids: Collection<String>) = withContext(io) {
        ids.forEach { fileFor(it).delete() }
    }

    override suspend fun deleteStrayFiles(knownIds: Set<String>, before: Instant): Int = withContext(io) {
        val cutoff = before.toEpochMilli()
        dir.listFiles().orEmpty().filter { it.isFile && it.name !in knownIds && it.lastModified() < cutoff }.count { it.delete() }
    }

    companion object {
        const val DRAWINGS_DIR = "drawings"
        private const val TEMP_SUFFIX = ".tmp"
        private val ID_PATTERN = Regex("[0-9a-fA-F-]{36}")
    }
}
