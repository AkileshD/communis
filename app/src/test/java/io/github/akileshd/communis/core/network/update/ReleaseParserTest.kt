package io.github.akileshd.communis.core.network.update

import org.junit.Assert.assertEquals
import org.junit.Test

class ReleaseParserTest {
    private fun parse(body: String) = ReleaseParser.parse(body)
    private val failedMalformed = UpdateCheckResult.Failed(UpdateFailure.Malformed)

    @Test fun readsTheTagOfAPublishedRelease() = assertEquals(
        UpdateCheckResult.Latest(ReleaseVersion(1, 1, 0)),
        parse("""{"tag_name":"v1.1.0","draft":false,"prerelease":false}"""),
    )

    @Test fun ignoresExtraFields() = assertEquals(
        UpdateCheckResult.Latest(ReleaseVersion(1, 2, 3)),
        parse(
            """{"url":"https://x","id":1,"assets":[{"name":"a.apk"}],"tag_name":"v1.2.3","body":"# notes",
               "draft":false,"author":{"login":"x"},"prerelease":false,"html_url":"https://evil.example"}""",
        ),
    )

    @Test fun draftsAndPrereleasesAreIgnored() {
        val notARelease = UpdateCheckResult.Failed(UpdateFailure.NotARelease)
        assertEquals(notARelease, parse("""{"tag_name":"v9.0.0","draft":true,"prerelease":false}"""))
        assertEquals(notARelease, parse("""{"tag_name":"v9.0.0","draft":false,"prerelease":true}"""))
    }

    @Test fun missingOrWrongFieldsAreMalformed() {
        listOf(
            """{"draft":false,"prerelease":false}""",
            """{"tag_name":"v1.0.0","prerelease":false}""",
            """{"tag_name":"v1.0.0","draft":false}""",
            """{"tag_name":null,"draft":false,"prerelease":false}""",
            """{"tag_name":1,"draft":false,"prerelease":false}""",
            """{"tag_name":"v1.0.0","draft":"no","prerelease":false}""",
            """{"tag_name":"1.0.0","draft":false,"prerelease":false}""",
            """{"tag_name":"v1.0.0-beta","draft":false,"prerelease":false}""",
        ).forEach { assertEquals(it, failedMalformed, parse(it)) }
    }

    @Test fun nonJsonIsMalformed() {
        listOf("", "<html>rate limited</html>", "[]", "null", "{", "tag_name=v1.0.0", "\u0000\u0001")
            .forEach { assertEquals(it, failedMalformed, parse(it)) }
    }
}
