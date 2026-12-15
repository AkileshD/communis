package io.github.akileshd.communis.debugtools

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.akileshd.communis.core.common.UuidIdGenerator
import io.github.akileshd.communis.core.database.appContext
import io.github.akileshd.communis.core.database.di.DatabaseModule
import io.github.akileshd.communis.core.database.repository.RoomAudioRepository
import io.github.akileshd.communis.core.database.repository.RoomEntryRepository
import io.github.akileshd.communis.core.database.repository.RoomFolderRepository
import io.github.akileshd.communis.core.database.repository.RoomImageRefRepository
import io.github.akileshd.communis.core.storage.AppImageStore
import io.github.akileshd.communis.core.storage.ImportImageResult
import io.github.akileshd.communis.core.storage.audio.AppAudioStore
import io.github.akileshd.communis.core.storage.audio.CommitResult
import io.github.akileshd.communis.domain.model.EntryContent
import io.github.akileshd.communis.domain.model.FolderNameResult
import io.github.akileshd.communis.domain.model.ImageSource
import io.github.akileshd.communis.domain.model.NewMarker
import io.github.akileshd.communis.domain.text.BodyTokens
import io.github.akileshd.communis.testaudio.TestAudioFiles
import java.time.Clock
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Not a test: fills the **debug app's** empty journal with a small demo journal for the README screenshots
 * (Phase 6, C3). Skipped unless run with `-e seed demo`:
 *
 * `./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=io.github.akileshd.communis.debugtools.SeedDemoJournalTest -Pandroid.testInstrumentationRunnerArguments.seed=demo -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true`
 *
 * Every title and word is invented; every picture is drawn here (sky, sun, hills, water); the voice note is a
 * sine tone. Nothing of it reaches a release build.
 */
@RunWith(AndroidJUnit4::class)
class SeedDemoJournalTest {
    private class Scene(val skyTop: Int, val skyBottom: Int, val sun: Int, val hills: List<Int>, val water: Int? = null, val stars: Boolean = false)

    @Test fun seed() = runBlocking<Unit> {
        assumeTrue(InstrumentationRegistry.getArguments().getString("seed") == "demo")
        val context = appContext
        val db = DatabaseModule.provideDatabase(context, DatabaseModule.provideDatabaseKeyManager(context))
        val clock = Clock.systemDefaultZone()
        val ids = UuidIdGenerator()
        val entries = RoomEntryRepository(db, clock, ids)
        val folders = RoomFolderRepository(db, clock, ids)
        val images = AppImageStore(context, RoomImageRefRepository(db, clock, ids), ids, Dispatchers.IO)
        val audio = AppAudioStore(context, RoomAudioRepository(db, clock, ids), ids, Dispatchers.IO)
        val today = LocalDate.now()

        suspend fun picture(scene: Scene, portrait: Boolean = true): ImportImageResult.Success {
            val (w, h) = if (portrait) 1200 to 1600 else 1600 to 1100
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val horizon = h * 0.58f
            c.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 0f, horizon, scene.skyTop, scene.skyBottom, Shader.TileMode.CLAMP) })
            val dot = Paint(Paint.ANTI_ALIAS_FLAG)
            if (scene.stars) {
                dot.color = Color.argb(200, 255, 255, 240)
                repeat(70) { i -> c.drawCircle((i * 389 % w).toFloat(), (i * 211 % horizon.toInt()).toFloat(), 2f + i % 3, dot) }
            }
            dot.color = scene.sun
            c.drawCircle(w * 0.68f, horizon * 0.62f, w * 0.09f, dot)
            scene.hills.forEachIndexed { layer, colour ->
                val base = horizon + layer * h * 0.07f
                val path = Path().apply {
                    moveTo(0f, h.toFloat())
                    lineTo(0f, base)
                    var x = 0f
                    while (x <= w) {
                        val y = base - (h * 0.06f) * (1 + kotlin.math.sin((x / w) * (3.2f + layer) + layer * 1.7f))
                        lineTo(x, y)
                        x += w / 40f
                    }
                    lineTo(w.toFloat(), h.toFloat())
                    close()
                }
                c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colour })
            }
            scene.water?.let { water ->
                val top = h * 0.8f
                c.drawRect(0f, top, w.toFloat(), h.toFloat(), Paint().apply { color = water })
                val glint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(90, 255, 255, 255); strokeWidth = 5f }
                repeat(9) { i -> c.drawLine(w * 0.55f + (i % 3) * 30f, top + 30f + i * 26f, w * 0.8f - (i % 3) * 30f, top + 30f + i * 26f, glint) }
            }
            val file = images.newImportFile()
            file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            bmp.recycle()
            return images.importFile(file, ImageSource.DEVICE) as ImportImageResult.Success
        }

        suspend fun voice(seconds: Int): String {
            val temp = audio.newRecordingFile()
            TestAudioFiles.m4a(temp, seconds * 1000, 44_100, 1, false)
            val peaks = List(64) { 50 + (it * 41) % 170 }
            return (audio.commitRecording(temp, peaks, listOf(NewMarker(4_000, "the gulls"))) as CommitResult.Saved).audio.id
        }

        val harbour = Scene(Color.rgb(46, 52, 92), Color.rgb(236, 150, 104), Color.rgb(255, 214, 150), listOf(Color.rgb(64, 58, 84), Color.rgb(38, 36, 58)), water = Color.rgb(44, 58, 88))
        val hills = Scene(Color.rgb(150, 196, 220), Color.rgb(236, 230, 200), Color.rgb(255, 244, 210), listOf(Color.rgb(126, 160, 112), Color.rgb(88, 128, 86), Color.rgb(58, 94, 66)))
        val night = Scene(Color.rgb(14, 18, 40), Color.rgb(48, 52, 96), Color.rgb(240, 236, 210), listOf(Color.rgb(30, 30, 54), Color.rgb(18, 18, 34)), stars = true)
        val snow = Scene(Color.rgb(196, 210, 226), Color.rgb(240, 238, 236), Color.rgb(250, 240, 226), listOf(Color.rgb(226, 230, 238), Color.rgb(200, 208, 222), Color.rgb(170, 180, 200)))
        val lake = Scene(Color.rgb(120, 180, 214), Color.rgb(214, 234, 236), Color.rgb(255, 250, 226), listOf(Color.rgb(96, 140, 104), Color.rgb(70, 110, 84)), water = Color.rgb(70, 130, 160))
        val market = Scene(Color.rgb(242, 190, 120), Color.rgb(250, 226, 180), Color.rgb(255, 240, 200), listOf(Color.rgb(196, 120, 86), Color.rgb(150, 86, 70)))

        val films = (folders.create("Films") as FolderNameResult.Success).folder.id
        val books = (folders.create("Books") as FolderNameResult.Success).folder.id
        val music = (folders.create("Music") as FolderNameResult.Success).folder.id
        val places = (folders.create("Places") as FolderNameResult.Success).folder.id

        suspend fun add(title: String?, body: String, daysAgo: Long, cover: ImportImageResult.Success? = null, defaultCover: String? = null, folder: String? = null, pinned: Boolean = false) {
            val entry = entries.create(
                EntryContent(
                    title = title,
                    body = body,
                    experiencedOn = today.minusDays(daysAgo),
                    coverImageId = cover?.image?.id,
                    defaultCoverKey = defaultCover,
                    accentColor = cover?.accentColor,
                ),
            )
            if (pinned) entries.setPinned(entry.id, true)
            folder?.let { folders.addEntry(entry.id, it) }
        }

        add(
            "Winter letters",
            "A slow book about two neighbours who only ever write to each other. Nothing happens, and I couldn't stop reading.\n\n" +
                "> Some letters are just a way of saying: I am still here.\n\nI want to write more letters this year.",
            ChronoUnit.DAYS.between(today.minusYears(1), today), picture(snow), folder = books,
        )
        add("Rain on the tin roof", "Power cut all evening. Candles, tea, and the sound of rain on the shed roof for three hours. **Best concert of the month.**", 300, defaultCover = "tide")
        add(
            "Paper Garden",
            "Finished it on the bus home and missed my stop.\n\n- The chapter in the greenhouse\n- The last page, which I read twice\n- *Everything* about the grandmother",
            120, defaultCover = "ochre", folder = books, pinned = true,
        )
        add("The Quiet Corridor", "Episode four. The whole episode is one long walk down a corridor, and it works. I held my breath for the last five minutes.", 64, defaultCover = "slate", folder = films)
        add(null, "Couldn't sleep. Wrote down the dream about the lighthouse before it went.", ChronoUnit.DAYS.between(today.minusMonths(1), today), defaultCover = "plum")
        add("Sunday market", "Bought too many plums. The bread stall man remembered us from last year. Small, good day.", 21, picture(market, portrait = false), folder = places)
        add("First swim of the year", "Cold enough to shout. Worth it.\n\nThe lake was perfectly still when we got there, like glass.", 14, picture(lake), folder = places)
        add(
            "Night train to the coast",
            "Bottom bunk, window cracked open. Woke at every station and didn't mind once.\n\n> The stars looked close enough to knock on.",
            9, picture(night), folder = places,
        )
        add("Slow Orchard", "Listened to the whole album twice in a row on a walk. **Track six** is the one. Quiet, warm, a bit sad, like late September.", 6, defaultCover = "moss", folder = music)
        add(
            "A week in the hills",
            "Seven days, no plans.\n\n- Morning walks before anyone else was up\n- Bread from the village, still warm\n- Reading on the porch until the light went\n\n" +
                BodyTokens.voiceToken(voice(12)) + "\n\nI want to come back in the autumn.",
            3, picture(hills), folder = places, pinned = true,
        )
        add(
            "The Lantern Harbour",
            "A quiet film about a harbour town and the woman who keeps its lights. Almost no dialogue in the first twenty minutes, and I didn't miss it.\n\n" +
                "> You don't keep a light for the ships you see.\n\n" +
                "The colours stayed with me all the way home: deep blue water, orange windows, everything slow. **I want to see it again in the cinema.**",
            1, picture(harbour), folder = films,
        )
        db.close()
    }
}
