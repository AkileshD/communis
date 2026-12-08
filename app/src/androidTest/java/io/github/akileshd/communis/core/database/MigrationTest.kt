package io.github.akileshd.communis.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Every exported schema version must migrate to the current one on the encrypted database
 * (CLAUDE.md §8). When adding version N, add a data-preserving test for N-1 -> N here as well.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val name = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        CommunisDatabase::class.java,
        emptyList(),
        encryptedFactory(),
    )

    @Test fun everyVersionMigratesToCurrent() {
        for (version in 1..CommunisDatabase.VERSION) {
            appContext.deleteDatabase(name)
            helper.createDatabase(name, version).close()
            helper.runMigrationsAndValidate(name, CommunisDatabase.VERSION, true, *Migrations.ALL).close()
        }
        appContext.deleteDatabase(name)
    }

    @Test fun version1DataIsReadable() = runTest {
        appContext.deleteDatabase(name)
        helper.createDatabase(name, 1).apply {
            execSQL(
                "INSERT INTO entries (id, title, body, bodyPlain, coverImageId, defaultCoverKey, accentColor, " +
                    "experiencedOn, createdAt, updatedAt, pinned, pinnedAt) " +
                    "VALUES ('e1', 'T', 'b', 'b', NULL, NULL, NULL, 20000, 1000, 1000, 0, NULL)",
            )
            close()
        }
        val db = CommunisDatabase.build(appContext, encryptedFactory(), name)
        val all = db.entryDao().observeAllByCreatedAt().first()
        assertEquals(listOf("e1"), all.map { it.id })
        db.close()
        appContext.deleteDatabase(name)
    }

    /** 1 -> 2 adds `drafts`: existing entries survive and drafts work, incl. the FK cascade. */
    @Test fun migrate1To2KeepsEntriesAndAddsDrafts() {
        appContext.deleteDatabase(name)
        helper.createDatabase(name, 1).apply {
            execSQL(
                "INSERT INTO entries (id, title, body, bodyPlain, coverImageId, defaultCoverKey, accentColor, " +
                    "experiencedOn, createdAt, updatedAt, pinned, pinnedAt) " +
                    "VALUES ('e1', 'T', 'b', 'b', NULL, NULL, NULL, 20000, 1000, 1000, 1, 1000)",
            )
            close()
        }
        val db = helper.runMigrationsAndValidate(name, 2, true, Migrations.MIGRATION_1_2)
        db.query("SELECT id, pinned FROM entries").use { c ->
            assertEquals(1, c.count)
            c.moveToFirst()
            assertEquals("e1", c.getString(0))
            assertEquals(1, c.getInt(1))
        }
        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL(
            "INSERT INTO drafts (id, entryId, title, body, experiencedOn, createdAt, updatedAt) " +
                "VALUES ('d1', 'e1', NULL, 'x', 20000, 2000, 2000)",
        )
        db.execSQL("DELETE FROM entries WHERE id = 'e1'")
        db.query("SELECT COUNT(*) FROM drafts").use { c ->
            c.moveToFirst()
            assertEquals(0, c.getInt(0))
        }
        db.close()
        appContext.deleteDatabase(name)
    }
}
