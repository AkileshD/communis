package io.github.akileshd.communis.feature.backup.auto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.akileshd.communis.core.common.UuidIdGenerator
import io.github.akileshd.communis.core.crypto.KeystoreKeyWrapper
import io.github.akileshd.communis.core.database.MutableClock
import io.github.akileshd.communis.core.database.SandboxContext
import io.github.akileshd.communis.core.database.UnreadableJournal
import io.github.akileshd.communis.core.database.appContext
import io.github.akileshd.communis.core.database.inMemoryEncryptedDb
import io.github.akileshd.communis.core.database.repository.RoomAudioRepository
import io.github.akileshd.communis.core.database.repository.RoomEntryRepository
import io.github.akileshd.communis.core.database.repository.RoomImageRefRepository
import io.github.akileshd.communis.core.storage.AppImageStore
import io.github.akileshd.communis.core.storage.ImportImageResult
import io.github.akileshd.communis.core.storage.SweepGate
import io.github.akileshd.communis.core.storage.audio.AppAudioStore
import io.github.akileshd.communis.core.storage.audio.CommitResult as AudioCommit
import io.github.akileshd.communis.core.storage.drawing.AppDrawingStore
import io.github.akileshd.communis.domain.model.EntryContent
import io.github.akileshd.communis.domain.model.ImageSource
import io.github.akileshd.communis.domain.text.BodyTokens
import io.github.akileshd.communis.feature.backup.auto.data.Area
import io.github.akileshd.communis.feature.backup.auto.data.AutoBackupEngine
import io.github.akileshd.communis.feature.backup.auto.data.AutoBackupPreferences
import io.github.akileshd.communis.feature.backup.auto.data.AutoBackupRunner
import io.github.akileshd.communis.feature.backup.auto.data.BackupFolder
import io.github.akileshd.communis.feature.backup.auto.data.BackupFolders
import io.github.akileshd.communis.feature.backup.auto.data.BitmapBackupImageEncoder
import io.github.akileshd.communis.feature.backup.auto.data.DeviceKeySlot
import io.github.akileshd.communis.feature.backup.auto.data.FolderFile
import io.github.akileshd.communis.feature.backup.auto.data.KeystoreDeviceKeySlot
import io.github.akileshd.communis.feature.backup.auto.data.RestoreCommit
import io.github.akileshd.communis.feature.backup.auto.data.WriteOutcome
import io.github.akileshd.communis.feature.backup.auto.domain.AutoFormatException
import io.github.akileshd.communis.feature.backup.auto.domain.AutoKeyring
import io.github.akileshd.communis.feature.backup.auto.domain.AutoKeys
import io.github.akileshd.communis.feature.backup.auto.domain.AutoNames
import io.github.akileshd.communis.feature.backup.data.BackupMediaCheck
import io.github.akileshd.communis.feature.backup.data.BackupRepository
import io.github.akileshd.communis.feature.backup.data.JournalDto
import io.github.akileshd.communis.feature.backup.data.MediaFacts
import io.github.akileshd.communis.feature.backup.data.RoomBackupRepository
import io.github.akileshd.communis.testaudio.TestAudioFiles
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

/** Replace-restore from automatic backups with the real database, stores and checks (DECISIONS.md #239). */
@RunWith(AndroidJUnit4::class)
class AutoRestoreTest {
    private val clock = MutableClock()
    private val ids = UuidIdGenerator()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val random = SecureRandom()
    private val password get() = "lantern-keeper-7".toCharArray()
    private val dataKey = ByteArray(32).also(random::nextBytes)
    private val keyId = ByteArray(16).also(random::nextBytes)
    private val keys = AutoKeys(dataKey, keyId)
    private val keyring = AutoKeyring.create(dataKey, keyId, password, random, 100_000)
    private val folder = TestFolder(File(appContext.cacheDir, "auto-folder").apply { deleteRecursively() })
    private val day = LocalDate.of(2026, 12, 1)
    private val phones = ArrayList<Phone>()

    private inner class Phone(name: String) {
        val db = inMemoryEncryptedDb()
        val sandbox = SandboxContext("auto-$name")
        val refs = RoomImageRefRepository(db, clock, ids)
        val entries = RoomEntryRepository(db, clock, ids)
        val images = AppImageStore(sandbox, refs, ids, Dispatchers.IO)
        val audio = AppAudioStore(sandbox, RoomAudioRepository(db, clock, ids), ids, Dispatchers.IO)
        val drawings = AppDrawingStore(sandbox, Dispatchers.IO)
        val repository = RoomBackupRepository(db)
        val prefs = AutoBackupPreferences(PreferenceDataStoreFactory.create(scope = scope) { File(sandbox.root, "auto.preferences_pb") })
        val engine = AutoBackupEngine(repository, images, audio, drawings, BitmapBackupImageEncoder(), 10100, clock, File(sandbox.cacheDir, "auto-backup"))

        init {
            phones += this
        }

        fun runner(repo: BackupRepository = repository, slot: DeviceKeySlot = NoSlot) = AutoBackupRunner(
            sandbox, prefs, BackupFolders(sandbox), slot, engine, repo, images, audio, drawings, BackupMediaCheck(images),
            UnreadableJournal(sandbox, db, clock), SweepGate(), clock, scope, Dispatchers.IO,
        )

        suspend fun picture(w: Int, h: Int, seed: Int): String {
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            Canvas(bmp).drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), Color.rgb(seed * 40, 80, 120), Color.WHITE, Shader.TileMode.CLAMP) })
            val file = images.newImportFile()
            file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            return (images.importFile(file, ImageSource.DEVICE) as ImportImageResult.Success).image.id
        }

        suspend fun voice(): String {
            val temp = audio.newRecordingFile()
            TestAudioFiles.m4a(temp, 3_000, 44_100, 1, false)
            return (audio.commitRecording(temp, List(64) { 40 + it }, emptyList()) as AudioCommit.Saved).audio.id
        }

        suspend fun snapshot(): WriteOutcome.Written = engine.write(folder, keys, keyring, true, null, force = true) as WriteOutcome.Written
    }

    @After fun tearDown() {
        phones.forEach {
            it.db.close()
            it.sandbox.delete()
        }
        folder.root.deleteRecursively()
        scope.cancel()
    }

    @Test fun aRestoreMakesTheJournalExactlyWhatItWasThatDay() = runBlocking {
        val a = Phone("exact")
        val keepPhoto = a.picture(2000, 1500, 1)
        val gonePhoto = a.picture(1200, 800, 2)
        a.entries.create(EntryContent("Keep", "kept words", day, coverImageId = keepPhoto))
        val edit = a.entries.create(EntryContent("Edit", "old words", day))
        val doomed = a.entries.create(EntryContent("Doomed", "deleted after the snapshot", day, coverImageId = gonePhoto))
        val early = a.entries.create(EntryContent("Early", "deleted before the snapshot", day))
        a.entries.delete(early.id)
        val w = a.snapshot()
        val then = a.repository.snapshot().sorted()
        val original = a.images.fileFor(keepPhoto).readBytes()

        clock.advance(60)
        a.entries.delete(doomed.id)
        a.images.fileFor(gonePhoto).delete() // as the orphan sweep would
        a.entries.update(edit.id, EntryContent("Edit", "new words", day))
        a.entries.create(EntryContent("New", "written after the snapshot", day))

        val runner = a.runner()
        val r = runner.commit(runner.prepare(folder, keys, w.name), keyLoss = false)
        assertTrue("restore: $r", r is RestoreCommit.Restored)
        // Deleted entry back, new entry gone, the edit undone, nothing doubled, the early deletion still gone.
        assertEquals(then, a.repository.snapshot().sorted())
        assertFalse(a.repository.snapshot().sorted().entries.any { it.id == early.id })
        // The phone's own full-size photo is kept; the deleted one comes back as the smaller copy.
        assertArrayEquals(original, a.images.fileFor(keepPhoto).readBytes())
        assertTrue(a.images.fileFor(gonePhoto).exists())
    }

    @Test fun aFailureMidCommitChangesNothing() = runBlocking {
        val a = Phone("fail")
        val photo = a.picture(1600, 1200, 3)
        val gone = a.entries.create(EntryContent("Gone", "words", day, coverImageId = photo))
        val w = a.snapshot()
        a.entries.delete(gone.id)
        a.images.fileFor(photo).delete()
        a.entries.create(EntryContent("Kept", "written after", day))
        val now = a.repository.snapshot().sorted()
        val failing = object : BackupRepository by a.repository {
            override suspend fun replaceAll(backup: JournalDto, facts: MediaFacts, place: suspend () -> Unit) =
                a.repository.replaceAll(backup, facts) {
                    place()
                    throw IOException("power cut")
                }
        }
        val runner = a.runner(failing)
        assertEquals(RestoreCommit.Failed, runner.commit(runner.prepare(folder, keys, w.name), keyLoss = false))
        assertEquals(now, a.repository.snapshot().sorted())
        assertFalse("a file moved in stays behind", a.images.fileFor(photo).exists())
    }

    @Test fun aFreshPhoneRestoresWithThePasswordWhenTheKeystoreKeyIsGone() = runBlocking {
        val a = Phone("source")
        val photo = a.picture(1200, 900, 4)
        val voice = a.voice()
        a.entries.create(EntryContent("Night walk", "words\n${BodyTokens.voiceToken(voice)}", day, coverImageId = photo))
        val w = a.snapshot()
        val then = a.repository.snapshot().sorted()

        val b = Phone("fresh")
        val alias = "communis_backup_kek_test"
        val slot = KeystoreDeviceKeySlot(File(b.sandbox.root, "slot.key"), KeystoreKeyWrapper(alias))
        slot.write(dataKey)
        assertNotNull(slot.read())
        KeystoreKeyWrapper(alias).deleteKey()
        assertNull(slot.read())
        val runner = b.runner(slot = slot)
        assertNull(runner.deviceKeys(folder))
        try {
            runner.passwordKeys(folder, "wrong-password".toCharArray())
            fail("a wrong password opened the backups")
        } catch (e: AutoFormatException.WrongPassword) {
            // Expected.
        }
        val k = runner.passwordKeys(folder, password)
        val r = runner.commit(runner.prepare(folder, k, w.name), keyLoss = false)
        assertTrue("restore: $r", r is RestoreCommit.Restored)
        assertEquals(then, b.repository.snapshot().sorted())
        assertArrayEquals(a.audio.fileFor(voice).readBytes(), b.audio.fileFor(voice).readBytes())
        assertTrue(b.images.fileFor(photo).exists())
    }

    @Test fun aSnapshotWithoutVoiceNotesKeepsTheOnesThePhoneHas() = runBlocking {
        val a = Phone("voice")
        val voice = a.voice()
        a.entries.create(EntryContent("Night walk", "words\n${BodyTokens.voiceToken(voice)}", day))
        val w = a.engine.write(folder, keys, keyring, false, null, force = true) as WriteOutcome.Written
        assertEquals(1, w.voiceOff)
        val then = a.repository.snapshot().sorted()
        clock.advance(60)
        a.entries.create(EntryContent("Later", "written after the snapshot", day))
        val runner = a.runner()
        val r = runner.commit(runner.prepare(folder, keys, w.name), keyLoss = false)
        assertEquals(0, (r as RestoreCommit.Restored).leftOut)
        assertEquals(then, a.repository.snapshot().sorted())
        assertTrue(a.audio.fileFor(voice).exists())
    }

    private fun JournalDto.sorted() = copy(
        entries = entries.sortedBy { it.id },
        drafts = drafts.sortedBy { it.id },
        folders = folders.sortedBy { it.id },
        memberships = memberships.sortedBy { it.entryId + it.folderId },
        images = images.sortedBy { it.id },
        audio = audio.sortedBy { it.id },
        markers = markers.sortedBy { it.id },
        drawings = drawings.sortedBy { it.id },
    )

    private object NoSlot : DeviceKeySlot {
        override fun read(): ByteArray? = null
        override fun write(dataKey: ByteArray) = Unit
        override fun clear() = Unit
    }

    /** The picked folder as two plain directories. */
    private class TestFolder(val root: File) : BackupFolder {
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
    }
}
