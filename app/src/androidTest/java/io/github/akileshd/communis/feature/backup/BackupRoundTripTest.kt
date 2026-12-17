package io.github.akileshd.communis.feature.backup

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.akileshd.communis.core.common.UuidIdGenerator
import io.github.akileshd.communis.core.database.CommunisDatabase
import io.github.akileshd.communis.core.database.MutableClock
import io.github.akileshd.communis.core.database.SandboxContext
import io.github.akileshd.communis.core.database.UnreadableJournal
import io.github.akileshd.communis.core.database.inMemoryEncryptedDb
import io.github.akileshd.communis.core.database.repository.RoomAudioRepository
import io.github.akileshd.communis.core.database.repository.RoomDraftRepository
import io.github.akileshd.communis.core.database.repository.RoomDrawingRepository
import io.github.akileshd.communis.core.database.repository.RoomEntryRepository
import io.github.akileshd.communis.core.database.repository.RoomFolderRepository
import io.github.akileshd.communis.core.database.repository.RoomImageRefRepository
import io.github.akileshd.communis.core.datastore.AppPreferencesRepository
import io.github.akileshd.communis.core.storage.AppImageStore
import io.github.akileshd.communis.core.storage.ImportImageResult
import io.github.akileshd.communis.core.storage.SweepGate
import io.github.akileshd.communis.core.storage.audio.AppAudioStore
import io.github.akileshd.communis.core.storage.audio.CommitResult as AudioCommit
import io.github.akileshd.communis.core.storage.drawing.AppDrawingRenderer
import io.github.akileshd.communis.core.storage.drawing.AppDrawingStore
import io.github.akileshd.communis.domain.details.EntryDetails
import io.github.akileshd.communis.domain.details.Experience
import io.github.akileshd.communis.domain.model.DraftContent
import io.github.akileshd.communis.domain.model.DrawPage
import io.github.akileshd.communis.domain.model.DrawingContent
import io.github.akileshd.communis.domain.model.EntryContent
import io.github.akileshd.communis.domain.model.FolderNameResult
import io.github.akileshd.communis.domain.model.ImageLayout
import io.github.akileshd.communis.domain.model.ImageSource
import io.github.akileshd.communis.domain.model.ImageToken
import io.github.akileshd.communis.domain.model.NewMarker
import io.github.akileshd.communis.domain.model.Stroke
import io.github.akileshd.communis.domain.text.BodyTokens
import io.github.akileshd.communis.feature.backup.data.BackupMediaCheck
import io.github.akileshd.communis.feature.backup.data.BackupService
import io.github.akileshd.communis.feature.backup.data.CommitResult
import io.github.akileshd.communis.feature.backup.data.ExportResult
import io.github.akileshd.communis.feature.backup.data.ImportProblem
import io.github.akileshd.communis.feature.backup.data.JournalDto
import io.github.akileshd.communis.feature.backup.data.OpenResult
import io.github.akileshd.communis.feature.backup.data.RoomBackupRepository
import io.github.akileshd.communis.feature.drawing.domain.SaveDrawing
import io.github.akileshd.communis.testaudio.TestAudioFiles
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A whole journal goes out through export and comes back through import into an empty one, with
 * the real database, stores, cipher and checks (DECISIONS.md #192–#198).
 */
@RunWith(AndroidJUnit4::class)
class BackupRoundTripTest {
    private val clock = MutableClock()
    private val ids = UuidIdGenerator()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val password get() = "river-stone-42".toCharArray()

    private inner class Phone(name: String) {
        val db: CommunisDatabase = inMemoryEncryptedDb()
        val sandbox = SandboxContext("backup-$name")
        val refs = RoomImageRefRepository(db, clock, ids)
        val entries = RoomEntryRepository(db, clock, ids)
        val drafts = RoomDraftRepository(db, clock, ids)
        val folders = RoomFolderRepository(db, clock, ids)
        val audioRefs = RoomAudioRepository(db, clock, ids)
        val drawingRefs = RoomDrawingRepository(db, clock)
        val images = AppImageStore(sandbox, refs, ids, Dispatchers.IO)
        val audio = AppAudioStore(sandbox, audioRefs, ids, Dispatchers.IO)
        val drawingFiles = AppDrawingStore(sandbox, Dispatchers.IO)
        val repository = RoomBackupRepository(db)
        val diaries = io.github.akileshd.communis.core.database.repository.RoomDiaryRepository(db, clock, ids)
        val prefs = AppPreferencesRepository(PreferenceDataStoreFactory.create(scope = scope) { File(sandbox.root, "prefs.preferences_pb") })
        val service = BackupService(
            sandbox, repository, images, audio, drawingFiles, BackupMediaCheck(images), UnreadableJournal(sandbox, db, clock),
            SweepGate(), prefs, clock, ZoneOffset.UTC, Dispatchers.IO,
        )

        fun close() {
            db.close()
            sandbox.delete()
        }
    }

    private val a = Phone("a")
    private val b = Phone("b")

    @After fun tearDown() {
        a.close()
        b.close()
        scope.cancel()
    }

    private suspend fun Phone.picture(w: Int, h: Int, seed: Int): String {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), Color.rgb(seed * 40, 80, 120), Color.WHITE, Shader.TileMode.CLAMP) })
        val file = images.newImportFile()
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        return (images.importFile(file, ImageSource.DEVICE) as ImportImageResult.Success).image.id
    }

    private suspend fun Phone.voice(): String {
        val temp = audio.newRecordingFile()
        TestAudioFiles.m4a(temp, 3_000, 44_100, 1, false)
        return (audio.commitRecording(temp, List(64) { 40 + it }, listOf(NewMarker(1_000, "here"))) as AudioCommit.Saved).audio.id
    }

    private suspend fun Phone.drawing(base: String?): String {
        val save = SaveDrawing(drawingRefs, drawingFiles, AppDrawingRenderer(images, Dispatchers.IO), images, refs)
        val strokes = listOf(Stroke(2, 0.03f, FloatArray(20) { it / 20f }))
        return requireNotNull(save(ids.newId(), base, 0.75f, DrawingContent(if (base == null) DrawPage.Paper else DrawPage.Image, strokes))).id
    }

    /** A small journal with every kind of row and file. */
    private suspend fun Phone.fill() {
        val cover = picture(1200, 800, 1)
        val inline = picture(600, 900, 2)
        val voice = voice()
        val drawn = drawing(base = cover)
        val renderId = drawingRefs.get(drawn)?.renderImageId
        assertNotNull(renderId)
        val one = entries.create(
            EntryContent(
                title = "Arrival",
                body = "> A highlight.\n\nWords.\n\n${BodyTokens.imageToken(ImageToken(inline, ImageLayout.Full, "a caption"))}\n\n${BodyTokens.voiceToken(voice)}",
                experiencedOn = LocalDate.of(2026, 3, 4),
                coverImageId = renderId,
                details = EntryDetails(experience = Experience.AGAIN),
            ),
        )
        val two = entries.create(EntryContent(title = "Again", body = "More words.", experiencedOn = LocalDate.of(2026, 5, 6)))
        entries.link(two.id, one.id)
        val folder = (folders.create("Films") as FolderNameResult.Success).folder
        folders.addEntry(one.id, folder.id)
        folders.setInComfortPile(two.id, true)
        drafts.save(null, DraftContent(entryId = null, title = "Half written", body = "draft body", experiencedOn = LocalDate.of(2026, 7, 8)))
        drafts.save(null, DraftContent(entryId = two.id, title = "Again", body = "an edit in progress", experiencedOn = LocalDate.of(2026, 5, 6)))
    }

    private fun backupFile() = File(a.sandbox.cacheDir, "test.communis")

    private suspend fun exportFromA(): File {
        val file = backupFile()
        val result = a.service.export(Uri.fromFile(file).toString(), password, { false }) { _, _ -> }
        assertTrue("export: $result", result is ExportResult.Done)
        return file
    }

    /** Journal rows, sorted, without the folder and diary ids that merging maps to the phone's own. */
    private fun JournalDto.comparable() = copy(
        entries = entries.sortedBy { it.id },
        drafts = drafts.sortedBy { it.id },
        folders = folders.map { it.copy(id = "", sortOrder = 0, createdAt = 0) }.sortedBy { it.name },
        memberships = memberships.map { it.copy(folderId = "") }.sortedBy { it.entryId },
        images = images.sortedBy { it.id },
        audio = audio.sortedBy { it.id },
        markers = markers.sortedBy { it.id },
        drawings = drawings.sortedBy { it.id },
        // Each phone makes its own built-in diaries; a backup's meet them by kind (#233).
        diaries = diaries.map { it.copy(id = "", createdAt = 0) }.sortedBy { it.name },
    )

    @Test fun aWholeJournalComesBackIntoAnEmptyOne() = runBlocking {
        a.fill()
        val file = exportFromA()
        assertNotNull(a.prefs.preferences.first().lastBackupAtMillis)

        val opened = b.service.open(Uri.fromFile(file).toString(), password, keyLoss = false) { _, _ -> }
        assertTrue("open: $opened", opened is OpenResult.Ready)
        val prepared = (opened as OpenResult.Ready).prepared
        assertEquals(2, prepared.summary.entries)
        assertEquals(2, prepared.summary.drafts)
        assertEquals(1, prepared.summary.folders)
        assertEquals(1, prepared.summary.audio)
        assertEquals(1, prepared.summary.drawings)

        val added = b.service.commit(prepared)
        assertTrue("commit: $added", added is CommitResult.Added)

        val before = a.repository.snapshot()
        val after = b.repository.snapshot()
        assertEquals(before.comparable(), after.comparable())
        before.images.forEach { assertArrayEquals(a.images.fileFor(it.id).readBytes(), b.images.fileFor(it.id).readBytes()) }
        before.audio.forEach { assertArrayEquals(a.audio.fileFor(it.id).readBytes(), b.audio.fileFor(it.id).readBytes()) }
        before.drawings.forEach { assertArrayEquals(a.drawingFiles.fileFor(it.strokesFile).readBytes(), b.drawingFiles.fileFor(it.strokesFile).readBytes()) }
        // Derived data is rebuilt (#193): sizes read from the files match what the phone had.
        before.images.forEach { assertEquals(a.refs.get(it.id), b.refs.get(it.id)) }
        assertFalse("the temp folder is gone", File(b.sandbox.filesDir, BackupService.TEMP_DIR).exists())
    }

    @Test fun aSecondRestoreAddsNothing() = runBlocking {
        a.fill()
        val file = exportFromA()
        val first = b.service.open(Uri.fromFile(file).toString(), password, keyLoss = false) { _, _ -> } as OpenResult.Ready
        b.service.commit(first.prepared)
        val second = b.service.open(Uri.fromFile(file).toString(), password, keyLoss = false) { _, _ -> } as OpenResult.Ready
        assertTrue(second.prepared.summary.nothingToAdd)
        assertEquals(2, second.prepared.summary.entriesAlreadyHere)
    }

    @Test fun theWrongPasswordAndBrokenFilesChangeNothing() = runBlocking {
        a.fill()
        val file = exportFromA()
        val uri = Uri.fromFile(file).toString()
        val wrong = b.service.open(uri, "not-the-password".toCharArray(), keyLoss = false) { _, _ -> }
        assertEquals(OpenResult.Refused(ImportProblem.WrongPassword), wrong)
        val random = File(b.sandbox.cacheDir, "random.communis").apply { writeBytes(ByteArray(5000) { (it * 7).toByte() }) }
        assertEquals(OpenResult.Refused(ImportProblem.NotABackup), b.service.open(Uri.fromFile(random).toString(), password, keyLoss = false) { _, _ -> })
        assertTrue(b.repository.snapshot().entries.isEmpty())
        assertFalse(File(b.sandbox.filesDir, BackupService.TEMP_DIR).exists())
    }

    @Test fun aCancelledExportReportsIt() = runBlocking {
        a.fill()
        val file = backupFile()
        val result = a.service.export(Uri.fromFile(file).toString(), password, { true }) { _, _ -> }
        assertTrue("cancelled: $result", result is ExportResult.Cancelled)
    }

    /** Part A (#233): diaries travel; a built-in meets the phone's own, a new one comes in, the phone's hidden choice stays. */
    @Test fun diariesComeBackAndMeetThePhonesOwn() = runBlocking {
        val all = a.diaries.diaries().first()
        val movies = all.first { it.builtIn != null }
        val other = all.first { it.builtIn != null && it.id != movies.id }
        val games = (a.diaries.create("Games") as io.github.akileshd.communis.domain.model.DiaryResult.Success).diary
        a.diaries.setHidden(other.id, true)
        val film = a.entries.create(EntryContent(title = "Film", body = "words", experiencedOn = LocalDate.of(2026, 3, 4), details = EntryDetails(diaryId = movies.id)))
        val play = a.entries.create(EntryContent(title = "Play", body = "words", experiencedOn = LocalDate.of(2026, 3, 5), details = EntryDetails(diaryId = games.id)))
        val file = exportFromA()
        val prepared = (b.service.open(Uri.fromFile(file).toString(), password, keyLoss = false) { _, _ -> } as OpenResult.Ready).prepared
        assertEquals(1, prepared.summary.diaries)
        assertTrue(b.service.commit(prepared) is CommitResult.Added)
        val mine = b.diaries.diaries().first()
        val bMovies = mine.first { it.builtIn == movies.builtIn }
        val bGames = mine.single { it.name == "Games" }
        assertFalse(mine.first { it.builtIn == other.builtIn }.hidden)
        val rows = b.repository.snapshot().entries
        assertEquals(bMovies.id, rows.single { it.id == film.id }.diaryId)
        assertEquals(bGames.id, rows.single { it.id == play.id }.diaryId)
    }

}
