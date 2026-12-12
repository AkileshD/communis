package io.github.akileshd.communis.feature.editor.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.result.contract.ActivityResultContracts

/**
 * `ACTION_IMAGE_CAPTURE` writing into our FileProvider (DECISIONS.md #141). The write grant for that
 * one URI is set explicitly instead of relying on the platform adding it.
 */
internal class TakePhoto : ActivityResultContracts.TakePicture() {
    override fun createIntent(context: Context, input: Uri): Intent = super.createIntent(context, input).apply {
        clipData = ClipData.newRawUri(null, input)
        addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    companion object {
        /** True if some app answers the camera intent (visible through the manifest's one `<queries>` entry). */
        fun isAvailable(context: Context): Boolean =
            Intent(MediaStore.ACTION_IMAGE_CAPTURE).resolveActivity(context.packageManager) != null
    }
}
