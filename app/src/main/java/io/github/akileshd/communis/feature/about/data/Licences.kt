package io.github.akileshd.communis.feature.about.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.akileshd.communis.core.common.IoDispatcher
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * One entry of `third_party/licences.json` (DECISIONS.md #209), bundled as an asset. [covers] lists the Maven
 * groups or modules it stands for; the build's `checkThirdPartyNotices` keeps it in step with the release classpath.
 */
@Serializable
data class LicenceEntry(
    val name: String,
    val licence: String,
    val url: String,
    val covers: List<String> = emptyList(),
)

/** Our own file, parsed strictly: an unknown key is a mistake in the list, not something to skip. */
object LicencesJson {
    private val json = Json { ignoreUnknownKeys = false }

    fun parse(text: String): List<LicenceEntry>? = try {
        json.decodeFromString<List<LicenceEntry>>(text).filter { it.url.startsWith("https://") }
    } catch (e: SerializationException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }
}

class LicencesSource @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    suspend fun load(): List<LicenceEntry> = withContext(io) {
        try {
            context.assets.open(ASSET).use { LicencesJson.parse(it.readBytes().decodeToString()) }.orEmpty()
        } catch (e: IOException) {
            emptyList()
        }
    }

    companion object {
        const val ASSET = "licences.json"
    }
}
