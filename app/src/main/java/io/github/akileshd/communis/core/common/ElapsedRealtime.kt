package io.github.akileshd.communis.core.common

/** Milliseconds since boot (`SystemClock.elapsedRealtime`): changing the wall clock can't move it. */
fun interface ElapsedRealtime {
    fun millis(): Long
}
