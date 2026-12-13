package io.github.akileshd.communis.core.database

import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.akileshd.communis.domain.model.BuiltInFolder
import java.util.UUID

/**
 * The Comfort pile always exists (DECISIONS.md #171, #176 h). [ensure] runs in MIGRATION_6_7 and
 * on every open (a fresh install is created at the current version and never migrates). If no
 * folder is marked COMFORT, the user's own "comfort pile" folder (any case) is adopted, keeping
 * its entries; otherwise a new one is made, first in sort order. Plain SQL: safe inside a migration.
 */
object ComfortPile {
    const val NAME = "Comfort pile"
    const val NAME_KEY = "comfort pile"
    private val KEY = BuiltInFolder.COMFORT.key

    fun ensure(db: SupportSQLiteDatabase, newId: String = UUID.randomUUID().toString(), now: Long = System.currentTimeMillis()) {
        db.execSQL(
            "UPDATE folders SET builtIn = ?, name = ? WHERE nameKey = ? AND NOT EXISTS (SELECT 1 FROM folders WHERE builtIn = ?)",
            arrayOf<Any>(KEY, NAME, NAME_KEY, KEY),
        )
        db.execSQL(
            "INSERT INTO folders (id, name, nameKey, createdAt, sortOrder, builtIn) " +
                "SELECT ?, ?, ?, ?, COALESCE((SELECT MIN(sortOrder) FROM folders), 0) - 1, ? " +
                "WHERE NOT EXISTS (SELECT 1 FROM folders WHERE builtIn = ?)",
            arrayOf<Any>(newId, NAME, NAME_KEY, now, KEY, KEY),
        )
    }

    /** Added to every database the app builds, including the tests' in-memory ones. */
    val callback: RoomDatabase.Callback = object : RoomDatabase.Callback() {
        override fun onOpen(db: SupportSQLiteDatabase) = ensure(db)
    }
}
