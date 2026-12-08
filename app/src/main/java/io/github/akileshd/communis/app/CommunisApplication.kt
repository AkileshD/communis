package io.github.akileshd.communis.app

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class CommunisApplication : Application(), SingletonImageLoader.Factory {
    /**
     * Coil reads only our own app-private files (no network module, DECISIONS.md #65). No disk
     * cache: thumbnails are decoded on the fly and nothing derived from user images is written out.
     */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .diskCache(null)
            .build()
}
