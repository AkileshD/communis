package io.github.akileshd.communis.core.network.update

import android.util.Log
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.akileshd.communis.core.common.IoDispatcher
import java.io.IOException
import java.io.InputStream
import java.net.URL
import javax.inject.Inject
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Opens the one connection. Injected so tests pass a fake: no real network in tests (DECISIONS.md #206). */
fun interface UpdateConnectionFactory {
    @Throws(IOException::class)
    fun open(url: URL): HttpsURLConnection
}

/** One line per request (method, URL, header names) in debug builds; release builds strip `Log` (R8). */
fun interface UpdateRequestLog {
    fun request(line: String)
}

/**
 * The only code in communis that opens a network connection (CLAUDE.md §5, DECISIONS.md #202, #206; the build's
 * `checkSourceRules` fails if network APIs appear in any other file). It asks GitHub for the latest release of
 * communis and returns its version number, nothing else. It sends no user, journal or device data: one GET, two
 * headers, no cookies, no auth, no query.
 */
class UpdateChecker @Inject constructor(
    private val connections: UpdateConnectionFactory,
    private val log: UpdateRequestLog,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    suspend fun latest(): UpdateCheckResult = withContext(io) { fetch() }

    internal fun fetch(): UpdateCheckResult {
        val url = URL(RELEASES_API)
        if (url.protocol != "https" || url.host !in ALLOWED_HOSTS || url.query != null) {
            return UpdateCheckResult.Failed(UpdateFailure.Refused)
        }
        val connection = try {
            connections.open(url)
        } catch (e: IOException) {
            return UpdateCheckResult.Failed(UpdateFailure.Network)
        }
        return try {
            connection.requestMethod = "GET"
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.doOutput = false
            connection.setRequestProperty("Accept", ACCEPT)
            connection.setRequestProperty("User-Agent", USER_AGENT)
            log.request("GET $RELEASES_API headers=${connection.requestProperties.keys.sorted()}")
            if (connection.responseCode != HttpsURLConnection.HTTP_OK) {
                UpdateCheckResult.Failed(UpdateFailure.Http)
            } else {
                val body = connection.inputStream.use { readAtMost(it, MAX_BYTES) }
                if (body == null) UpdateCheckResult.Failed(UpdateFailure.TooLarge) else ReleaseParser.parse(body.decodeToString())
            }
        } catch (e: IOException) {
            UpdateCheckResult.Failed(UpdateFailure.Network)
        } catch (e: IllegalStateException) {
            UpdateCheckResult.Failed(UpdateFailure.Network)
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val OWNER_REPO = "AkileshD/communis"
        const val RELEASES_API = "https://api.github.com/repos/$OWNER_REPO/releases/latest"

        /** What "Get it" and "Releases page" open, always this constant; nothing from the response (#206). */
        const val RELEASES_PAGE = "https://github.com/$OWNER_REPO/releases/latest"
        const val ACCEPT = "application/vnd.github+json"
        const val USER_AGENT = "communis"
        const val TIMEOUT_MS = 10_000
        const val MAX_BYTES = 256 * 1024
        val ALLOWED_HOSTS = setOf("api.github.com")

        /** Reads at most [limit] bytes; null if the stream has more (the answer is then ignored, never truncated). */
        internal fun readAtMost(input: InputStream, limit: Int): ByteArray? {
            val buffer = ByteArray(limit + 1)
            var read = 0
            while (read < buffer.size) {
                val n = input.read(buffer, read, buffer.size - read)
                if (n < 0) break
                read += n
            }
            return if (read > limit) null else buffer.copyOf(read)
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
object UpdateNetworkModule {
    @Provides
    fun provideConnectionFactory(): UpdateConnectionFactory = UpdateConnectionFactory { url ->
        url.openConnection() as? HttpsURLConnection ?: throw IOException("not an HTTPS connection")
    }

    @Provides
    fun provideRequestLog(): UpdateRequestLog = UpdateRequestLog { Log.d("communis.update", it) }
}
