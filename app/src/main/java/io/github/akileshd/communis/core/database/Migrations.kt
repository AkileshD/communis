package io.github.akileshd.communis.core.database

import androidx.room.migration.Migration

/**
 * Every schema change gets a hand-written, tested migration here (CLAUDE.md §8). No destructive
 * fallback is configured, so a missing migration fails loudly instead of wiping user data.
 */
object Migrations {
    val ALL: Array<Migration> = emptyArray()
}
