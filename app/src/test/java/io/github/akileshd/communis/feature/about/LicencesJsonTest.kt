package io.github.akileshd.communis.feature.about

import io.github.akileshd.communis.feature.about.data.LicencesJson
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LicencesJsonTest {
    @Test fun theBundledListParses() {
        // Unit tests run in app/; the asset is copied from third_party/ at build time.
        val text = File("../third_party/licences.json").readText()
        val entries = requireNotNull(LicencesJson.parse(text))
        assertTrue(entries.size >= 10)
        assertTrue(entries.any { it.name.startsWith("SQLCipher") })
        assertTrue(entries.all { it.url.startsWith("https://") })
    }

    @Test fun onlyHttpsLinksAreKept() {
        val entries = LicencesJson.parse("""[{"name":"A","licence":"MIT","url":"http://a"},{"name":"B","licence":"MIT","url":"https://b"}]""")
        assertEquals(listOf("B"), entries?.map { it.name })
    }

    @Test fun malformedIsNull() {
        assertNull(LicencesJson.parse("{"))
        assertNull(LicencesJson.parse("""[{"name":"A","licence":"MIT","url":"https://a","extra":1}]"""))
    }
}
