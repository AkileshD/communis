package io.github.akileshd.communis.feature.share

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.content.IntentCompat
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import io.github.akileshd.communis.R
import io.github.akileshd.communis.app.MainActivity
import io.github.akileshd.communis.core.common.IoDispatcher
import io.github.akileshd.communis.core.storage.AppImageStore
import io.github.akileshd.communis.core.storage.BoundedCopy
import io.github.akileshd.communis.core.storage.ImageStore
import io.github.akileshd.communis.core.storage.ImageTooLargeException
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The only exported component besides the launcher (DECISIONS.md #108, #110; ARCHITECTURE.md →
 * Share target). It does as little as possible: check the intent, copy at most 50 MB of bytes into
 * `cacheDir/import`, hand the file to [PendingShareHolder], start [MainActivity] (with no extras)
 * and finish. It never decodes the image and never touches the database. No UI: a translucent
 * window that finishes as soon as the copy is done (`Theme.NoDisplay` can't wait for a copy).
 */
@AndroidEntryPoint
class ShareReceiverActivity : ComponentActivity() {
    @Inject lateinit var holder: PendingShareHolder

    @Inject lateinit var images: ImageStore

    @Inject @IoDispatcher lateinit var io: CoroutineDispatcher

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Recreated mid-copy (e.g. rotation): the first instance's copy was cancelled; nothing to resume.
        if (savedInstanceState != null) {
            finish()
            return
        }
        val decision = ShareIntentRules.decide(
            action = intent?.action,
            type = intent?.type,
            stream = intent?.let { IntentCompat.getParcelableExtra(it, Intent.EXTRA_STREAM, Uri::class.java) }?.parts(),
            clipItems = intent?.clipData?.let { clip -> (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri?.parts() } }.orEmpty(),
            ownPackage = packageName,
        )
        val uri = (decision as? ShareIntentRules.Decision.Accept)?.uri
        if (uri == null) {
            fail(R.string.share_failed)
            return
        }
        lifecycleScope.launch {
            val target = images.newImportFile()
            var handedOff = false
            try {
                val message = withContext(io) { copy(uri.toUri(), target) }
                if (message != null) {
                    fail(message)
                    return@launch
                }
                holder.hold(target)
                handedOff = true
                startActivity(Intent(this@ShareReceiverActivity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                finish()
            } finally {
                if (!handedOff) withContext(NonCancellable + io) { target.delete() }
            }
        }
    }

    /** Null on success, else the message to show. */
    private fun copy(uri: Uri, target: File): Int? = try {
        val input = contentResolver.openInputStream(uri) ?: throw IOException("no input")
        input.use { BoundedCopy.copy(it, target, AppImageStore.MAX_INPUT_BYTES) }
        null
    } catch (e: ImageTooLargeException) {
        R.string.error_image_too_large
    } catch (e: IOException) {
        R.string.share_failed
    } catch (e: SecurityException) {
        R.string.share_failed
    } catch (e: IllegalArgumentException) {
        R.string.share_failed
    }

    private fun fail(message: Int) {
        Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun Uri.parts() = ShareIntentRules.UriParts(toString(), scheme, authority)
}
