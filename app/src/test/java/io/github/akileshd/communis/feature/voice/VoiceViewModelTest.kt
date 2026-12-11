package io.github.akileshd.communis.feature.voice

import io.github.akileshd.communis.core.datastore.AppPreferencesRepository
import io.github.akileshd.communis.core.storage.audio.CommitResult
import io.github.akileshd.communis.domain.model.AudioSource
import io.github.akileshd.communis.domain.model.NewAudioRef
import io.github.akileshd.communis.domain.model.NewMarker
import io.github.akileshd.communis.feature.voice.domain.MicAction
import io.github.akileshd.communis.feature.voice.domain.RecordingPhase
import io.github.akileshd.communis.feature.voice.domain.StopReason
import io.github.akileshd.communis.feature.voice.ui.VoiceError
import io.github.akileshd.communis.feature.voice.ui.VoiceViewModel
import io.github.akileshd.communis.testing.FakeAudioRepository
import io.github.akileshd.communis.testing.FakeAudioStore
import io.github.akileshd.communis.testing.inMemoryPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Recording, the mic permission flow and markers while playing (DECISIONS.md #122, #125). */
@OptIn(ExperimentalCoroutinesApi::class)
class VoiceViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val appScope = CoroutineScope(dispatcher + SupervisorJob())
    private val audio = FakeAudioRepository()
    private val store = FakeAudioStore(audio)
    private val player = FakeVoicePlayback()
    private val permission = FakeMicPermission()
    private var recorder = FakeVoiceRecorder()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() {
        appScope.cancel()
        Dispatchers.resetMain()
    }

    private fun prefs() = inMemoryPreferences()

    private fun TestScope.vm(prefs: AppPreferencesRepository = prefs()) = VoiceViewModel(
        audio, store, player, { recorder }, { dispatcher.scheduler.currentTime }, prefs, permission, appScope,
    ).also { vm -> backgroundScope.launch { vm.uiState.collect {} } }

    @Test fun firstTapAsksOnceThenOnlyShowsTheLine() = runTest(dispatcher) {
        val prefs = prefs()
        val vm = vm(prefs)
        assertEquals(MicAction.Ask, vm.onMicTapped())
        assertTrue(prefs.preferences.first().micPermissionAsked)
        vm.onPermissionResult(false)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.showMicDenied)
        vm.onMicDeniedDismissed()
        assertEquals(MicAction.ShowDenied, vm.onMicTapped())
        advanceUntilIdle()
        assertTrue(vm.uiState.value.showMicDenied)
        assertNull(recorder.startedWith)
    }

    @Test fun grantedAfterPromptStartsRecording() = runTest(dispatcher) {
        val vm = vm()
        assertEquals(MicAction.Ask, vm.onMicTapped())
        vm.onPermissionResult(true)
        runCurrent()
        assertEquals(RecordingPhase.Recording, vm.uiState.value.recording.phase)
        assertTrue(vm.uiState.value.sheetOpen)
    }

    @Test fun offHidesTheMic() = runTest(dispatcher) {
        val prefs = prefs()
        prefs.setVoiceNotesEnabled(false)
        val vm = vm(prefs)
        permission.granted = true
        advanceUntilIdle()
        assertFalse(vm.uiState.value.voiceEnabled)
        assertEquals(MicAction.Hidden, vm.onMicTapped())
        assertNull(recorder.startedWith)
    }

    @Test fun recordWithMarksThenDoneStoresTheNote() = runTest(dispatcher) {
        permission.granted = true
        player.toggle("other")
        val vm = vm()
        assertEquals(MicAction.Record, vm.onMicTapped())
        assertFalse("recording pauses playback", player.state.value.playing)
        advanceTimeBy(5_000)
        vm.mark()
        vm.mark() // a double tap is one mark
        advanceTimeBy(10_000)
        vm.mark()
        advanceTimeBy(5_000)
        vm.done()
        advanceUntilIdle()
        val s = vm.uiState.value
        assertEquals(RecordingPhase.Finished, s.recording.phase)
        assertFalse(s.sheetOpen)
        assertEquals(1, recorder.stopped)
        val markers = store.committedMarkers.single()
        assertEquals(2, markers.size)
        assertTrue(markers[0].positionMs in 4_950L..5_000L)
        assertTrue(markers[1].positionMs in 14_950L..15_000L)
        val id = s.committedAudioId
        assertTrue(id != null && audio.refs.containsKey(id))
        vm.onCommittedConsumed()
        runCurrent()
        assertNull(vm.uiState.value.committedAudioId)
    }

    @Test fun capStopsAtFiveMinutesAndKeeps() = runTest(dispatcher) {
        permission.granted = true
        val vm = vm()
        vm.onMicTapped()
        advanceTimeBy(270_100)
        assertTrue(vm.uiState.value.recording.nearEnd)
        assertEquals(RecordingPhase.Recording, vm.uiState.value.recording.phase)
        advanceTimeBy(31_000)
        advanceUntilIdle()
        val r = vm.uiState.value.recording
        assertEquals(StopReason.Cap, r.stopReason)
        assertEquals(300_000L, r.elapsedMs)
        assertEquals(RecordingPhase.Finished, r.phase)
        assertTrue(vm.uiState.value.committedAudioId != null)
    }

    @Test fun leavingTheAppStopsAndKeeps() = runTest(dispatcher) {
        permission.granted = true
        player.toggle("a")
        val vm = vm()
        vm.onMicTapped()
        advanceTimeBy(3_000)
        vm.onBackground()
        advanceUntilIdle()
        assertEquals(StopReason.Background, vm.uiState.value.recording.stopReason)
        assertTrue(vm.uiState.value.committedAudioId != null)
        assertTrue(player.pauses >= 1)
    }

    @Test fun cancelKeepsNothing() = runTest(dispatcher) {
        permission.granted = true
        val vm = vm()
        vm.onMicTapped()
        advanceTimeBy(3_000)
        vm.cancel()
        advanceUntilIdle()
        assertEquals(RecordingPhase.Cancelled, vm.uiState.value.recording.phase)
        assertEquals(1, recorder.stopped)
        assertTrue(store.committedMarkers.isEmpty())
        assertNull(vm.uiState.value.committedAudioId)
    }

    @Test fun micBusyShowsAMessageNotACrash() = runTest(dispatcher) {
        permission.granted = true
        recorder = FakeVoiceRecorder(busy = true)
        val vm = vm()
        vm.onMicTapped()
        advanceUntilIdle()
        assertEquals(VoiceError.MicBusy, vm.uiState.value.error)
        assertEquals(RecordingPhase.Failed, vm.uiState.value.recording.phase)
        assertEquals(1, recorder.released)
        vm.onErrorShown()
        runCurrent()
        assertNull(vm.uiState.value.error)
    }

    @Test fun recorderThatProducedNothingSaysSo() = runTest(dispatcher) {
        permission.granted = true
        recorder = FakeVoiceRecorder(stopOk = false)
        val vm = vm()
        vm.onMicTapped()
        advanceTimeBy(200)
        vm.done()
        advanceUntilIdle()
        assertEquals(VoiceError.NothingRecorded, vm.uiState.value.error)
        assertTrue(store.committedMarkers.isEmpty())
    }

    @Test fun tooShortAndFailedCommitsSaySo() = runTest(dispatcher) {
        permission.granted = true
        store.commitResult = { _, _ -> CommitResult.Empty }
        val vm = vm()
        vm.onMicTapped()
        advanceTimeBy(1_000)
        vm.done()
        advanceUntilIdle()
        assertEquals(VoiceError.NothingRecorded, vm.uiState.value.error)
        vm.onErrorShown()
        store.commitResult = { _, _ -> CommitResult.Failed(java.io.IOException("x")) }
        vm.onMicTapped()
        advanceTimeBy(1_000)
        vm.done()
        advanceUntilIdle()
        assertEquals(VoiceError.RecordingFailed, vm.uiState.value.error)
    }

    @Test fun markWhilePlayingAddsAMarkerAtThePlayer() = runTest(dispatcher) {
        val ref = audio.add(NewAudioRef("audio/mp4", 1, 60_000, listOf(1, 2), AudioSource.RECORDED), listOf(NewMarker(1_000, "start")))
        val vm = vm()
        vm.setBodyVoiceIds(listOf(ref.id, "missing"))
        vm.togglePlay(ref.id)
        vm.seek(ref.id, 42_000)
        vm.markAtPlayback(ref.id)
        vm.markAtPlayback("not-playing")
        advanceUntilIdle()
        val note = vm.uiState.value.notes.getValue(ref.id)
        assertEquals(listOf(1_000L, 42_000L), note.markers.map { it.positionMs })
        assertFalse(vm.uiState.value.notes.containsKey("missing"))
        val added = note.markers.last()
        vm.renameMarker(added.id, "  the twist  ")
        advanceUntilIdle()
        assertEquals("the twist", vm.uiState.value.notes.getValue(ref.id).markers.last().label)
        vm.deleteMarker(added.id)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.notes.getValue(ref.id).markers.size)
    }
}
