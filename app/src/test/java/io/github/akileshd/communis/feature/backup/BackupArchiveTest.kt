package io.github.akileshd.communis.feature.backup

import io.github.akileshd.communis.feature.backup.data.ArchiveException
import io.github.akileshd.communis.feature.backup.data.ArchiveSource
import io.github.akileshd.communis.feature.backup.data.BackupArchive
import io.github.akileshd.communis.feature.backup.data.BackupLimits
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The zip inside the backup: order, names, sizes and hashes checked while reading (#192, #196). */
class BackupArchiveTest {
    @get:Rule val tmp = TemporaryFolder()

    private val manifest = "{\"m\":1}".toByteArray()
    private val journal = "{\"j\":2}".toByteArray()

    private fun file(name: String, bytes: ByteArray) = File(tmp.root, name).apply { writeBytes(bytes) }

    /** What the manifest would say: path → (size, sha256). */
    private fun expected(files: Map<String, ByteArray>) =
        (mapOf("journal.json" to journal) + files).mapValues { (_, b) -> b.size.toLong() to BackupArchive.sha256(b) }

    private suspend fun written(files: Map<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        val media = files.entries.mapIndexed { i, (path, bytes) ->
            val f = file("src$i", bytes)
            ArchiveSource(path, f) to BackupArchive.facts(f)
        }
        BackupArchive.write(out, manifest, journal, media) {}
        return out.toByteArray()
    }

    private suspend fun read(zip: ByteArray, expected: Map<String, Pair<Long, String>>) =
        BackupArchive.read(ByteArrayInputStream(zip), tmp.newFolder(), { expected }) { _, _ -> }

    private fun zipOf(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z -> entries.forEach { (n, b) -> z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() } }
        return out.toByteArray()
    }

    private val img = "images/${id(20)}"
    private val aud = "audio/${id(30)}"

    @Test fun roundTrips() = runTest {
        val files = mapOf(img to ByteArray(5000) { it.toByte() }, aud to ByteArray(10) { 7 })
        val read = read(written(files), expected(files))
        assertArrayEquals(manifest, read.manifest)
        assertArrayEquals(journal, read.journal)
        assertEquals(files.keys, read.files.keys)
        files.forEach { (p, b) -> assertArrayEquals(b, read.files.getValue(p).readBytes()) }
    }

    @Test fun aChangedFileIsCaughtByItsHash() = runTest {
        val files = mapOf(img to ByteArray(100) { 1 })
        val lying = expected(mapOf(img to ByteArray(100) { 2 }))
        assertThrows(ArchiveException.Damaged::class.java) { kotlinx.coroutines.runBlocking { read(written(files), lying) } }
    }

    @Test fun theManifestMustComeFirstAndTheJournalSecond() = runTest {
        val exp = expected(emptyMap())
        assertThrows(ArchiveException.Damaged::class.java) {
            kotlinx.coroutines.runBlocking { read(zipOf("journal.json" to journal, "manifest.json" to manifest), exp) }
        }
        assertThrows(ArchiveException.Damaged::class.java) {
            kotlinx.coroutines.runBlocking { read(zipOf("manifest.json" to manifest, img to ByteArray(1)), exp) }
        }
    }

    @Test fun badNamesAreRefused() = runTest {
        for (name in listOf("../evil", "/abs", "images/../../x", "images/ABCDEF00-0000-4000-8000-000000000020", "images/", "lib/${id(1)}")) {
            val b = ByteArray(3)
            val exp = expected(mapOf(name to b))
            assertThrows(name, ArchiveException.Damaged::class.java) {
                kotlinx.coroutines.runBlocking { read(zipOf("manifest.json" to manifest, "journal.json" to journal, name to b), exp) }
            }
        }
    }

    @Test fun unlistedAndMissingFilesAreRefused() = runTest {
        val b = ByteArray(3)
        val base = arrayOf("manifest.json" to manifest, "journal.json" to journal)
        assertThrows(ArchiveException.Damaged::class.java) { kotlinx.coroutines.runBlocking { read(zipOf(*base, img to b), expected(emptyMap())) } }
        assertThrows(ArchiveException.Damaged::class.java) { kotlinx.coroutines.runBlocking { read(zipOf(*base), expected(mapOf(img to b))) } }
    }

    @Test fun aFileLongerThanListedOrOverItsKindsLimitIsRefused() = runTest {
        val base = arrayOf("manifest.json" to manifest, "journal.json" to journal)
        val big = ByteArray(10)
        val listedShort = expected(mapOf(img to big)).toMutableMap().also { it[img] = 5L to it.getValue(img).second }
        assertThrows(ArchiveException.Damaged::class.java) { kotlinx.coroutines.runBlocking { read(zipOf(*base, img to big), listedShort) } }
        val strokes = "drawings/${id(40)}"
        val listedHuge = expected(mapOf(strokes to big)).toMutableMap().also { it[strokes] = BackupLimits.MAX_STROKES_BYTES + 1 to it.getValue(strokes).second }
        assertThrows(ArchiveException.TooLarge::class.java) { kotlinx.coroutines.runBlocking { read(zipOf(*base, strokes to big), listedHuge) } }
    }

    @Test fun aZipBombManifestIsStoppedWhileReading() = runTest {
        // 40 MiB of zeros compresses to almost nothing; the 32 MiB manifest limit stops it.
        val bomb = ByteArray(40 shl 20)
        assertThrows(ArchiveException.TooLarge::class.java) { kotlinx.coroutines.runBlocking { read(zipOf("manifest.json" to bomb), emptyMap()) } }
    }
}
