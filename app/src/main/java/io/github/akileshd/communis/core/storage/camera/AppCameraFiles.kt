package io.github.akileshd.communis.core.storage.camera

import android.content.Context
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.akileshd.communis.core.common.IdGenerator
import io.github.akileshd.communis.core.common.IoDispatcher
import java.io.File
import java.io.IOException
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

@Singleton
class AppCameraFiles @Inject constructor(
    @ApplicationContext private val context: Context,
    private val ids: IdGenerator,
    @IoDispatcher private val io: CoroutineDispatcher,
) : CameraFiles {
    private val dir: File get() = File(context.cacheDir, CAMERA_DIR)

    override suspend fun newCapture(): CameraFiles.Capture = withContext(io) {
        val name = ids.newId() + EXTENSION
        dir.mkdirs()
        val file = fileFor(name)
        // Created empty, so the sweep and "the camera wrote nothing" have something to look at.
        if (!file.createNewFile()) throw IOException("could not create the capture file")
        CameraFiles.Capture(name, FileProvider.getUriForFile(context, context.packageName + AUTHORITY_SUFFIX, file).toString())
    }

    override fun fileFor(name: String): File {
        require(NAME_PATTERN.matches(name)) { "invalid capture name" }
        return File(dir, name)
    }

    override suspend fun delete(name: String) {
        withContext(io) { fileFor(name).delete() }
    }

    override suspend fun deleteOlderThan(before: Instant): Int = withContext(io) {
        val cutoff = before.toEpochMilli()
        dir.listFiles().orEmpty().count { it.isFile && it.lastModified() < cutoff && it.delete() }
    }

    companion object {
        const val CAMERA_DIR = "camera"

        /** Matches the provider in the manifest; `ShareIntentRules` refuses it as our own authority. */
        const val AUTHORITY_SUFFIX = ".camera"
        private const val EXTENSION = ".jpg"
        private val NAME_PATTERN = Regex("""[0-9a-fA-F-]{36}\.jpg""")
    }
}
