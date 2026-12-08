package io.github.akileshd.communis.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.akileshd.communis.core.crypto.DatabaseKeyException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A wrong key looks like SQLITE_NOTADB, which SQLite's open path treats as corruption; the stock
 * callback would then delete the file. Our factory must refuse to (DECISIONS.md #44, #55, #71).
 */
@RunWith(AndroidJUnit4::class)
class WrongKeyNeverDeletesTest {
    private val name = "wrong-key-test.db"

    @Test fun openingWithWrongKeyFailsAndKeepsTheFile() = runTest {
        appContext.deleteDatabase(name)
        CommunisDatabase.build(appContext, encryptedFactory(seed = 1), name).apply {
            openHelper.writableDatabase.execSQL(
                "INSERT INTO entries (id, title, body, bodyPlain, coverImageId, defaultCoverKey, accentColor, " +
                    "experiencedOn, createdAt, updatedAt, pinned, pinnedAt) " +
                    "VALUES ('e1', 'T', 'b', 'b', NULL, NULL, NULL, 20000, 1000, 1000, 0, NULL)",
            )
            close()
        }
        val file = appContext.getDatabasePath(name)
        val before = file.readBytes()

        val wrong = CommunisDatabase.build(appContext, encryptedFactory(seed = 2), name)
        val error = runCatching { wrong.openHelper.writableDatabase }.exceptionOrNull()
        wrong.close()
        requireNotNull(error) { "wrong key must not open" }
        assertEquals(DatabaseOpenResult.KeyLost, DatabaseOpener.classify(error))
        assertTrue("file still there", file.exists())
        assertArrayEquals("file untouched", before, file.readBytes())

        val right = CommunisDatabase.build(appContext, encryptedFactory(seed = 1), name)
        right.openHelper.writableDatabase.query("SELECT COUNT(*) FROM entries").use { c ->
            c.moveToFirst()
            assertEquals(1, c.getInt(0))
        }
        right.close()
        appContext.deleteDatabase(name)
    }

    /** Regression: DatabaseKeyException is checked; the opener must report KeyLost, not crash. */
    @Test fun missingKeyIsReportedAsKeyLost() = runTest {
        appContext.deleteDatabase(name)
        val db = CommunisDatabase.build(
            appContext,
            EncryptedOpenHelperFactory { throw DatabaseKeyException.KeyFileMissing() },
            name,
        )
        assertEquals(DatabaseOpenResult.KeyLost, DatabaseOpener(db, Dispatchers.IO).open())
        db.close()
        appContext.deleteDatabase(name)
    }
}
