package io.github.akileshd.communis.core.network.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseVersionTest {
    private fun tag(s: String) = ReleaseVersion.parseTag(s)

    @Test fun parsesTags() {
        assertEquals(ReleaseVersion(1, 0, 0), tag("v1.0.0"))
        assertEquals(ReleaseVersion(1, 10, 0), tag("v1.10.0"))
        assertEquals(ReleaseVersion(999, 999, 999), tag("v999.999.999"))
        assertEquals(ReleaseVersion(0, 0, 1), tag("v0.0.1"))
    }

    @Test fun comparesNumericallyNotAsText() {
        assertTrue(ReleaseVersion.isNewer(ReleaseVersion(1, 10, 0), ReleaseVersion(1, 9, 9)))
        assertTrue(ReleaseVersion.isNewer(ReleaseVersion(2, 0, 0), ReleaseVersion(1, 99, 99)))
        assertTrue(ReleaseVersion.isNewer(ReleaseVersion(1, 0, 1), ReleaseVersion(1, 0, 0)))
        assertFalse(ReleaseVersion.isNewer(ReleaseVersion(1, 0, 0), ReleaseVersion(1, 0, 0)))
        assertFalse(ReleaseVersion.isNewer(ReleaseVersion(1, 9, 9), ReleaseVersion(1, 10, 0)))
    }

    @Test fun rejectsMalformedTags() {
        listOf(
            "1.0.0", "V1.0.0", "v1.0", "v1", "v1.0.0.0", "v1.0.0-rc1", "v1.0.0+1", " v1.0.0", "v1.0.0 ", "v1.0.0\n",
            "v01.0.0", "v1.00.0", "v1.0.07", "v1000.0.0", "v1.1000.0", "v99999999999.0.0", "v-1.0.0", "v1..0", "",
            "v", "v١.٠.٠", "latest", "vX.Y.Z",
        ).forEach { assertNull("'$it' must not parse", tag(it)) }
    }

    @Test fun parsesInstalledVersionNamesWithoutV() {
        assertEquals(ReleaseVersion(1, 2, 3), ReleaseVersion.parse("1.2.3"))
        assertNull(ReleaseVersion.parse("v1.2.3"))
        assertNull(ReleaseVersion.parse("1.2.3-debug"))
    }

    @Test fun printsWithoutV() = assertEquals("1.10.0", ReleaseVersion(1, 10, 0).toString())
}
