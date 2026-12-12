package io.github.akileshd.communis.core.database

import androidx.room.Room
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.akileshd.communis.core.database.repository.RoomEntryRepository
import io.github.akileshd.communis.core.common.UuidIdGenerator
import io.github.akileshd.communis.domain.model.EntryContent
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Proves the on-disk database is SQLCipher-encrypted and that FTS4 works on it (DECISIONS.md #30). */
@RunWith(AndroidJUnit4::class)
class EncryptedDatabaseTest {
    private val name = "encrypted-test.db"

    private fun open(seed: Int = 7) = Room.databaseBuilder(appContext, CommunisDatabase::class.java, name)
        .openHelperFactory(encryptedFactory(seed))
        .addMigrations(*Migrations.ALL)
        .build()

    @Before @After fun clean() {
        appContext.deleteDatabase(name)
    }

    @Test fun fileIsNotPlainSqlite() = runTest {
        val db = open()
        RoomEntryRepository(db, MutableClock(), UuidIdGenerator())
            .create(EntryContent("secret title", "secret body text", LocalDate.of(2026, 1, 1)))
        db.close()

        val bytes = appContext.getDatabasePath(name).readBytes()
        val header = String(bytes.copyOfRange(0, 16), Charsets.US_ASCII)
        assertFalse("header must not be plain SQLite", header.startsWith("SQLite format 3"))
        val text = String(bytes, Charsets.ISO_8859_1)
        assertFalse(text.contains("secret body text"))
        assertFalse(text.contains("secret title"))
    }

    @Test fun usesSqlCipher() {
        val db = open()
        db.openHelper.writableDatabase.query(SimpleSQLiteQuery("PRAGMA cipher_version")).use { c ->
            assertTrue(c.moveToFirst())
            assertNotNull(c.getString(0))
        }
        db.close()
    }

    @Test fun reopensWithSameKey() = runTest {
        open().apply {
            RoomEntryRepository(this, MutableClock(), UuidIdGenerator())
                .create(EntryContent(null, "kept", LocalDate.of(2026, 1, 1)))
            close()
        }
        val db = open()
        assertEquals(1, db.entryDao().observeAllByCreatedAt(java.time.LocalDate.of(2026, 12, 12)).first().size)
        db.close()
    }

    @Test fun wrongKeyCannotOpen() = runTest {
        open().apply {
            RoomEntryRepository(this, MutableClock(), UuidIdGenerator())
                .create(EntryContent(null, "kept", LocalDate.of(2026, 1, 1)))
            close()
        }
        val db = open(seed = 99)
        val error = runCatching { db.openHelper.writableDatabase }.exceptionOrNull()
        db.close()
        assertNotNull("opening with the wrong key must fail", error)
        assertTrue("database file must survive a failed open", appContext.getDatabasePath(name).exists())
    }

    @Test fun ftsWorksOnEncryptedFile() = runTest {
        val db = open()
        val repo = RoomEntryRepository(db, MutableClock(), UuidIdGenerator())
        val day = LocalDate.of(2026, 3, 3)
        val a = repo.create(EntryContent("Le Fabuleux Destin d'Amélie Poulain", "A **gentle** film about Paris.", day))
        val b = repo.create(EntryContent(null, "> Spirited away again, still *wonderful*", day))
        repo.create(EntryContent("Unrelated", "nothing to see", day))

        assertEquals(listOf(a.id), repo.search("amelie").first().map { it.id })
        assertEquals(listOf(a.id), repo.search("GENTLE par").first().map { it.id })
        assertEquals(listOf(b.id), repo.search("wonder").first().map { it.id })
        assertEquals(emptyList<String>(), repo.search("gentle wonderful").first().map { it.id })
        assertEquals(emptyList<String>(), repo.search("\"*:").first())
        db.close()
    }
}
