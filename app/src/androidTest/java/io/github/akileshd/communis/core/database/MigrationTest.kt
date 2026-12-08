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
}
