package io.github.akileshd.communis.core.database

import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.akileshd.communis.domain.model.BuiltInDiary
import io.github.akileshd.communis.domain.model.DiaryName
import java.util.UUID

/**
 * The four built-in diaries always exist (DECISIONS.md #233). [ensure] runs in MIGRATION_7_8 and on
 * every open (a fresh install never migrates; a replace-restore of an older snapshot has none).
 * A missing built-in adopts the user's own diary of the same name (any case), else is inserted
 * with its place in the order. Plain SQL: safe inside a migration.
 */
object Diaries {
    fun ensure(db: SupportSQLiteDatabase, newId: () -> String = { UUID.randomUUID().toString() }, now: Long = System.currentTimeMillis()) {
        BuiltInDiary.entries.forEachIndexed { index, diary ->
            val key = DiaryName.keyOf(diary.defaultName)
            db.execSQL(
                "UPDATE diaries SET builtIn = ?, hidden = 0 WHERE nameKey = ? AND builtIn IS NULL " +
                    "AND NOT EXISTS (SELECT 1 FROM diaries WHERE builtIn = ?)",
                arrayOf<Any>(diary.key, key, diary.key),
            )
            db.execSQL(
                "INSERT INTO diaries (id, name, nameKey, builtIn, hidden, sortOrder, createdAt) " +
                    "SELECT ?, ?, ?, ?, 0, ?, ? WHERE NOT EXISTS (SELECT 1 FROM diaries WHERE builtIn = ?)",
                arrayOf<Any>(newId(), diary.defaultName, key, diary.key, index, now, diary.key),
            )
        }
    }

    /** Added to every database the app builds, including the tests' in-memory ones. */
    val callback: RoomDatabase.Callback = object : RoomDatabase.Callback() {
        override fun onOpen(db: SupportSQLiteDatabase) = ensure(db)
    }
}
