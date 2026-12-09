package io.github.akileshd.communis.core.storage

import io.github.akileshd.communis.domain.model.ImageRef
import io.github.akileshd.communis.domain.model.ImageSource
import io.github.akileshd.communis.testing.FakeImageRefRepository
import io.github.akileshd.communis.testing.FakeImageStore
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class OrphanImageSweeperTest {
    private val now = Instant.parse("2026-12-09T12:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val refs = FakeImageRefRepository()
    private val store = FakeImageStore(refs)

    private fun ref(id: String, age: Duration) =
        ImageRef(id, ImageSource.DEVICE, 10, 10, "image/jpeg", 1, now - age).also { refs.refs[id] = it }

    @Test fun removesOldOrphansOnly() = runTest {
        ref("used", Duration.ofDays(3))
        ref("orphan-old", Duration.ofHours(2))
        ref("orphan-new", Duration.ofMinutes(5)) // maybe an import in progress
        refs.referenced = { it == "used" }
        store.files += mapOf(
            "used" to now - Duration.ofDays(3),
            "orphan-old" to now - Duration.ofHours(2),
            "orphan-new" to now - Duration.ofMinutes(5),
            "no-ref-old" to now - Duration.ofDays(1),
            "no-ref-new" to now - Duration.ofMinutes(1),
        )
        val result = OrphanImageSweeper(refs, store, clock).sweep()
        assertEquals(OrphanImageSweeper.Result.Swept(refs = 1, files = 1), result)
        assertEquals(setOf("used", "orphan-new"), refs.refs.keys)
        assertEquals(listOf("orphan-old"), store.deleted)
        // orphan-old's file goes with its ref; no-ref-old is a stray file; recent files stay.
        assertEquals(setOf("used", "orphan-new", "no-ref-new"), store.files.keys)
    }
}
