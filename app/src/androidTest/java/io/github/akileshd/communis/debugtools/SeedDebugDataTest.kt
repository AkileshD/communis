package io.github.akileshd.communis.debugtools

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.akileshd.communis.core.common.UuidIdGenerator
import io.github.akileshd.communis.core.database.appContext
import io.github.akileshd.communis.core.database.di.DatabaseModule
import io.github.akileshd.communis.core.database.repository.RoomAudioRepository
import io.github.akileshd.communis.core.database.repository.RoomDraftRepository
import io.github.akileshd.communis.core.database.repository.RoomDrawingRepository
import io.github.akileshd.communis.core.database.repository.RoomEntryRepository
import io.github.akileshd.communis.core.database.repository.RoomFolderRepository
import io.github.akileshd.communis.core.database.repository.RoomImageRefRepository
import io.github.akileshd.communis.core.storage.AppImageStore
import io.github.akileshd.communis.core.storage.ImportImageResult
import io.github.akileshd.communis.core.storage.audio.AppAudioStore
import io.github.akileshd.communis.core.storage.audio.CommitResult
import io.github.akileshd.communis.core.storage.drawing.AppDrawingRenderer
import io.github.akileshd.communis.core.storage.drawing.AppDrawingStore
import io.github.akileshd.communis.domain.details.EntryDetails
import io.github.akileshd.communis.domain.details.Experience
import io.github.akileshd.communis.domain.details.FavouriteMoment
import io.github.akileshd.communis.domain.details.FixedStamp
import io.github.akileshd.communis.domain.details.Stamp
import io.github.akileshd.communis.domain.model.DraftContent
import io.github.akileshd.communis.domain.model.DraftCover
import io.github.akileshd.communis.domain.model.DrawPage
import io.github.akileshd.communis.domain.model.DrawingContent
import io.github.akileshd.communis.domain.model.EntryContent
import io.github.akileshd.communis.domain.model.FolderNameResult
import io.github.akileshd.communis.domain.model.ImageLayout
import io.github.akileshd.communis.domain.model.ImageSource
import io.github.akileshd.communis.domain.model.ImageToken
import io.github.akileshd.communis.domain.model.NewEntryRelations
import io.github.akileshd.communis.domain.model.NewMarker
import io.github.akileshd.communis.domain.model.Stroke
import io.github.akileshd.communis.domain.text.BodyTokens
import io.github.akileshd.communis.feature.drawing.domain.SaveDrawing
import io.github.akileshd.communis.testaudio.TestAudioFiles
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Not a test: fills the **debug app's real journal** with generated entries for hands-on checks
 * (Home carousel, entry view, backup round trips). Skipped unless run with `-e seed true`:
 *
 * `./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=io.github.akileshd.communis.debugtools.SeedDebugDataTest -Pandroid.testInstrumentationRunnerArguments.seed=true -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true`
 *
 * Every picture is generated here and every sound is a sine tone; nothing comes from the device.
 * Covers everything Phase 5's backup must carry: photo and designed covers, inline images in
 * several layouts, drawings on a photo, a cover and a blank page, voice notes with markers, every
 * Details mark, a thread of three, the Comfort pile, a waiting letter, a pinned entry, a folder,
 * a new-entry draft with a link and an edit draft.
 */
@RunWith(AndroidJUnit4::class)
class SeedDebugDataTest {
    @Test fun seed() = runBlocking<Unit> {
        assumeTrue(InstrumentationRegistry.getArguments().getString("seed") == "true")
        val context = appContext
        val db = DatabaseModule.provideDatabase(context, DatabaseModule.provideDatabaseKeyManager(context))
        val clock = Clock.systemDefaultZone()
        val ids = UuidIdGenerator()
        val refs = RoomImageRefRepository(db, clock, ids)
        val entries = RoomEntryRepository(db, clock, ids)
        val drafts = RoomDraftRepository(db, clock, ids)
        val folders = RoomFolderRepository(db, clock, ids)
        val audioRefs = RoomAudioRepository(db, clock, ids)
        val drawingRefs = RoomDrawingRepository(db, clock)
        val images = AppImageStore(context, refs, ids, Dispatchers.IO)
        val audio = AppAudioStore(context, audioRefs, ids, Dispatchers.IO)
        val drawingFiles = AppDrawingStore(context, Dispatchers.IO)
        val saveDrawing = SaveDrawing(drawingRefs, drawingFiles, AppDrawingRenderer(images, Dispatchers.IO), images, refs)
        val today = LocalDate.now()

        suspend fun picture(w: Int, h: Int, from: Int, to: Int, seed: Int): ImportImageResult.Success {
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            c.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), from, to, Shader.TileMode.CLAMP) })
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(90, 255, 255, 255) }
            repeat(5) { i -> c.drawCircle(w * ((seed * 37 + i * 53) % 100) / 100f, h * ((seed * 11 + i * 29) % 100) / 100f, w / (6f + i), p) }
            val file = images.newImportFile()
            file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            return images.importFile(file, ImageSource.DEVICE) as ImportImageResult.Success
        }

        suspend fun voice(seconds: Int, markers: List<NewMarker>): String {
            val temp = audio.newRecordingFile()
            TestAudioFiles.m4a(temp, seconds * 1000, 44_100, 1, false)
            val peaks = List(64) { (40 + (it * 37) % 180) }
            return (audio.commitRecording(temp, peaks, markers) as CommitResult.Saved).audio.id
        }

        fun line(x0: Float, y0: Float, x1: Float, y1: Float, color: Int, width: Float) =
            Stroke(color, width, FloatArray(20) { i -> if (i % 2 == 0) x0 + (x1 - x0) * (i / 2) / 9f else y0 + (y1 - y0) * (i / 2) / 9f + 0.03f * kotlin.math.sin(i.toFloat()) })

        suspend fun drawing(base: String?, aspect: Float, page: DrawPage): String {
            val id = ids.newId()
            val strokes = listOf(line(0.1f, 0.2f, 0.9f, 0.3f, 2, 0.03f), line(0.2f, 0.8f, 0.8f, 0.5f, 3, 0.012f), line(0.5f, 0.1f, 0.5f, 0.9f, 0, 0.005f))
            return requireNotNull(saveDrawing(id, base, aspect, DrawingContent(page, strokes))).id
        }

        val img = { id: String, layout: ImageLayout, caption: String? -> BodyTokens.imageToken(ImageToken(id, layout, caption)) }
        val longText = List(6) {
            "The light in the last third stayed with me long after the credits. I keep coming back to how quiet it was, " +
                "how little it explained, and how the small gestures did all the work. Paragraph ${it + 1}."
        }.joinToString("\n\n")

        // 1. Photo cover, highlight, voice note with markers, pinned, stamps + moment + again.
        val arrivalCover = picture(1600, 1000, Color.rgb(32, 58, 92), Color.rgb(196, 142, 88), 1)
        val v1 = voice(8, listOf(NewMarker(1_500, "the heptapods"), NewMarker(5_200, "the twist")))
        val arrival = entries.create(
            EntryContent(
                title = "Arrival",
                body = "> Despite knowing the journey, I embrace it.\n\n$longText\n\n${BodyTokens.voiceToken(v1)}\n\nA note recorded on the way home.",
                experiencedOn = today.minusDays(420),
                coverImageId = arrivalCover.image.id,
                accentColor = arrivalCover.accentColor,
                details = EntryDetails(
                    stamps = listOf(Stamp.Fixed(FixedStamp.MOVED), Stamp.Custom("linguistics")),
                    experience = Experience.AGAIN,
                    moment = FavouriteMoment(4_360, "the first word"),
                ),
            ),
        )
        entries.setPinned(arrival.id, true)

        // 2–4. A thread of three; inline images in several layouts; Comfort pile.
        val wide = picture(1800, 900, Color.rgb(20, 90, 80), Color.rgb(230, 210, 150), 2)
        val tall = picture(900, 1500, Color.rgb(120, 40, 60), Color.rgb(250, 190, 120), 3)
        val pairA = picture(1000, 1000, Color.rgb(60, 60, 130), Color.rgb(200, 200, 240), 4)
        val pairB = picture(1000, 1300, Color.rgb(140, 90, 30), Color.rgb(240, 220, 170), 5)
        val spiritedCover = picture(1000, 1400, Color.rgb(40, 100, 140), Color.rgb(240, 200, 120), 6)
        val spirited = entries.create(
            EntryContent(
                title = "Spirited Away",
                body = "> Once you've met someone you never really forget them.\n\nFirst time on a big screen.\n\n" +
                    "${img(wide.image.id, ImageLayout.Full, "the bathhouse at dusk")}\n\n$longText\n\n" +
                    "${img(tall.image.id, ImageLayout.WrapRight, null)}\n\nThe train over the water is the quietest scene I know. It goes on for minutes and nothing happens and everything does.\n\n" +
                    "${img(pairA.image.id, ImageLayout.Pair, "ticket")}\n${img(pairB.image.id, ImageLayout.Pair, "programme")}\n\nEnd.",
                experiencedOn = today.minusDays(700),
                coverImageId = spiritedCover.image.id,
                accentColor = spiritedCover.accentColor,
                details = EntryDetails(stamps = listOf(Stamp.Fixed(FixedStamp.BEAUTIFUL), Stamp.Fixed(FixedStamp.STAYED)), experience = Experience.FIRST),
            ),
        )
        val rewatch = entries.create(
            EntryContent(
                title = "Spirited Away, again",
                body = "Rewatched with the sound up. ${"Noticed the stairs this time. ".repeat(6)}",
                experiencedOn = today.minusDays(200),
                details = EntryDetails(experience = Experience.AGAIN, stamps = listOf(Stamp.Fixed(FixedStamp.COMFORTING))),
            ),
        )
        val third = entries.create(
            EntryContent(
                title = "Spirited Away, third time",
                body = "> Nothing that happens is ever forgotten.\n\nWatched it with my sister. ${longText.take(300)}",
                experiencedOn = today.minusDays(45),
            ),
        )
        entries.link(rewatch.id, spirited.id)
        entries.link(third.id, spirited.id)
        folders.setInComfortPile(spirited.id, true)
        folders.setInComfortPile(rewatch.id, true)

        // 5. Designed cover, highlight, drawing on a blank page, unfinished.
        val blank = drawing(null, 0.75f, DrawPage.Paper)
        val perfect = entries.create(
            EntryContent(
                title = "Perfect Days",
                body = "> Next time is next time. Now is now.\n\nHalfway through; paused at the bathhouse.\n\n${img(blank, ImageLayout.Inset, "a sketch of the tree")}\n\n$longText",
                experiencedOn = today.minusDays(60),
                details = EntryDetails(unfinished = true, stamps = listOf(Stamp.Fixed(FixedStamp.SLOW_BURN))),
            ),
        )

        // 6. Photo cover with a drawing on it; an inline drawing on a photo.
        val gigCover = picture(1200, 1200, Color.rgb(15, 15, 40), Color.rgb(240, 120, 60), 7)
        val coverDrawing = drawing(gigCover.image.id, 1f, DrawPage.Image)
        val coverRender = requireNotNull(drawingRefs.get(coverDrawing)).renderImageId
        val inlinePhoto = picture(1600, 1200, Color.rgb(70, 30, 90), Color.rgb(250, 230, 120), 8)
        val inlineDrawing = drawing(inlinePhoto.image.id, 4f / 3f, DrawPage.Image)
        val v2 = voice(4, listOf(NewMarker(2_000, "the solo")))
        val gig = entries.create(
            EntryContent(
                title = "Blue Giant",
                body = "Loud. ${BodyTokens.voiceToken(v2).let { "\n\n$it\n\n" }}${img(inlineDrawing, ImageLayout.Scrap, "drew on the poster")}\n\nThe drums.",
                experiencedOn = today.minusDays(33),
                coverImageId = coverRender,
                accentColor = images.accentOf(coverRender),
                details = EntryDetails(stamps = listOf(Stamp.Fixed(FixedStamp.LAUGHED), Stamp.Fixed(FixedStamp.CRIED), Stamp.Custom("loud"))),
            ),
        )

        // 7. Photo cover, short body, no highlight; in a folder.
        val moodCover = picture(1100, 1500, Color.rgb(110, 20, 20), Color.rgb(30, 10, 10), 9)
        val mood = entries.create(
            EntryContent(
                title = "In the Mood for Love",
                body = "Red corridors. The noodle shop. Rain.",
                experiencedOn = today.minusDays(800),
                coverImageId = moodCover.image.id,
                accentColor = moodCover.accentColor,
            ),
        )
        val films = (folders.create("Films") as FolderNameResult.Success).folder
        listOf(mood.id, arrival.id, spirited.id).forEach { folders.addEntry(it, films.id) }

        // 8–9. Recent ones without a cover; one is a letter that opened.
        entries.create(EntryContent(title = "Songs for later", body = "A list I keep adding to.\n\n- Nina Simone\n- Ryuichi Sakamoto\n- Alice Coltrane", experiencedOn = today.minusDays(3)))
        entries.create(EntryContent(title = null, body = "No title on this one, just a thought about the walk home and the sound of the trams.", experiencedOn = today.minusDays(1)))

        // 10. A waiting letter.
        entries.create(EntryContent(title = "To me, next year", body = "Did you finish Perfect Days?", experiencedOn = today, opensOn = today.plusYears(1)))

        // Drafts: a new entry linked to Arrival with a cover, and an edit of In the Mood for Love.
        val draftCover = picture(1000, 1300, Color.rgb(90, 120, 60), Color.rgb(220, 240, 200), 10)
        drafts.save(
            null,
            DraftContent(
                entryId = null,
                title = "Story of Your Life",
                body = "Reading the story the film came from.",
                experiencedOn = today,
                cover = DraftCover(draftCover.image.id, draftCover.accentColor),
                details = EntryDetails(stamps = listOf(Stamp.Custom("linguistics"))),
                relations = NewEntryRelations(linkToEntryId = arrival.id, inComfortPile = true),
            ),
        )
        drafts.save(null, DraftContent(entryId = mood.id, title = "In the Mood for Love", body = "Red corridors. The noodle shop. Rain. (edit in progress)", experiencedOn = today.minusDays(800)))

        check(entries.observeEntries(io.github.akileshd.communis.domain.model.EntrySort.EXPERIENCED_ON).first().size >= 9)
        check(gig.id.isNotEmpty() && perfect.id.isNotEmpty())
        db.close()
    }
}
