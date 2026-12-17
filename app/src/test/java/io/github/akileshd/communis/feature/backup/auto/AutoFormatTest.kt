package io.github.akileshd.communis.feature.backup.auto

import io.github.akileshd.communis.feature.backup.auto.domain.AutoFormatException
import io.github.akileshd.communis.feature.backup.auto.domain.AutoHeaders
import io.github.akileshd.communis.feature.backup.auto.domain.AutoInterval
import io.github.akileshd.communis.feature.backup.auto.domain.AutoKeyring
import io.github.akileshd.communis.feature.backup.auto.domain.AutoKeys
import io.github.akileshd.communis.feature.backup.auto.domain.AutoNames
import io.github.akileshd.communis.feature.backup.auto.domain.AutoSchedule
import io.github.akileshd.communis.feature.backup.auto.domain.BackupDownscale
import io.github.akileshd.communis.feature.backup.auto.domain.BackupDownscale.Step
import io.github.akileshd.communis.feature.backup.auto.domain.Ceiling
import io.github.akileshd.communis.feature.backup.auto.domain.Fingerprint
import io.github.akileshd.communis.feature.backup.auto.domain.Hkdf
import io.github.akileshd.communis.feature.backup.auto.domain.LeftOutStrip
import io.github.akileshd.communis.feature.backup.auto.domain.Rotation
import io.github.akileshd.communis.feature.backup.auto.domain.toHex
import io.github.akileshd.communis.feature.backup.audio
import io.github.akileshd.communis.feature.backup.entry
import io.github.akileshd.communis.feature.backup.id
import io.github.akileshd.communis.feature.backup.image
import io.github.akileshd.communis.feature.backup.journal
import io.github.akileshd.communis.feature.backup.marker
import io.github.akileshd.communis.feature.backup.picture
import io.github.akileshd.communis.feature.backup.voice
import java.security.SecureRandom
import java.time.Instant
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoFormatTest {
    private val random = SecureRandom()
    private val fast = 100_000

    @Test fun keyringOpensWithItsPasswordOnly() {
        val key = ByteArray(32).also(random::nextBytes)
        val keyId = ByteArray(16).also(random::nextBytes)
        val ring = AutoKeyring.create(key, keyId, "correct horse".toCharArray(), random, fast)
        assertEquals(AutoKeyring.SIZE, ring.size)
        val parsed = AutoKeyring.parse(ring)
        assertArrayEquals(keyId, parsed.keyId)
        assertArrayEquals(key, AutoKeyring.open(parsed, "correct horse".toCharArray()))
        assertThrows<AutoFormatException.WrongPassword> { AutoKeyring.open(parsed, "wrong horse".toCharArray()) }
    }

    @Test fun aTamperedKeyringNeverOpens() {
        val ring = AutoKeyring.create(ByteArray(32) { 1 }, ByteArray(16) { 2 }, "pw".toCharArray(), random, fast)
        // A changed key id (part of the AAD) fails the tag, as a wrong password does.
        val changed = ring.copyOf().also { it[20] = (it[20] + 1).toByte() }
        assertThrows<AutoFormatException.WrongPassword> { AutoKeyring.open(AutoKeyring.parse(changed), "pw".toCharArray()) }
        assertThrows<AutoFormatException.NotOurs> { AutoKeyring.parse("NOPE".toByteArray() + ring.copyOfRange(4, ring.size)) }
        assertThrows<AutoFormatException.Damaged> { AutoKeyring.parse(ring.copyOf(ring.size - 1)) }
        // Iterations out of bounds are refused before any key work.
        val slow = ring.copyOf().also { it[6] = 0x7f }
        assertThrows<AutoFormatException.Unsupported> { AutoKeyring.parse(slow) }
    }

    @Test fun hkdfMatchesRfc5869Case3() {
        val okm = Hkdf.derive(ByteArray(22) { 0x0b }, "", 42)
        assertEquals("8da4e775a563c18f715f802a063c5a31b8a11f5c5ee1879ec3454e5f3c738d2d9d201395faa4b61a96c8", okm.toHex())
    }

    @Test fun blobNamesDependOnKeyAndBytesOnly() {
        val a = AutoKeys(ByteArray(32) { 7 }, ByteArray(16))
        val b = AutoKeys(ByteArray(32) { 8 }, ByteArray(16))
        val n1 = a.blobName("photo".byteInputStream())
        assertEquals(n1, a.blobName("photo".byteInputStream()))
        assertNotEquals(n1, a.blobName("photo!".byteInputStream()))
        assertNotEquals(n1, b.blobName("photo".byteInputStream()))
        assertTrue(AutoNames.isBlob(AutoNames.blobFile(n1)))
    }

    @Test fun namesAreDatesAndHexOnly() {
        val at = Instant.parse("2026-12-17T09:05:03Z")
        assertEquals("snap-20261217-090503.cms", AutoNames.snapshot(at))
        assertEquals("snap-20261217-090503-before-restore.cms", AutoNames.snapshot(at, beforeRestore = true))
        assertTrue(AutoNames.isBeforeRestore(AutoNames.snapshot(at, true)))
        assertFalse(AutoNames.isSnapshot("snap-2026.cms"))
        assertFalse(AutoNames.isBlob("ABCD.cmb"))
        assertTrue(AutoNames.isTemp(AutoNames.temp(random)))
    }

    @Test fun headersReadBackAndRefuseOthers() {
        val ring = AutoKeyring.create(ByteArray(32), ByteArray(16), "pw".toCharArray(), random, fast)
        val prefix = AutoHeaders.newPrefix(random)
        val (header, keyring, params) = AutoHeaders.readSnapshot(AutoHeaders.snapshot(ring, prefix).inputStream())
        assertArrayEquals(ring, keyring)
        assertArrayEquals(prefix, params.noncePrefix)
        assertEquals(AutoHeaders.SNAPSHOT_HEADER_SIZE, header.size)
        assertThrows<AutoFormatException.NotOurs> { AutoHeaders.readSnapshot(AutoHeaders.blob(prefix).inputStream()) }
        assertEquals(AutoHeaders.BLOB_HEADER_SIZE, AutoHeaders.readBlob(AutoHeaders.blob(prefix).inputStream()).first.size)
    }

    @Test fun downscaleDecisions() {
        assertEquals(Step.AsIs, BackupDownscale.first(1200, 900, 250_000))
        assertEquals(Step.Encode(1600, 82), BackupDownscale.first(2560, 1920, 250_000))
        assertEquals(Step.Encode(1000, 82), BackupDownscale.first(1000, 700, 400_000))
        assertNull(BackupDownscale.next(Step.Encode(1600, 82), 300_000))
        assertEquals(Step.Encode(1600, 70), BackupDownscale.next(Step.Encode(1600, 82), 300_001))
        assertEquals(Step.Encode(1280, 70), BackupDownscale.next(Step.Encode(1600, 70), 400_000))
        assertNull(BackupDownscale.next(Step.Encode(1280, 70), 400_000))
        assertNull(BackupDownscale.next(Step.Encode(1000, 70), 400_000))
    }

    @Test fun schedule() {
        val day = 24 * 3_600_000L
        assertTrue(AutoSchedule.due(10 * day, null, AutoInterval.DAILY, false))
        assertFalse(AutoSchedule.due(10 * day, 10 * day - day + 1, AutoInterval.DAILY, false))
        assertTrue(AutoSchedule.due(10 * day, 9 * day, AutoInterval.DAILY, false))
        assertFalse(AutoSchedule.due(10 * day, 8 * day, AutoInterval.EVERY_3_DAYS, false))
        assertTrue(AutoSchedule.due(10 * day, 3 * day, AutoInterval.WEEKLY, false))
        // A clock set back, and a new version, both count as due.
        assertTrue(AutoSchedule.due(5 * day, 9 * day, AutoInterval.WEEKLY, false))
        assertTrue(AutoSchedule.due(10 * day, 10 * day, AutoInterval.WEEKLY, true))
    }

    @Test fun fingerprintIgnoresRowOrder() {
        val j = journal(entries = listOf(entry(1), entry(2)), images = listOf(image(10), image(11)))
        val reordered = j.copy(entries = j.entries.reversed(), images = j.images.reversed())
        assertEquals(Fingerprint.of(j, listOf("a", "b")), Fingerprint.of(reordered, listOf("b", "a")))
        assertNotEquals(Fingerprint.of(j, listOf("a")), Fingerprint.of(j, listOf("a", "b")))
        assertNotEquals(Fingerprint.of(j, listOf("a")), Fingerprint.of(j.copy(entries = listOf(entry(1, body = "edited"), entry(2))), listOf("a")))
    }

    @Test fun ceilingDropsVoiceThenPhotosOldestFirstNeverText() {
        fun c(p: String, bytes: Long, voice: Boolean, order: Long) = Ceiling.Candidate(p, p, bytes, voice, !voice, order)
        val all = listOf(c("v-old", 30, true, 1), c("v-new", 30, true, 9), c("p-old", 30, false, 1), c("p-new", 30, false, 9))
        assertEquals(emptyList<Ceiling.Candidate>(), Ceiling.fit(10, emptySet(), all, limit = 200)?.dropped)
        assertEquals(listOf("v-old"), Ceiling.fit(10, emptySet(), all, limit = 100)?.dropped?.map { it.path })
        assertEquals(listOf("v-old", "v-new", "p-old"), Ceiling.fit(10, emptySet(), all, limit = 45)?.dropped?.map { it.path })
        // Blobs kept snapshots already hold cost nothing more.
        assertEquals(0, Ceiling.fit(10, setOf("v-old", "v-new", "p-old", "p-new"), all, limit = 10)?.dropped?.size)
        assertNull(Ceiling.fit(500, emptySet(), all, limit = 100))
    }

    @Test fun rotationKeepsThreePlusOneBeforeRestore() {
        val names = (1..5).map { "snap-2026121$it-000000.cms" } + "snap-20261210-000000-before-restore.cms" + "snap-20261209-000000-before-restore.cms"
        assertEquals(listOf("snap-20261212-000000.cms", "snap-20261211-000000.cms"), Rotation.snapshotsToDelete(names))
        assertEquals(listOf("snap-20261209-000000-before-restore.cms"), Rotation.beforeRestoreToDelete(names))
        assertEquals(listOf("${"b".repeat(64)}.cmb"), Rotation.blobsToPrune(listOf("${"a".repeat(64)}.cmb", "${"b".repeat(64)}.cmb", "notes.txt"), setOf("a".repeat(64))))
    }

    @Test fun leftOutMediaLeaveTheirLinesAndCovers() {
        val j = journal(
            entries = listOf(entry(1, body = "before\n${voice(20)}\nmiddle\n${picture(10)}\nafter", cover = 10)),
            images = listOf(image(10)), audio = listOf(audio(20)), markers = listOf(marker(30, 20)),
        )
        val s = LeftOutStrip.strip(j, setOf("audio/${id(20)}", "images/${id(10)}"))
        assertEquals("before\nmiddle\nafter", s.entries.single().body)
        assertNull(s.entries.single().coverImageId)
        assertTrue(s.images.isEmpty() && s.audio.isEmpty() && s.markers.isEmpty())
        assertEquals(j, LeftOutStrip.strip(j, emptySet()))
    }

    private inline fun <reified T : Throwable> assertThrows(block: () -> Unit) {
        try {
            block()
        } catch (e: Throwable) {
            if (e is T) return
            throw AssertionError("expected ${T::class.simpleName}, got $e", e)
        }
        throw AssertionError("expected ${T::class.simpleName}")
    }
}
