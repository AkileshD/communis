package io.github.akileshd.communis.core.common

import java.time.Instant

/** When this app process started (wall clock). Files older than this belong to an earlier process. */
fun interface ProcessStart {
    fun instant(): Instant
}
