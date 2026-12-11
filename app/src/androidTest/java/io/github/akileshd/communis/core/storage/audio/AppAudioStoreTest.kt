package io.github.akileshd.communis.core.storage.audio

import android.Manifest
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.akileshd.communis.core.common.UuidIdGenerator
import io.github.akileshd.communis.core.database.MutableClock
import io.github.akileshd.communis.core.database.SandboxContext
import io.github.akileshd.communis.core.database.appContext
import io.github.akileshd.communis.core.database.inMemoryEncryptedDb
import io.github.akileshd.communis.core.database.repository.RoomAudioRepository
import io.github.akileshd.communis.domain.model.AudioRef
import io.github.akileshd.communis.domain.model.AudioSource
import io.github.akileshd.communis.domain.model.NewMarker
import io.github.akileshd.communis.feature.voice.data.AndroidVoiceRecorder
import io.github.akileshd.communis.testaudio.TestAudioFiles
import java.io.File
import java.io.RandomAccessFile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Recording and shared-audio import on the device's real codecs (DECISIONS.md #122-#124). */
@RunWith(AndroidJUnit4::class)
class AppAudioStoreTest {
    private val db = inMemoryEncryptedDb()
    private val refs = RoomAudioRepository(db, MutableClock(), UuidIdGenerator())
    private val sandbox = SandboxContext("audio-store")
    private val store = AppAudioStore(sandbox, refs, UuidIdGenerator(), Dispatchers.IO)
    private val importDir = File(sandbox.cacheDir, "import")
    private val audioDir = File(sandbox.filesDir, AppAudioStore.AUDIO_DIR)
    private lateinit var importBefore: Set<String>
    private lateinit var audioBefore: Set<String>

    @Before fun setUp() {
        importDir.mkdirs()
        importBefore = names(importDir)
        audioBefore = names(audioDir)
    }

    @After fun tearDown() {
        db.close()
        sandbox.delete()
    }

    private fun names(dir: File) = dir.listFiles().orEmpty().map { it.name }.toSet()

    private fun input(name: String, write: (File) -> Unit): File = File(importDir, "test-$name").also(write)

    private fun import(file: File): AudioImportResult = runBlocking { store.importShared(file) {} }

    private fun assertCleanedUp(file: File) {
        assertFalse("pending file must be deleted", file.exists())
        assertEquals("no temp files left", importBefore, names(importDir))
    }

    private fun success(result: AudioImportResult): AudioRef {
        assertTrue("expected success, got $result", result is AudioImportResult.Success)
        return (result as AudioImportResult.Success).audio
    }

    private class Track(val mime: String, val channels: Int, val sampleRate: Int, val durationMs: Long)

    private fun tracks(file: File): List<Track> {
        val ex = MediaExtractor()
        try {
            ex.setDataSource(file.path)
            return (0 until ex.trackCount).map { i ->
                val f = ex.getTrackFormat(i)
                Track(
                    f.getString(MediaFormat.KEY_MIME).orEmpty(),
                    if (f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) f.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 0,
                    if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE)) f.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 0,
                    if (f.containsKey(MediaFormat.KEY_DURATION)) f.getLong(MediaFormat.KEY_DURATION) / 1000 else -1,
                )
            }
        } finally {
            ex.release()
        }
    }

    /** The one stored format (#123): a single AAC mono 44.1 kHz track in an MP4. */
    private fun assertStoredFormat(ref: AudioRef, expectedMs: Long, toleranceMs: Long = 250) {
        val file = store.fileFor(ref.id)
        assertTrue(file.isFile)
        assertEquals(file.length(), ref.byteSize)
        assertEquals("ftyp", String(file.readBytes().copyOfRange(4, 8), Charsets.US_ASCII))
        val t = tracks(file).single()
        assertEquals("audio/mp4a-latm", t.mime)
        assertEquals(1, t.channels)
        assertEquals(44_100, t.sampleRate)
        assertTrue("duration ${t.durationMs} vs $expectedMs", kotlin.math.abs(t.durationMs - expectedMs) <= toleranceMs)
        assertTrue("ref duration ${ref.durationMs}", kotlin.math.abs(ref.durationMs - expectedMs) <= toleranceMs)
        assertTrue(ref.waveform.size in 1..Waveform.MAX_BUCKETS)
        assertTrue(ref.waveform.all { it in 0..255 })
    }

    private fun metadata(file: File, key: Int): String? = MediaMetadataRetriever().let { r ->
        try {
            r.setDataSource(file.path)
            r.extractMetadata(key)
        } finally {
            r.release()
        }
    }

    @Test fun realRecordingIsAnAacMonoM4a() {
        InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(appContext.packageName, Manifest.permission.RECORD_AUDIO)
        val recorder = AndroidVoiceRecorder(appContext)
        val temp = store.newRecordingFile()
        val peaks = mutableListOf<Int>()
        recorder.start(temp)
        val end = SystemClock.uptimeMillis() + 3_000
        while (SystemClock.uptimeMillis() < end) {
            SystemClock.sleep(50)
            peaks += recorder.maxAmplitude()
        }
        assertTrue(recorder.stop())
        recorder.release()
        val result = runBlocking { store.commitRecording(temp, peaks, listOf(NewMarker(1_000, "mark"))) }
        assertTrue("expected Saved, got $result", result is CommitResult.Saved)
        val ref = (result as CommitResult.Saved).audio
        assertEquals(AudioSource.RECORDED, ref.source)
        assertStoredFormat(ref, 3_000, toleranceMs = 400)
        assertFalse(temp.exists())
    }

    @Test fun emptyRecordingKeepsNothing() {
        val temp = store.newRecordingFile().apply { writeBytes(ByteArray(0)) }
        assertEquals(CommitResult.Empty, runBlocking { store.commitRecording(temp, emptyList(), emptyList()) })
        assertFalse(temp.exists())
        assertTrue(runBlocking { refs.allIds() }.isEmpty())
    }

    @Test fun sharedStereoM4aIsDownmixedResampledAndStripped() {
        val f = input("stereo.m4a") { TestAudioFiles.m4a(it, 3_000, 48_000, 2, true) }
        assertTrue("generated file has a location tag", metadata(f, MediaMetadataRetriever.METADATA_KEY_LOCATION) != null)
        val ref = success(import(f))
        assertEquals(AudioSource.SHARED, ref.source)
        assertStoredFormat(ref, 3_000)
        assertNull(metadata(store.fileFor(ref.id), MediaMetadataRetriever.METADATA_KEY_LOCATION))
        assertCleanedUp(f)
    }

    @Test fun sharedMp3LosesItsTitleAndCoverArt() {
        val f = input("song.mp3") { TestAudioFiles.mp3(it, 4_000, 128, true) }
        assertEquals(TestAudioFiles.MP3_TITLE, metadata(f, MediaMetadataRetriever.METADATA_KEY_TITLE))
        val ref = success(import(f))
        val out = store.fileFor(ref.id)
        assertStoredFormat(ref, 4_000, toleranceMs = 300)
        assertNull(metadata(out, MediaMetadataRetriever.METADATA_KEY_TITLE))
        val embedded = MediaMetadataRetriever().let { r -> try { r.setDataSource(out.path); r.embeddedPicture } finally { r.release() } }
        assertNull(embedded)
        assertFalse(String(out.readBytes(), Charsets.ISO_8859_1).contains(TestAudioFiles.MP3_TITLE))
        assertCleanedUp(f)
    }

    /** DECISIONS.md #134: a video sent as audio keeps only its first audio track. */
    @Test fun videoKeepsOnlyItsAudioTrack() {
        val f = input("clip.mp4") { TestAudioFiles.videoWithAudio(it) }
        assertEquals(2, tracks(f).size)
        val ref = success(import(f))
        assertStoredFormat(ref, 2_000)
        assertCleanedUp(f)
    }

    @Test fun refusals() {
        val cases = listOf(
            Triple("text.mp3", { f: File -> f.writeBytes(TestAudioFiles.textBytes()) }, setOf(AudioRejection.NotAudio)),
            Triple("empty.m4a", { f: File -> f.writeBytes(ByteArray(0)) }, setOf(AudioRejection.NotAudio)),
            Triple("broken.m4a", { f: File -> f.writeBytes(TestAudioFiles.truncatedMp4()) }, setOf(AudioRejection.NotAudio, AudioRejection.Unreadable)),
            Triple("long.mp3", { f: File -> TestAudioFiles.mp3(f, 32 * 60 * 1000, 32, false) }, setOf(AudioRejection.TooLong)),
            Triple("short.m4a", { f: File -> TestAudioFiles.m4a(f, 200, 44_100, 1, false) }, setOf(AudioRejection.TooShort)),
            Triple("huge.mp3", { f: File -> RandomAccessFile(f, "rw").use { it.setLength(AudioLimits.MAX_INPUT_BYTES + 1) } }, setOf(AudioRejection.TooLarge)),
        )
        cases.forEach { (name, write, expected) ->
            val f = input(name, write)
            val result = import(f)
            assertTrue("$name: $result", result is AudioImportResult.Refused && result.why in expected)
            assertCleanedUp(f)
        }
        assertEquals(audioBefore, names(audioDir))
        assertTrue(runBlocking { refs.allIds() }.isEmpty())
    }

    @Test fun filesOutsideTheImportFolderAreRefused() {
        val outside = File(sandbox.filesDir, "outside.m4a").apply { TestAudioFiles.m4a(this, 1_000, 44_100, 1, false) }
        try {
            assertEquals(AudioImportResult.Refused(AudioRejection.Unreadable), import(outside))
        } finally {
            outside.delete()
        }
    }

    @Test fun cancellingAnImportDeletesEveryTempFile() = runBlocking {
        val f = input("long.m4a") { TestAudioFiles.m4a(it, 120_000, 48_000, 2, false) }
        val started = CompletableDeferred<Unit>()
        val job = async(Dispatchers.Default) { store.importShared(f) { if (it > 0.05f) started.complete(Unit) } }
        started.await()
        job.cancelAndJoin()
        assertCleanedUp(f)
        assertTrue(refs.allIds().isEmpty())
        assertEquals(audioBefore, names(audioDir))
    }

    @Test fun fileForRefusesPaths() {
        assertTrue(runCatching { store.fileFor("../../databases/x") }.isFailure)
    }
}
