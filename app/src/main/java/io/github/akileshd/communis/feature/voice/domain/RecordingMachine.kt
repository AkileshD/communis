package io.github.akileshd.communis.feature.voice.domain

/**
 * The recording sheet's state machine (DECISIONS.md #122, #125). Pure: the ViewModel feeds it
 * events and carries out the effects it returns, so start, mark, the 5-minute stop, the
 * background stop and cancel are unit-tested without a microphone.
 */
enum class RecordingPhase { Idle, Recording, Stopping, Finished, Cancelled, Failed }

enum class StopReason { Done, Cap, Background }

data class RecordingState(
    val phase: RecordingPhase = RecordingPhase.Idle,
    val elapsedMs: Long = 0,
    /** One amplitude per tick, for the live waveform and the stored one. */
    val peaks: List<Int> = emptyList(),
    /** Marker positions dropped while recording. */
    val marks: List<Long> = emptyList(),
    /** The "30 seconds left" line is showing. */
    val nearEnd: Boolean = false,
    val stopReason: StopReason? = null,
)

sealed interface RecordingEvent {
    data object Start : RecordingEvent
    data class Tick(val elapsedMs: Long, val amplitude: Int) : RecordingEvent
    data object Mark : RecordingEvent
    data class Stop(val reason: StopReason) : RecordingEvent
    data object Cancel : RecordingEvent

    /** The recorder could not start or stopped with an error. */
    data object Fail : RecordingEvent

    /** The file was stored (or nothing usable was recorded). */
    data object Committed : RecordingEvent
}

sealed interface RecordingEffect {
    data object BeginRecorder : RecordingEffect
    data class StopAndKeep(val reason: StopReason) : RecordingEffect
    data object StopAndDiscard : RecordingEffect
    data object WarnNearEnd : RecordingEffect
}

class RecordingMachine(
    private val capMs: Long,
    private val warnBeforeEndMs: Long,
    /** Marks closer than this to the previous one are ignored (a double tap is one mark). */
    private val minMarkGapMs: Long = MIN_MARK_GAP_MS,
) {
    data class Transition(val state: RecordingState, val effects: List<RecordingEffect> = emptyList())

    fun reduce(s: RecordingState, e: RecordingEvent): Transition = when (e) {
        RecordingEvent.Start -> if (s.phase == RecordingPhase.Recording || s.phase == RecordingPhase.Stopping) {
            Transition(s)
        } else {
            Transition(RecordingState(phase = RecordingPhase.Recording), listOf(RecordingEffect.BeginRecorder))
        }
        is RecordingEvent.Tick -> tick(s, e)
        RecordingEvent.Mark -> {
            val last = s.marks.lastOrNull()
            if (s.phase != RecordingPhase.Recording || (last != null && s.elapsedMs - last < minMarkGapMs)) {
                Transition(s)
            } else {
                Transition(s.copy(marks = s.marks + s.elapsedMs))
            }
        }
        is RecordingEvent.Stop -> if (s.phase == RecordingPhase.Recording) {
            Transition(s.copy(phase = RecordingPhase.Stopping, stopReason = e.reason), listOf(RecordingEffect.StopAndKeep(e.reason)))
        } else {
            Transition(s)
        }
        RecordingEvent.Cancel -> if (s.phase == RecordingPhase.Recording) {
            Transition(s.copy(phase = RecordingPhase.Cancelled), listOf(RecordingEffect.StopAndDiscard))
        } else {
            Transition(s)
        }
        RecordingEvent.Fail -> Transition(s.copy(phase = RecordingPhase.Failed))
        RecordingEvent.Committed -> if (s.phase == RecordingPhase.Stopping) Transition(s.copy(phase = RecordingPhase.Finished)) else Transition(s)
    }

    private fun tick(s: RecordingState, e: RecordingEvent.Tick): Transition {
        if (s.phase != RecordingPhase.Recording) return Transition(s)
        val elapsed = e.elapsedMs.coerceIn(s.elapsedMs, capMs)
        var next = s.copy(elapsedMs = elapsed, peaks = s.peaks + e.amplitude.coerceAtLeast(0))
        val effects = mutableListOf<RecordingEffect>()
        if (!s.nearEnd && elapsed >= capMs - warnBeforeEndMs) {
            next = next.copy(nearEnd = true)
            effects += RecordingEffect.WarnNearEnd
        }
        if (elapsed >= capMs) {
            next = next.copy(phase = RecordingPhase.Stopping, stopReason = StopReason.Cap)
            effects += RecordingEffect.StopAndKeep(StopReason.Cap)
        }
        return Transition(next, effects)
    }

    companion object {
        const val MIN_MARK_GAP_MS = 300L
    }
}
