package io.github.akileshd.communis.feature.updates.data

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.akileshd.communis.core.common.IoDispatcher
import io.github.akileshd.communis.core.network.update.ReleaseVersion
import java.io.IOException
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** The installed app's own version, read from the package manager (buildConfig stays off, ARCHITECTURE.md → Updates). */
data class InstalledVersion(val name: String, val code: Long) {
    val release: ReleaseVersion? get() = ReleaseVersion.parse(name)
}

/** The changelog section bundled for this version (#208); empty in debug builds. */
fun interface WhatsNewSource {
    suspend fun text(): String
}

@Module
@InstallIn(SingletonComponent::class)
object UpdatesModule {
    @Provides
    @Singleton
    fun provideInstalledVersion(@ApplicationContext context: Context): InstalledVersion {
        val info = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }
        val code = info?.let { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) it.longVersionCode else @Suppress("DEPRECATION") it.versionCode.toLong() }
        return InstalledVersion(info?.versionName.orEmpty(), code ?: 0L)
    }

    @Provides
    fun provideWhatsNew(@ApplicationContext context: Context, @IoDispatcher io: CoroutineDispatcher): WhatsNewSource = WhatsNewSource {
        withContext(io) {
            try {
                context.assets.open(WHATS_NEW_ASSET).use { input ->
                    // Our own file, from CHANGELOG.md at build time; still read with a bound.
                    String(input.readNBytesCompat(WHATS_NEW_MAX_BYTES), Charsets.UTF_8).trim()
                }
            } catch (e: IOException) {
                ""
            }
        }
    }

    const val WHATS_NEW_ASSET = "whatsnew.md"
    private const val WHATS_NEW_MAX_BYTES = 64 * 1024

    private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
        val buffer = ByteArray(limit)
        var read = 0
        while (read < limit) {
            val n = read(buffer, read, limit - read)
            if (n < 0) break
            read += n
        }
        return buffer.copyOf(read)
    }
}
