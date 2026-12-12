package io.github.akileshd.communis.feature.editor

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.akileshd.communis.app.MainActivity
import io.github.akileshd.communis.core.common.UuidIdGenerator
import io.github.akileshd.communis.core.database.MutableClock
import io.github.akileshd.communis.core.database.SandboxContext
import io.github.akileshd.communis.core.database.appContext
import io.github.akileshd.communis.core.database.inMemoryEncryptedDb
import io.github.akileshd.communis.core.database.repository.RoomImageRefRepository
import io.github.akileshd.communis.core.storage.AppImageStore
import io.github.akileshd.communis.core.storage.ImportImageResult
import io.github.akileshd.communis.core.storage.camera.AppCameraFiles
import io.github.akileshd.communis.domain.model.ImageSource
import io.github.akileshd.communis.feature.editor.ui.TakePhoto
import java.io.File
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The camera path on a real device (DECISIONS.md #141): our own capture intent, sent to a camera app in
 * another package that writes a JPEG to the granted URI; then the image pipeline, then the temp file goes.
 */
@RunWith(AndroidJUnit4::class)
class CameraCaptureTest {
    private val db = inMemoryEncryptedDb()
    private val sandbox = SandboxContext("camera")
    private val ids = UuidIdGenerator()
    private val refs = RoomImageRefRepository(db, MutableClock(), ids)
    /** The real app context: the FileProvider serves the app's own `cacheDir/camera/`. */
    private val camera = AppCameraFiles(appContext, ids, Dispatchers.IO)
    private val images = AppImageStore(appContext, refs, ids, Dispatchers.IO)
    private val made = mutableListOf<String>()

    @After fun tearDown() = runBlocking<Unit> {
        made.forEach { camera.delete(it) }
        images.delete(refs.allIds())
        db.close()
        sandbox.delete()
    }

    private fun shoot(uri: String, probe: String?): ActivityResult {
        val answer = CompletableFuture<ActivityResult>()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var launcher: ActivityResultLauncher<Intent>
            scenario.onActivity { activity ->
                launcher = activity.activityResultRegistry.register("camera-test", ActivityResultContracts.StartActivityForResult()) { answer.complete(it) }
                val intent = TakePhoto().createIntent(activity, uri.toUri()).setComponent(
                    ComponentName(InstrumentationRegistry.getInstrumentation().context.packageName, TestCameraActivity::class.java.name),
                )
                probe?.let { intent.putExtra(TestCameraActivity.EXTRA_PROBE, it) }
                launcher.launch(intent)
            }
            val result = answer.get(20, TimeUnit.SECONDS)
            scenario.moveToState(Lifecycle.State.RESUMED)
            scenario.onActivity { launcher.unregister() }
            return result
        }
    }

    @Test fun anotherAppWritesThePhotoAndItGoesThroughThePipeline() = runBlocking<Unit> {
        val capture = camera.newCapture().also { made += it.name }
        val other = camera.newCapture().also { made += it.name }
        assertEquals("content://${appContext.packageName}.camera/camera/${capture.name}", capture.uri)
        val result = shoot(capture.uri, probe = other.uri)
        assertEquals(Activity.RESULT_OK, result.resultCode)
        // Only the one granted URI was open to it.
        assertTrue(result.data?.getBooleanExtra(TestCameraActivity.RESULT_PROBE_DENIED, false) == true)
        val file = camera.fileFor(capture.name)
        assertTrue(file.length() > 0)
        val imported = images.importFile(file, ImageSource.CAMERA) as ImportImageResult.Success
        assertEquals(ImageSource.CAMERA, imported.image.source)
        assertEquals(1200 to 1600, imported.image.width to imported.image.height)
        assertTrue(images.fileFor(imported.image.id).length() > 0)
        assertFalse(file.exists())
    }

    @Test fun theProviderServesNothingOutsideTheCameraFolder() {
        val outside = File(appContext.cacheDir, "outside.jpg").apply { writeBytes(byteArrayOf(1)) }
        try {
            val r = runCatching { androidx.core.content.FileProvider.getUriForFile(appContext, "${appContext.packageName}.camera", outside) }
            assertTrue(r.exceptionOrNull() is IllegalArgumentException)
            val climb = "content://${appContext.packageName}.camera/camera/..%2Foutside.jpg".toUri()
            assertTrue(runCatching { appContext.contentResolver.openInputStream(climb)?.close() }.isFailure)
        } finally {
            outside.delete()
        }
    }

    @Test fun oldCapturesAreSweptAndFreshOnesKept() = runBlocking<Unit> {
        val files = AppCameraFiles(sandbox, ids, Dispatchers.IO)
        val dir = File(sandbox.cacheDir, AppCameraFiles.CAMERA_DIR).apply { mkdirs() }
        val now = System.currentTimeMillis()
        val old = File(dir, ids.newId() + ".jpg").apply { writeBytes(byteArrayOf(1)); setLastModified(now - 7_200_000) }
        val fresh = File(dir, ids.newId() + ".jpg").apply { writeBytes(byteArrayOf(1)) }
        assertEquals(1, files.deleteOlderThan(java.time.Instant.ofEpochMilli(now - 3_600_000)))
        assertFalse(old.exists())
        assertTrue(fresh.exists())
    }
}
