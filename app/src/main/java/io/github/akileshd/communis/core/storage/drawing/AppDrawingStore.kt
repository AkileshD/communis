package io.github.akileshd.communis.core.storage.drawing

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.akileshd.communis.core.common.IoDispatcher
import java.io.File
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

    override suspend fun delete(ids: Collection<String>) = withContext(io) {
        ids.forEach { fileFor(it).delete() }
    }

    override suspend fun deleteStrayFiles(knownIds: Set<String>, before: Instant): Int = withContext(io) {
        val cutoff = before.toEpochMilli()
        dir.listFiles().orEmpty().filter { it.isFile && it.name !in knownIds && it.lastModified() < cutoff }.count { it.delete() }
    }

    companion object {
        const val DRAWINGS_DIR = "drawings"
        private val ID_PATTERN = Regex("[0-9a-fA-F-]{36}")
    }
}
