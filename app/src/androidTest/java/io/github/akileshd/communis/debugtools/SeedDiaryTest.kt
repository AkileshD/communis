package io.github.akileshd.communis.debugtools

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.akileshd.communis.core.common.UuidIdGenerator
import io.github.akileshd.communis.core.database.appContext
import io.github.akileshd.communis.core.database.di.DatabaseModule
import io.github.akileshd.communis.core.database.repository.RoomAudioRepository
import io.github.akileshd.communis.core.database.repository.RoomDiaryRepository
import io.github.akileshd.communis.core.database.repository.RoomEntryRepository
import io.github.akileshd.communis.core.database.repository.RoomFolderRepository
import io.github.akileshd.communis.core.storage.audio.AppAudioStore
import io.github.akileshd.communis.core.storage.audio.CommitResult
import io.github.akileshd.communis.domain.details.EntryDetails
import io.github.akileshd.communis.domain.details.Experience
import io.github.akileshd.communis.domain.details.FavouriteMoment
import io.github.akileshd.communis.domain.details.FixedStamp
import io.github.akileshd.communis.domain.details.Stamp
import io.github.akileshd.communis.domain.model.BuiltInDiary
import io.github.akileshd.communis.domain.model.EntryContent
import io.github.akileshd.communis.domain.text.BodyTokens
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
 * Not a test: fills the **debug app** with 15 invented entries across three diaries and two months, with
 * every mark, for checking the Diary (#234). Skipped unless run with `-e seed diary`:
 *
 * `./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=io.github.akileshd.communis.debugtools.SeedDiaryTest -Pandroid.testInstrumentationRunnerArguments.seed=diary -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true`
 */
@RunWith(AndroidJUnit4::class)
class SeedDiaryTest {
    @Test fun seed() = runBlocking<Unit> {
        assumeTrue(InstrumentationRegistry.getArguments().getString("seed") == "diary")
        val context = appContext
        val db = DatabaseModule.provideDatabase(context, DatabaseModule.provideDatabaseKeyManager(context))
        val clock = Clock.systemDefaultZone()
        val ids = UuidIdGenerator()
        val entries = RoomEntryRepository(db, clock, ids)
        val folders = RoomFolderRepository(db, clock, ids)
        val diaries = RoomDiaryRepository(db, clock, ids)
        val audio = AppAudioStore(context, RoomAudioRepository(db, clock, ids), ids, Dispatchers.IO)
        val all = diaries.diaries().first()
        fun id(b: BuiltInDiary) = all.first { it.builtIn == b }.id
        val movies = id(BuiltInDiary.MOVIES)
        val anime = id(BuiltInDiary.ANIME_MANGA)
        val books = id(BuiltInDiary.BOOKS)
        val month = LocalDate.now().withDayOfMonth(1)
        val last = month.minusMonths(1)

        suspend fun voice(): String {
            val temp = audio.newRecordingFile()
            TestAudioFiles.m4a(temp, 3_000, 44_100, 1, false)
            return (audio.commitRecording(temp, List(64) { 40 + it % 90 }, emptyList()) as CommitResult.Saved).audio.id
        }

        data class Seed(val title: String, val diary: String, val day: LocalDate, val details: EntryDetails = EntryDetails.EMPTY, val pin: Boolean = false, val voice: Boolean = false, val comfort: Boolean = false)
        val cried = Stamp.Fixed(FixedStamp.CRIED)
        val moved = Stamp.Fixed(FixedStamp.MOVED)
        val seeds = listOf(
            Seed("The Lantern Keeper", movies, month.plusDays(13), EntryDetails(listOf(cried, moved), Experience.AGAIN, true, FavouriteMoment(4360, "the bell")), pin = true, voice = true, comfort = true),
            Seed("Harbour Lights at the End of a Very Long Winter Evening", movies, month.plusDays(9), EntryDetails(experience = Experience.FIRST)),
            Seed("Quiet Orchard", movies, month.plusDays(9)),
            Seed("Paper Boats", movies, month.plusDays(2), EntryDetails(listOf(Stamp.Custom("harbour")))),
            Seed("North Window", movies, last.plusDays(27), EntryDetails(unfinished = true), voice = true),
            Seed("Salt and Glass", movies, last.plusDays(4), pin = true),
            Seed("Moonlit Relay, episode 3", anime, month.plusDays(11), EntryDetails(listOf(Stamp.Fixed(FixedStamp.LAUGHED)), Experience.FIRST)),
            Seed("Moonlit Relay, episode 4", anime, month.plusDays(12), EntryDetails(moment = FavouriteMoment(610))),
            Seed("Clockwork Garden", anime, last.plusDays(20), comfort = true),
            Seed("Stone Kite, volume 2", anime, last.plusDays(1), EntryDetails(experience = Experience.AGAIN)),
            Seed("The Cartographer's Daughter", books, month.plusDays(5), EntryDetails(listOf(Stamp.Fixed(FixedStamp.SLOW_BURN)), unfinished = true)),
            Seed("A Field Guide to Fog", books, month.plusDays(1)),
            Seed("Seven Bridges", books, last.plusDays(15), pin = true),
            Seed("Letters from the Lighthouse", books, last.plusDays(8), EntryDetails(listOf(Stamp.Fixed(FixedStamp.STAYED)))),
            Seed("Winter Almanac", books, last.plusDays(2), voice = true),
        )
        val made = seeds.map { s ->
            val body = "Invented words for a diary check." + if (s.voice) "\n" + BodyTokens.voiceToken(voice()) else ""
            val e = entries.create(EntryContent(s.title, body, s.day, details = s.details.copy(diaryId = s.diary)))
            if (s.pin) entries.setPinned(e.id, true)
            if (s.comfort) folders.setInComfortPile(e.id, true)
            e
        }
        // A thread: the two Moonlit Relay episodes.
        entries.link(made[7].id, made[6].id)
        // One entry in no diary.
        entries.create(EntryContent("Nowhere in particular", "Not in a diary.", month))
    }
}
