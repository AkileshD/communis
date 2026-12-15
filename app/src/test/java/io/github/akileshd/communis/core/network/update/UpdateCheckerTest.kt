package io.github.akileshd.communis.core.network.update

import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.net.URL
import java.security.cert.Certificate
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A connection that records what the checker asked for and answers from memory: no real network. */
private class FakeConnection(
    url: URL,
    private val code: Int = 200,
    private val body: ByteArray = """{"tag_name":"v1.1.0","draft":false,"prerelease":false}""".toByteArray(),
    private val failOnResponse: Boolean = false,
) : HttpsURLConnection(url) {
    var disconnected = false
    var headersAtRequest: Map<String, List<String>> = emptyMap()

    override fun getResponseCode(): Int {
        headersAtRequest = requestProperties
        if (failOnResponse) throw IOException("timeout")
        return code
    }

    override fun getInputStream(): InputStream = ByteArrayInputStream(body)
    override fun connect() = Unit
    override fun disconnect() { disconnected = true }
    override fun usingProxy() = false
    override fun getCipherSuite() = "fake"
    override fun getLocalCertificates(): Array<Certificate>? = null
    override fun getServerCertificates(): Array<Certificate> = emptyArray()
}

class UpdateCheckerTest {
    private val lines = mutableListOf<String>()
    private val opened = mutableListOf<URL>()

    private fun checker(make: (URL) -> FakeConnection): Pair<UpdateChecker, () -> FakeConnection> {
        var last: FakeConnection? = null
        val factory = UpdateConnectionFactory { url -> opened += url; make(url).also { last = it } }
        return UpdateChecker(factory, { lines += it }, StandardTestDispatcher()) to { checkNotNull(last) }
    }

    @Test fun sendsExactlyOneGetWithTwoHeaders() {
        val (c, last) = checker { FakeConnection(it) }
        assertEquals(UpdateCheckResult.Latest(ReleaseVersion(1, 1, 0)), c.fetch())
        val conn = last()
        assertEquals(listOf(URL("https://api.github.com/repos/AkileshD/communis/releases/latest")), opened)
        assertEquals("GET", conn.requestMethod)
        assertEquals(
            mapOf("Accept" to listOf("application/vnd.github+json"), "User-Agent" to listOf("communis")),
            conn.headersAtRequest,
        )
        assertEquals(10_000, conn.connectTimeout)
        assertEquals(10_000, conn.readTimeout)
        assertFalse(conn.instanceFollowRedirects)
        assertFalse(conn.useCaches)
        assertFalse(conn.doOutput)
        assertTrue(conn.disconnected)
        assertEquals(null, conn.url.query)
        assertEquals(listOf("GET https://api.github.com/repos/AkileshD/communis/releases/latest headers=[Accept, User-Agent]"), lines)
    }

    @Test fun anythingButOkIsAQuietFailure() {
        listOf(201, 204, 301, 302, 304, 403, 404, 429, 500, 503).forEach { code ->
            val (c, last) = checker { FakeConnection(it, code = code) }
            assertEquals("HTTP $code", UpdateCheckResult.Failed(UpdateFailure.Http), c.fetch())
            assertTrue(last().disconnected)
        }
    }

    @Test fun networkErrorsAreQuiet() {
        val (c, _) = checker { FakeConnection(it, failOnResponse = true) }
        assertEquals(UpdateCheckResult.Failed(UpdateFailure.Network), c.fetch())
        val failing = UpdateChecker({ throw IOException("no route") }, { lines += it }, StandardTestDispatcher())
        assertEquals(UpdateCheckResult.Failed(UpdateFailure.Network), failing.fetch())
    }

    @Test fun oversizedAnswersAreIgnoredNotTruncated() {
        val pad = " ".repeat(UpdateChecker.MAX_BYTES)
        val (c, _) = checker { FakeConnection(it, body = """{"tag_name":"v2.0.0","draft":false,"prerelease":false}$pad""".toByteArray()) }
        assertEquals(UpdateCheckResult.Failed(UpdateFailure.TooLarge), c.fetch())
    }

    @Test fun anAnswerOfExactlyTheLimitIsRead() {
        val json = """{"tag_name":"v2.0.0","draft":false,"prerelease":false}"""
        val body = (json + " ".repeat(UpdateChecker.MAX_BYTES - json.length)).toByteArray()
        assertEquals(UpdateChecker.MAX_BYTES, body.size)
        val (c, _) = checker { FakeConnection(it, body = body) }
        assertEquals(UpdateCheckResult.Latest(ReleaseVersion(2, 0, 0)), c.fetch())
    }

    @Test fun readAtMostStopsAtTheLimit() {
        assertEquals(3, UpdateChecker.readAtMost(ByteArrayInputStream(ByteArray(3)), 3)?.size)
        assertEquals(null, UpdateChecker.readAtMost(ByteArrayInputStream(ByteArray(4)), 3))
        assertEquals(0, UpdateChecker.readAtMost(ByteArrayInputStream(ByteArray(0)), 3)?.size)
    }

    @Test fun malformedBodiesAreQuiet() {
        val (c, _) = checker { FakeConnection(it, body = "<html>hi</html>".toByteArray()) }
        assertEquals(UpdateCheckResult.Failed(UpdateFailure.Malformed), c.fetch())
    }

    @Test fun getItOpensAConstantPage() {
        assertEquals("https://github.com/AkileshD/communis/releases/latest", UpdateChecker.RELEASES_PAGE)
        assertEquals(setOf("api.github.com"), UpdateChecker.ALLOWED_HOSTS)
    }
}
