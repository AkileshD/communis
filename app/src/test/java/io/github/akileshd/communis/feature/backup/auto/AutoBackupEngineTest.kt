package io.github.akileshd.communis.feature.backup.auto

import io.github.akileshd.communis.core.storage.ImageStore
import io.github.akileshd.communis.core.storage.audio.AudioStore
import io.github.akileshd.communis.core.storage.drawing.DrawingStore
import io.github.akileshd.communis.feature.backup.audio
import io.github.akileshd.communis.feature.backup.auto.data.Area
import io.github.akileshd.communis.feature.backup.auto.data.AutoBackupEngine
import io.github.akileshd.communis.feature.backup.auto.data.BackupFolder
import io.github.akileshd.communis.feature.backup.auto.data.BackupImageEncoder
import io.github.akileshd.communis.feature.backup.auto.data.FolderFile
import io.github.akileshd.communis.feature.backup.auto.data.MissingMediaFile
import io.github.akileshd.communis.feature.backup.auto.data.WriteOutcome
import io.github.akileshd.communis.feature.backup.auto.domain.AutoFormatException
import io.github.akileshd.communis.feature.backup.auto.domain.AutoKeyring
import io.github.akileshd.communis.feature.backup.auto.domain.AutoKeys
import io.github.akileshd.communis.feature.backup.auto.domain.AutoNames
import io.github.akileshd.communis.feature.backup.auto.domain.LeftOutReason
import io.github.akileshd.communis.feature.backup.data.BackupRepository
import io.github.akileshd.communis.feature.backup.data.JournalDto
import io.github.akileshd.communis.feature.backup.data.MediaFacts
import io.github.akileshd.communis.feature.backup.domain.MergePlan
import io.github.akileshd.communis.feature.backup.domain.PhoneState
import io.github.akileshd.communis.feature.backup.entry
import io.github.akileshd.communis.feature.backup.id
import io.github.akileshd.communis.feature.backup.image
import io.github.akileshd.communis.feature.backup.journal
import io.github.akileshd.communis.feature.backup.voice
import io.github.akileshd.communis.testing.FakeAudioStore
import io.github.akileshd.communis.testing.FakeDrawingStore
import io.github.akileshd.communis.testing.FakeImageStore
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AutoBackupEngineTest {
    @get:Rule val tmp = TemporaryFolder()

    private val random = SecureRandom()
    private val clock = TickClock()
    private val files by lazy { tmp.newFolder("files") }
    private val folder by lazy { DirFolder(tmp.newFolder("picked")) }
    private val repo = JournalRepo()
    private val images = object : ImageStore by FakeImageStore() {
        override fun fileFor(id: String) = File(files, "images/$id")
    }
    private val audioStore = object : AudioStore by FakeAudioStore() {
        override fun fileFor(id: String) = File(files, "audio/$id")
    }
    private val drawingStore = object : DrawingStore by FakeDrawingStore() {
        override fun fileFor(id: String) = File(files, "drawings/$id")
    }
    private val engine by lazy {
        AutoBackupEngine(repo, images, audioStore, drawingStore, ShrinkingEncoder(), 10100, clock, tmp.newFolder("scratch"))
    }
    private val dataKey = ByteArray(32).also(random::nextBytes)
    private val keyId = ByteArray(16).also(random::nextBytes)
    private val keys = AutoKeys(dataKey, keyId)
    private val keyring = AutoKeyring.create(dataKey, keyId, "pw".toCharArray(), random, 100_000)

    private fun media(path: String, bytes: ByteArray) = File(files, path).apply { parentFile?.mkdirs(); writeBytes(bytes) }

    /** One entry with a photo cover and a voice note, the files on "disk". */
    private fun seed(body: String = "words"): JournalDto {
        media("images/${id(10)}", ByteArray(500_000) { (it % 251).toByte() })
        media("audio/${id(20)}", ByteArray(40_000) { (it % 13).toByte() })
        return journal(entries = listOf(entry(1, body = "$body\n${voice(20)}", cover = 10)), images = listOf(image(10)), audio = listOf(audio(20)))
            .also { repo.journal = it }
    }

    private suspend fun write(voice: Boolean = true, last: String? = null, force: Boolean = false, k: AutoKeys = keys, ring: ByteArray = keyring, drop: Boolean = false) =
        engine.write(folder, k, ring, voice, last, force, dropOtherKeys = drop)

    @Test fun aSecondRunWithNoChangeWritesNothing() = runTest {
        seed()
        val first = write() as WriteOutcome.Written
        assertEquals(listOf(first.name), folder.names(Area.Root))
        assertEquals(2, folder.names(Area.Blobs).size)
        clock.advance()
        assertEquals(WriteOutcome.Unchanged, write(last = first.fingerprint))
        assertEquals(1, folder.names(Area.Root).size)
    }

    @Test fun editsMakeSnapshotsTheFourthDropsTheOldestAndBlobsStayStable() = runTest {
        seed()
        var last: String? = null
        val names = (1..4).map { n ->
            repo.journal = repo.journal.copy(entries = listOf(repo.journal.entries.single().copy(title = "edit $n")))
            clock.advance()
            (write(last = last) as WriteOutcome.Written).also { last = it.fingerprint }.name
        }
        assertEquals(names.drop(1).sortedDescending(), folder.names(Area.Root).sortedDescending())
        assertEquals(2, folder.names(Area.Blobs).size)
    }

    @Test fun voiceOffLeavesVoiceOutAndRestoreDropsItsLine() = runTest {
        val seeded = seed("before")
        val w = write(voice = false) as WriteOutcome.Written
        assertEquals(1, w.voiceOff)
        assertEquals(1, folder.names(Area.Blobs).size)
        val manifest = engine.readManifest(folder, w.name, keys)!!
        assertEquals(LeftOutReason.VOICE_OFF.name, manifest.leftOut.single().reason)
        val prepared = engine.prepareRestore(folder, keys, w.name, tmp.newFolder("restore"))
        assertEquals("before", prepared.journal.entries.single().body)
        assertTrue(prepared.journal.audio.isEmpty())
        assertEquals(1, prepared.leftOut)
        // On the phone that still has the voice note, nothing is taken out: the phone's file wins (#239).
        val onPhone: (String) -> File? = { p ->
            io.github.akileshd.communis.feature.backup.data.BackupPaths.parse(p)
                ?.let { (kind, id) -> if (kind == io.github.akileshd.communis.feature.backup.data.MediaKind.Audio) audioStore.fileFor(id) else null }
        }
        val kept = engine.prepareRestore(folder, keys, w.name, tmp.newFolder("restore-kept"), onPhone = onPhone)
        assertEquals(seeded, kept.journal)
        assertEquals(0, kept.leftOut)
        assertEquals(audioStore.fileFor(id(20)), kept.files.getValue(io.github.akileshd.communis.feature.backup.data.BackupPaths.of(io.github.akileshd.communis.feature.backup.data.MediaKind.Audio, id(20))))
    }

    @Test fun aSnapshotRestoresExactly() = runTest {
        val j = seed()
        val w = write() as WriteOutcome.Written
        val prepared = engine.prepareRestore(folder, keys, w.name, tmp.newFolder("restore"))
        assertEquals(j, prepared.journal)
        // Voice notes are stored as they are; photos as the smaller copy.
        assertArrayEquals(File(files, "audio/${id(20)}").readBytes(), prepared.files.getValue("audio/${id(20)}").readBytes())
        assertTrue(prepared.files.getValue("images/${id(10)}").length() < 500_000)
    }

    @Test fun nothingReadableIsInTheFolder() = runTest {
        seed("a very private sentence")
        write()
        val everything = folder.allBytes()
        assertFalse(String(everything, Charsets.ISO_8859_1).contains("private sentence"))
        (folder.names(Area.Root) + folder.names(Area.Blobs)).forEach { assertTrue(it, AutoNames.isSnapshot(it) || AutoNames.isBlob(it)) }
    }

    @Test fun damagedSwappedForeignOrMissingBlobsRefuseTheRestore() = runTest {
        seed()
        val w = write() as WriteOutcome.Written
        val blobs = folder.names(Area.Blobs)
        suspend fun expectDamaged() {
            try {
                engine.prepareRestore(folder, keys, w.name, tmp.newFolder())
                fail("restored a damaged backup")
            } catch (e: java.io.IOException) {
                // Expected: any part failing refuses the whole restore.
            }
        }
        // Swapped: each name now holds the other's bytes.
        val a = folder.bytes(Area.Blobs, blobs[0])
        val b = folder.bytes(Area.Blobs, blobs[1])
        folder.put(Area.Blobs, blobs[0], b)
        folder.put(Area.Blobs, blobs[1], a)
        expectDamaged()
        folder.put(Area.Blobs, blobs[0], a)
        folder.put(Area.Blobs, blobs[1], b)
        // A blob made with another key under the right name.
        val other = AutoKeys(ByteArray(32) { 9 }, keyId)
        val foreignFolder = DirFolder(tmp.newFolder("foreign"))
        engine.write(foreignFolder, other, keyring, true, null, force = true)
        foreignFolder.names(Area.Blobs).forEach { n -> folder.put(Area.Blobs, blobs.first { folder.bytes(Area.Blobs, it).size == foreignFolder.bytes(Area.Blobs, n).size }, foreignFolder.bytes(Area.Blobs, n)) }
        expectDamaged()
        folder.put(Area.Blobs, blobs[0], a)
        folder.put(Area.Blobs, blobs[1], b)
        // Missing.
        folder.delete(Area.Blobs, blobs[0])
        expectDamaged()
        folder.put(Area.Blobs, blobs[0], a)
        // One flipped byte in the snapshot.
        val snap = folder.bytes(Area.Root, w.name)
        folder.put(Area.Root, w.name, snap.copyOf().also { it[it.size - 3] = (it[it.size - 3] + 1).toByte() })
        expectDamaged()
        folder.put(Area.Root, w.name, snap)
        engine.prepareRestore(folder, keys, w.name, tmp.newFolder())
    }

    @Test fun aMissingMediaFileFailsTheRun() = runTest {
        seed()
        File(files, "audio/${id(20)}").delete()
        try {
            write()
            fail("wrote a snapshot without a file it names")
        } catch (e: MissingMediaFile) {
            assertTrue(folder.names(Area.Root).isEmpty())
        }
    }

    @Test fun startOverDropsSnapshotsOfTheOldKeyAfterTheNewOneVerifies() = runTest {
        seed()
        write()
        clock.advance()
        val newKey = ByteArray(32).also(random::nextBytes)
        val newId = ByteArray(16).also(random::nextBytes)
        val newKeys = AutoKeys(newKey, newId)
        val ring = AutoKeyring.create(newKey, newId, "new".toCharArray(), random, 100_000)
        assertFalse(engine.list(folder, newKeys).single().openable)
        val w = write(force = true, k = newKeys, ring = ring, drop = true) as WriteOutcome.Written
        assertEquals(listOf(w.name), folder.names(Area.Root))
        assertEquals(2, folder.names(Area.Blobs).size)
        assertTrue(engine.list(folder, newKeys).single().openable)
        assertNull(engine.readManifest(folder, w.name, keys))
    }

    @Test fun theWrongKeyCantReadTheManifest() = runTest {
        seed()
        val w = write() as WriteOutcome.Written
        assertNull(engine.readManifest(folder, w.name, AutoKeys(ByteArray(32), keyId)))
        try {
            engine.prepareRestore(folder, AutoKeys(ByteArray(32), keyId), w.name, tmp.newFolder())
            fail()
        } catch (e: AutoFormatException) {
            // A wrong key fails the first chunk's tag.
        } catch (e: java.io.IOException) {
            // Equally refused.
        }
    }
}

/** The picked folder as two plain directories, with the same temp-then-rename writes. */
class DirFolder(private val root: File) : BackupFolder {
    private val blobs = File(root, AutoNames.BLOBS).apply { mkdirs() }
    private fun dir(area: Area) = if (area == Area.Root) root else blobs
    override fun list(area: Area) = dir(area).listFiles().orEmpty().filter { it.isFile }.map { FolderFile(it.name, it.length()) }
    override fun openRead(area: Area, name: String): InputStream = File(dir(area), name).inputStream()
    override fun write(area: Area, name: String, block: (OutputStream) -> Unit) {
        val temp = File(dir(area), AutoNames.temp(SecureRandom()))
        try {
            temp.outputStream().use(block)
            File(dir(area), name).delete()
            check(temp.renameTo(File(dir(area), name)))
        } finally {
            temp.delete()
        }
    }
    override fun delete(area: Area, name: String) = File(dir(area), name).delete()
    fun names(area: Area) = list(area).map { it.name }.sorted()
    fun bytes(area: Area, name: String) = File(dir(area), name).readBytes()
    fun put(area: Area, name: String, bytes: ByteArray) = File(dir(area), name).writeBytes(bytes)
    fun allBytes(): ByteArray = Area.entries.flatMap { a -> list(a).map { bytes(a, it.name) } }.fold(ByteArray(0)) { acc, b -> acc + b }
}

private class JournalRepo : BackupRepository {
    var journal: JournalDto = journal()
    override suspend fun snapshot() = journal
    override suspend fun phoneState(): PhoneState = error("not used")
    override suspend fun commit(backup: JournalDto, facts: MediaFacts, place: suspend (MergePlan) -> Unit): MergePlan = error("not used")
    override suspend fun replaceAll(backup: JournalDto, facts: MediaFacts, place: suspend () -> Unit) = error("not used")
}

/** Pretends to downscale: a 2000 x 1500 photo becomes a much smaller file that still depends on its bytes. */
private class ShrinkingEncoder : BackupImageEncoder {
    override fun bounds(file: File) = 2000 to 1500
    override fun encode(file: File, out: File, longEdge: Int, quality: Int) {
        out.writeBytes(file.readBytes().copyOf(1000) + "$longEdge/$quality".toByteArray())
    }
}

private class TickClock : Clock() {
    private var now = Instant.parse("2026-12-17T10:00:00Z")
    fun advance() {
        now = now.plusSeconds(86_400)
    }
    override fun getZone(): ZoneId = ZoneOffset.UTC
    override fun withZone(zone: ZoneId?): Clock = this
    override fun instant(): Instant = now
}
