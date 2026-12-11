package io.github.akileshd.communis.feature.voice.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** RECORD_AUDIO, the app's only runtime permission (DECISIONS.md #122). */
interface MicPermission {
    fun isGranted(): Boolean

    /** API 33+: give the permission back once the process ends. No-op below. */
    fun revokeOnKill()
}

class AndroidMicPermission @Inject constructor(@ApplicationContext private val context: Context) : MicPermission {
    override fun isGranted(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    override fun revokeOnKill() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) context.revokeSelfPermissionOnKill(Manifest.permission.RECORD_AUDIO)
    }
}
