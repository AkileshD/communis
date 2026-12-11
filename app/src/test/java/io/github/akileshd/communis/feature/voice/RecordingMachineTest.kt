package io.github.akileshd.communis.feature.voice

import io.github.akileshd.communis.feature.voice.domain.RecordingEffect
import io.github.akileshd.communis.feature.voice.domain.RecordingEvent
import io.github.akileshd.communis.feature.voice.domain.RecordingMachine
import io.github.akileshd.communis.feature.voice.domain.RecordingPhase
import io.github.akileshd.communis.feature.voice.domain.RecordingState
import io.github.akileshd.communis.feature.voice.domain.StopReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The recording sheet's state machine (DECISIONS.md #122, #125). */
class RecordingMachineTest {
    private val machine = RecordingMachine(capMs = 5 * 60_000L, warnBeforeEndMs = 30_000L)

    private fun run(vararg events: RecordingEvent): Pair<RecordingState, List<RecordingEffect>> {
        var s = RecordingState()
        val effects = mutableListOf<RecordingEffect>()
        events.forEach { e -> machine.reduce(s, e).also { s = it.state; effects += it.effects } }
        return s to effects
    }

    @Test fun startBeginsTheRecorderOnce() {
        val (s, effects) = run(RecordingEvent.Start, RecordingEvent.Start)
        assertEquals(RecordingPhase.Recording, s.phase)
        assertEquals(listOf(RecordingEffect.BeginRecorder), effects)
    }

    @Test fun ticksCollectPeaksAndNeverGoBackwards() {
        val (s, _) = run(RecordingEvent.Start, RecordingEvent.Tick(100, 500), RecordingEvent.Tick(50, -3), RecordingEvent.Tick(200, 900))
        assertEquals(200, s.elapsedMs)
        assertEquals(listOf(500, 0, 900), s.peaks)
    }

    @Test fun marksAreDroppedAtElapsedTimeAndDoubleTapsCountOnce() {
        val (s, _) = run(
            RecordingEvent.Start,
            RecordingEvent.Tick(1_000, 1), RecordingEvent.Mark, RecordingEvent.Mark,
            RecordingEvent.Tick(1_200, 1), RecordingEvent.Mark,
            RecordingEvent.Tick(1_400, 1), RecordingEvent.Mark,
        )
        assertEquals(listOf(1_000L, 1_400L), s.marks)
    }

    @Test fun markOutsideRecordingIsIgnored() {
        assertTrue(run(RecordingEvent.Mark).first.marks.isEmpty())
    }

    @Test fun doneStopsAndKeeps() {
        val (s, effects) = run(RecordingEvent.Start, RecordingEvent.Tick(20_000, 1), RecordingEvent.Stop(StopReason.Done))
        assertEquals(RecordingPhase.Stopping, s.phase)
        assertEquals(StopReason.Done, s.stopReason)
        assertEquals(RecordingEffect.StopAndKeep(StopReason.Done), effects.last())
        val (finished, _) = run(RecordingEvent.Start, RecordingEvent.Stop(StopReason.Done), RecordingEvent.Committed)
        assertEquals(RecordingPhase.Finished, finished.phase)
    }

    @Test fun warnsAtFourThirtyThenStopsAtTheCapKeepingTheNote() {
        val (warned, e1) = run(RecordingEvent.Start, RecordingEvent.Tick(269_999, 1), RecordingEvent.Tick(270_000, 1), RecordingEvent.Tick(280_000, 1))
        assertTrue(warned.nearEnd)
        assertEquals(1, e1.count { it == RecordingEffect.WarnNearEnd })
        assertEquals(RecordingPhase.Recording, warned.phase)

        val (capped, e2) = run(RecordingEvent.Start, RecordingEvent.Tick(10_000, 1), RecordingEvent.Tick(301_000, 1), RecordingEvent.Tick(302_000, 1))
        assertEquals(RecordingPhase.Stopping, capped.phase)
        assertEquals(300_000L, capped.elapsedMs)
        assertEquals(StopReason.Cap, capped.stopReason)
        assertEquals(listOf(RecordingEffect.BeginRecorder, RecordingEffect.WarnNearEnd, RecordingEffect.StopAndKeep(StopReason.Cap)), e2)
    }

    @Test fun backgroundStopKeepsTheNote() {
        val (s, effects) = run(RecordingEvent.Start, RecordingEvent.Tick(5_000, 1), RecordingEvent.Stop(StopReason.Background))
        assertEquals(StopReason.Background, s.stopReason)
        assertEquals(RecordingEffect.StopAndKeep(StopReason.Background), effects.last())
    }

    @Test fun backgroundWhenIdleDoesNothing() {
        val (s, effects) = run(RecordingEvent.Stop(StopReason.Background))
        assertEquals(RecordingPhase.Idle, s.phase)
        assertTrue(effects.isEmpty())
    }

    @Test fun cancelDiscards() {
        val (s, effects) = run(RecordingEvent.Start, RecordingEvent.Tick(5_000, 1), RecordingEvent.Cancel)
        assertEquals(RecordingPhase.Cancelled, s.phase)
        assertEquals(RecordingEffect.StopAndDiscard, effects.last())
        // A late stop after cancel keeps nothing.
        val t = machine.reduce(s, RecordingEvent.Stop(StopReason.Done))
        assertTrue(t.effects.isEmpty())
    }

    @Test fun failEndsRecordingAndRestartIsFresh() {
        val (failed, _) = run(RecordingEvent.Start, RecordingEvent.Tick(1_000, 3), RecordingEvent.Fail)
        assertEquals(RecordingPhase.Failed, failed.phase)
        val restarted = machine.reduce(failed, RecordingEvent.Start).state
        assertEquals(RecordingState(phase = RecordingPhase.Recording), restarted)
        assertFalse(restarted.nearEnd)
    }
}
