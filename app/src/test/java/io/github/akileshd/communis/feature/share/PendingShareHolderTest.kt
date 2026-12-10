package io.github.akileshd.communis.feature.share

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PendingShareHolderTest {
    private val dir: File = Files.createTempDirectory("pending").toFile()

    @After fun tearDown() {
        dir.deleteRecursively()
    }

    private fun file(name: String) = File(dir, name).apply { writeText(name) }

    @Test fun holdingANewShareDeletesThePreviousPendingFile() = runTest {
        val holder = PendingShareHolder(backgroundScope)
        val a = file("a")
        val b = file("b")
        holder.hold(a)
        holder.hold(b)
        runCurrent()
        assertFalse(a.exists())
        assertTrue(b.exists())
        assertEquals(2, holder.arrivals.value)
        assertTrue(holder.routeTo("editor"))
        assertEquals(b, holder.claim("editor"))
    }

    @Test fun onlyTheRoutedEditorCanClaimAndOnlyOnce() = runTest {
        val holder = PendingShareHolder(backgroundScope)
        val a = file("a")
        holder.hold(a)
        assertTrue(holder.routeTo("one"))
        assertFalse(holder.hasPending)
        assertNull(holder.claim("other"))
        assertEquals(a, holder.claim("one"))
        assertNull(holder.claim("one"))
        assertFalse("nothing left to route", holder.routeTo("one"))
    }

    @Test fun releaseDropsAnUnclaimedDeliveryAndStopsWaiting() = runTest {
        val holder = PendingShareHolder(backgroundScope)
        holder.awaitWeb("editor")
        val a = file("a")
        holder.hold(a)
        holder.routeTo("editor")
        holder.release("editor")
        runCurrent()
        assertFalse(a.exists())
        assertNull(holder.delivery.value)
        assertNull(holder.webWaiter.value)
    }

    @Test fun discardAllDeletesEverything() = runTest {
        val holder = PendingShareHolder(backgroundScope)
        val routed = file("routed")
        val pending = file("pending")
        holder.hold(routed)
        holder.routeTo("x")
        holder.hold(pending)
        holder.awaitWeb("y")
        holder.discardAll()
        runCurrent()
        assertFalse(routed.exists())
        assertFalse(pending.exists())
        assertFalse(holder.hasPending)
        assertNull(holder.webWaiter.value)
    }

    @Test fun claimingClearsTheWebWaiter() = runTest {
        val holder = PendingShareHolder(backgroundScope)
        holder.awaitWeb("w")
        holder.hold(file("a"))
        holder.routeTo("w")
        holder.claim("w")
        assertNull(holder.webWaiter.value)
    }
}
