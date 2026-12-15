package io.github.akileshd.communis.debugtools

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.akileshd.communis.core.common.UuidIdGenerator
import io.github.akileshd.communis.core.database.UnreadableJournal
import io.github.akileshd.communis.core.database.appContext
import io.github.akileshd.communis.core.database.di.DatabaseModule
import io.github.akileshd.communis.core.database.repository.RoomAudioRepository
import io.github.akileshd.communis.core.database.repository.RoomEntryRepository
import io.github.akileshd.communis.core.database.repository.RoomFolderRepository
import io.github.akileshd.communis.core.database.repository.RoomImageRefRepository
import io.github.akileshd.communis.core.datastore.AppPreferencesRepository
import io.github.akileshd.communis.core.storage.AppImageStore
import io.github.akileshd.communis.core.storage.SweepGate
import io.github.akileshd.communis.core.storage.drawing.AppDrawingStore
import io.github.akileshd.communis.core.storage.ImportImageResult
import io.github.akileshd.communis.core.storage.audio.AppAudioStore
import io.github.akileshd.communis.core.storage.audio.CommitResult
import io.github.akileshd.communis.domain.model.EntryContent
import io.github.akileshd.communis.domain.model.EntrySort
import io.github.akileshd.communis.domain.model.FolderNameResult
import io.github.akileshd.communis.domain.model.ImageSource
import io.github.akileshd.communis.domain.model.NewMarker
import io.github.akileshd.communis.domain.text.BodyTokens
import io.github.akileshd.communis.feature.backup.data.BackupMediaCheck
import io.github.akileshd.communis.feature.backup.data.BackupService
import io.github.akileshd.communis.feature.backup.data.ExportResult
import io.github.akileshd.communis.feature.backup.data.RoomBackupRepository
import io.github.akileshd.communis.testaudio.TestAudioFiles
import java.io.File
import java.time.Clock
import java.time.ZoneId
import java.time.LocalDate
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Not a test: fills the **debug app's real journal** with a large, generated journal for the Phase 6
 * performance pass (A5): 1,000 entries over four years, 200 with photo covers, 50 with a voice note,
 * 30 folders, 20 pinned. Skipped unless run with `-e seed large`:
 *
 * `./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=io.github.akileshd.communis.debugtools.SeedLargeJournalTest -Pandroid.testInstrumentationRunnerArguments.seed=large -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true`
 *
 * With `-e backup true` it also writes the journal as an encrypted backup to the app's external
 * files folder (`large.communis`, password `large-journal-1`, a test value), so the release build
 * can import it through its own Restore screen.
 *
 * It lives in the test APK, so nothing of it reaches a release build. Every picture is a generated
 * gradient and every sound a sine tone; the words are invented.
 */
@RunWith(AndroidJUnit4::class)
class SeedLargeJournalTest {
    @Test fun seed() = runBlocking<Unit> {
        assumeTrue(InstrumentationRegistry.getArguments().getString("seed") == "large")
        val context = appContext
        val db = DatabaseModule.provideDatabase(context, DatabaseModule.provideDatabaseKeyManager(context))
        val clock = Clock.systemDefaultZone()
        val ids = UuidIdGenerator()
        val refs = RoomImageRefRepository(db, clock, ids)
        val entries = RoomEntryRepository(db, clock, ids)
        val folders = RoomFolderRepository(db, clock, ids)
        val images = AppImageStore(context, refs, ids, Dispatchers.IO)
        val audio = AppAudioStore(context, RoomAudioRepository(db, clock, ids), ids, Dispatchers.IO)
        val random = Random(2026)
        val today = LocalDate.now()

        suspend fun picture(seed: Int): ImportImageResult.Success {
            val portrait = seed % 3 != 0
            val (w, h) = if (portrait) 1200 to 1600 else 1600 to 1000
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val from = Color.HSVToColor(floatArrayOf((seed * 47 % 360).toFloat(), 0.55f, 0.35f))
            val to = Color.HSVToColor(floatArrayOf((seed * 47 % 360 + 50f) % 360, 0.45f, 0.9f))
            c.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), from, to, Shader.TileMode.CLAMP) })
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(70, 255, 255, 255) }
            repeat(4) { i -> c.drawCircle(w * ((seed * 37 + i * 53) % 100) / 100f, h * ((seed * 11 + i * 29) % 100) / 100f, w / (5f + i), p) }
            val file = images.newImportFile()
            file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            bmp.recycle()
            return images.importFile(file, ImageSource.DEVICE) as ImportImageResult.Success
        }

        suspend fun voice(seconds: Int): String {
            val temp = audio.newRecordingFile()
            TestAudioFiles.m4a(temp, seconds * 1000, 44_100, 1, false)
            val peaks = List(64) { 40 + (it * 37) % 180 }
            return (audio.commitRecording(temp, peaks, listOf(NewMarker(1_000, "a mark"))) as CommitResult.Saved).audio.id
        }

        val words = (
            "light quiet rain train river window evening chorus silence paper winter harbour lantern " +
                "corridor garden orchard letter return memory slow bright sharp tender distant open"
            ).split(' ')
        fun sentence(n: Int) = List(n) { words[random.nextInt(words.size)] }.joinToString(" ").replaceFirstChar { it.uppercase() } + "."
        fun body(i: Int): String {
            val paragraphs = 1 + random.nextInt(6)
            val text = List(paragraphs) { List(2 + random.nextInt(5)) { sentence(6 + random.nextInt(10)) }.joinToString(" ") }
            val quote = if (i % 4 == 0) "> ${sentence(8)}\n\n" else ""
            return quote + text.joinToString("\n\n")
        }

        val folderIds = (1..30).map { n -> (folders.create("Shelf $n") as FolderNameResult.Success).folder.id }
        repeat(1_000) { i ->
            val cover = if (i % 5 == 0) picture(i) else null
            val voiceToken = if (i % 20 == 1) "\n\n" + BodyTokens.voiceToken(voice(3)) else ""
            val entry = entries.create(
                EntryContent(
                    title = if (i % 9 == 0) null else "${words[i % words.size].replaceFirstChar { it.uppercase() }} ${i + 1}",
                    body = body(i) + voiceToken,
                    experiencedOn = today.minusDays(random.nextLong(0, 4 * 365L)),
                    coverImageId = cover?.image?.id,
                    accentColor = cover?.accentColor,
                ),
            )
            if (i % 50 == 3) entries.setPinned(entry.id, true)
            repeat(random.nextInt(3)) { folders.addEntry(entry.id, folderIds[random.nextInt(folderIds.size)]) }
        }
        check(entries.observeEntries(EntrySort.EXPERIENCED_ON).first().size >= 1_000)
        if (InstrumentationRegistry.getArguments().getString("backup") == "true") {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val prefsFile = File(context.cacheDir, "seed-export.preferences_pb").apply { delete() }
            val prefs = AppPreferencesRepository(PreferenceDataStoreFactory.create(scope = scope) { prefsFile })
            val service = BackupService(
                context, RoomBackupRepository(db), images, audio, AppDrawingStore(context, Dispatchers.IO), BackupMediaCheck(images),
                UnreadableJournal(context, db, clock), SweepGate(), prefs, clock, ZoneId.systemDefault(), Dispatchers.IO,
            )
            val out = File(requireNotNull(context.getExternalFilesDir(null)), "large.communis").apply { delete() }
            val result = service.export(Uri.fromFile(out).toString(), "large-journal-1".toCharArray(), { false }) { _, _ -> }
            check(result is ExportResult.Done) { "export failed: $result" }
            scope.cancel()
            prefsFile.delete()
        }
        db.close()
    }
}
