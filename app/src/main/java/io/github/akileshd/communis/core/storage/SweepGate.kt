package io.github.akileshd.communis.core.storage

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex

/**
 * Keeps the orphan sweep and a backup apart (DECISIONS.md #198 a): export and import hold it for
 * their whole run, so no file they name is swept; a sweep that finds it held skips this start.
 */
@Singleton
class SweepGate @Inject constructor() {
    val mutex = Mutex()
}
