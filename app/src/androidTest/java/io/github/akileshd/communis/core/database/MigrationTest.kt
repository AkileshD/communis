package io.github.akileshd.communis.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
        val all = db.entryDao().observeAllByCreatedAt(java.time.LocalDate.of(2026, 12, 12)).first()
        assertEquals(listOf("e1"), all.map { it.id })
        db.close()
        appContext.deleteDatabase(name)
    }

    /**
     * 1 -> 8 the way the app does it: Room opens a version 1 file with every migration and its open
     * callbacks. The entry survives, the Comfort pile and the four built-in diaries exist, and search
     * follows stamp words and the moment note through the triggers Room makes after migrating.
     */
    @Test fun version1To8OpensThroughRoom() = runTest {
        appContext.deleteDatabase(name)
        helper.createDatabase(name, 1).apply {
            execSQL(
                "INSERT INTO entries (id, title, body, bodyPlain, coverImageId, defaultCoverKey, accentColor, " +
                    "experiencedOn, createdAt, updatedAt, pinned, pinnedAt) " +
                    "VALUES ('e1', 'Frieren', 'b', 'the bell tower', NULL, NULL, NULL, 20000, 1000, 1000, 0, NULL)",
            )
            close()
        }
        val db = CommunisDatabase.build(appContext, encryptedFactory(), name)
        val all = db.entryDao().observeAllByCreatedAt(java.time.LocalDate.of(2026, 12, 12)).first()
        assertEquals(listOf("e1"), all.map { it.id })
        val sql = db.openHelper.writableDatabase
        fun matches(q: String) = sql.query("SELECT COUNT(*) FROM entries_fts WHERE entries_fts MATCH '$q'").use { c -> c.moveToFirst(); c.getInt(0) }
        assertEquals(1, matches("tower"))
        sql.execSQL("UPDATE entries SET detailsPlain = 'Cried rain on glass Himmel statue' WHERE id = 'e1'")
        assertEquals(1, matches("glass"))
        assertEquals(1, matches("himmel"))
        assertEquals(1, matches("tower"))
        sql.query("SELECT name, builtIn FROM folders").use { c ->
            assertEquals(1, c.count)
            c.moveToFirst()
            assertEquals("Comfort pile", c.getString(0))
            assertEquals("COMFORT", c.getString(1))
        }
        sql.query("SELECT builtIn FROM diaries ORDER BY sortOrder").use { c ->
            assertEquals(listOf("ANIME_MANGA", "MOVIES", "TV", "BOOKS"), generateSequence { if (c.moveToNext()) c.getString(0) else null }.toList())
        }
        sql.query("SELECT diaryId FROM entries").use { c -> c.moveToFirst(); assertTrue(c.isNull(0)) }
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

    /**
     * 2 -> 3 rebuilds `drafts` with the cover columns: drafts and their entry link survive,
     * the new columns start NULL, and deleting the cover image clears it (FK SET NULL).
     */
    @Test fun migrate2To3KeepsDraftsAndAddsCover() {
        appContext.deleteDatabase(name)
        helper.createDatabase(name, 2).apply {
            execSQL(
                "INSERT INTO entries (id, title, body, bodyPlain, coverImageId, defaultCoverKey, accentColor, " +
                    "experiencedOn, createdAt, updatedAt, pinned, pinnedAt) " +
                    "VALUES ('e1', 'T', 'b', 'b', NULL, NULL, NULL, 20000, 1000, 1000, 0, NULL)",
            )
            execSQL(
                "INSERT INTO drafts (id, entryId, title, body, experiencedOn, createdAt, updatedAt) " +
                    "VALUES ('d1', 'e1', 'Draft é', 'body', 20001, 2000, 2001)",
            )
            execSQL(
                "INSERT INTO drafts (id, entryId, title, body, experiencedOn, createdAt, updatedAt) " +
                    "VALUES ('d2', NULL, NULL, 'new', 20002, 3000, 3001)",
            )
            close()
        }
        val db = helper.runMigrationsAndValidate(name, 3, true, Migrations.MIGRATION_2_3)
        db.query(
            "SELECT id, entryId, title, body, experiencedOn, createdAt, updatedAt, coverImageId, coverAccentColor " +
                "FROM drafts ORDER BY id",
        ).use { c ->
            assertEquals(2, c.count)
            c.moveToFirst()
            assertEquals("d1", c.getString(0))
            assertEquals("e1", c.getString(1))
            assertEquals("Draft é", c.getString(2))
            assertEquals("body", c.getString(3))
            assertEquals(20001L, c.getLong(4))
            assertEquals(2000L, c.getLong(5))
            assertEquals(2001L, c.getLong(6))
            assertTrue(c.isNull(7))
            assertTrue(c.isNull(8))
            c.moveToNext()
            assertEquals("d2", c.getString(0))
            assertTrue(c.isNull(1))
        }
        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL(
            "INSERT INTO image_refs (id, source, width, height, mimeType, byteSize, createdAt) " +
                "VALUES ('i1', 'DEVICE', 10, 10, 'image/webp', 100, 4000)",
        )
        db.execSQL("UPDATE drafts SET coverImageId = 'i1', coverAccentColor = 123 WHERE id = 'd2'")
        db.execSQL("DELETE FROM image_refs WHERE id = 'i1'")
        db.query("SELECT coverImageId FROM drafts WHERE id = 'd2'").use { c ->
            c.moveToFirst()
            assertTrue(c.isNull(0))
        }
        // The entry cascade from version 2 still holds after the rebuild.
        db.execSQL("DELETE FROM entries WHERE id = 'e1'")
        db.query("SELECT id FROM drafts").use { c ->
            assertEquals(1, c.count)
            c.moveToFirst()
            assertEquals("d2", c.getString(0))
        }
        db.close()
        appContext.deleteDatabase(name)
    }

    /**
     * 3 -> 4 adds voice notes (#123): entries and drafts survive; cross-refs cascade with their
     * entry or draft, markers cascade with their audio, and audio in use can't be deleted (RESTRICT).
     */
    @Test fun migrate3To4KeepsDataAndAddsVoiceNotes() {
        appContext.deleteDatabase(name)
        helper.createDatabase(name, 3).apply {
            execSQL(
                "INSERT INTO entries (id, title, body, bodyPlain, coverImageId, defaultCoverKey, accentColor, " +
                    "experiencedOn, createdAt, updatedAt, pinned, pinnedAt) " +
                    "VALUES ('e1', 'T', 'b', 'b', NULL, NULL, NULL, 20000, 1000, 1000, 0, NULL)",
            )
            execSQL(
                "INSERT INTO drafts (id, entryId, title, body, experiencedOn, createdAt, updatedAt, coverImageId, coverAccentColor) " +
                    "VALUES ('d1', NULL, NULL, 'draft', 20001, 2000, 2001, NULL, NULL)",
            )
            close()
        }
        val db = helper.runMigrationsAndValidate(name, 4, true, Migrations.MIGRATION_3_4)
        db.query("SELECT (SELECT COUNT(*) FROM entries), (SELECT COUNT(*) FROM drafts)").use { c ->
            c.moveToFirst()
            assertEquals(1, c.getInt(0))
            assertEquals(1, c.getInt(1))
        }
        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL("INSERT INTO audio_refs (id, mimeType, byteSize, durationMs, waveform, source, createdAt) VALUES ('a1', 'audio/mp4', 10, 5000, X'00FF', 'RECORDED', 3000)")
        db.execSQL("INSERT INTO audio_refs (id, mimeType, byteSize, durationMs, waveform, source, createdAt) VALUES ('a2', 'audio/mp4', 10, 5000, X'00', 'SHARED', 3000)")
        db.execSQL("INSERT INTO voice_markers (id, audioId, positionMs, label, createdAt) VALUES ('m1', 'a2', 100, 'x', 3000)")
        db.execSQL("INSERT INTO entry_audio_cross_ref (entryId, audioId) VALUES ('e1', 'a1')")
        db.execSQL("INSERT INTO draft_audio_cross_ref (draftId, audioId) VALUES ('d1', 'a1')")
        val restricted = runCatching { db.execSQL("DELETE FROM audio_refs WHERE id = 'a1'") }
        assertTrue("audio in use can't be deleted", restricted.isFailure)
        db.execSQL("DELETE FROM entries WHERE id = 'e1'")
        db.execSQL("DELETE FROM drafts WHERE id = 'd1'")
        db.query("SELECT (SELECT COUNT(*) FROM entry_audio_cross_ref), (SELECT COUNT(*) FROM draft_audio_cross_ref)").use { c ->
            c.moveToFirst()
            assertEquals(0, c.getInt(0))
            assertEquals(0, c.getInt(1))
        }
        db.execSQL("DELETE FROM audio_refs WHERE id = 'a2'")
        db.query("SELECT COUNT(*) FROM voice_markers").use { c ->
            c.moveToFirst()
            assertEquals(0, c.getInt(0))
        }
        db.close()
        appContext.deleteDatabase(name)
    }

    /** 4 -> 5 adds image cross-refs and drawings (#139, #142): data kept, FKs as designed, RESTRICT holds. */
    @Test fun migrate4To5KeepsDataAndAddsImagesAndDrawings() {
        appContext.deleteDatabase(name)
        helper.createDatabase(name, 4).apply {
            execSQL("INSERT INTO image_refs (id, source, width, height, mimeType, byteSize, createdAt) VALUES ('cover', 'DEVICE', 10, 20, 'image/jpeg', 5, 1000)")
            execSQL(
                "INSERT INTO entries (id, title, body, bodyPlain, coverImageId, defaultCoverKey, accentColor, " +
                    "experiencedOn, createdAt, updatedAt, pinned, pinnedAt) " +
                    "VALUES ('e1', 'T', 'b\n[[voice:a1]]', 'b', 'cover', NULL, 7, 20000, 1000, 1000, 1, 1000)",
            )
            execSQL(
                "INSERT INTO drafts (id, entryId, title, body, experiencedOn, createdAt, updatedAt, coverImageId, coverAccentColor) " +
                    "VALUES ('d1', NULL, NULL, 'draft', 20001, 2000, 2001, 'cover', 3)",
            )
            execSQL("INSERT INTO audio_refs (id, mimeType, byteSize, durationMs, waveform, source, createdAt) VALUES ('a1', 'audio/mp4', 10, 5000, X'00FF', 'RECORDED', 3000)")
            execSQL("INSERT INTO entry_audio_cross_ref (entryId, audioId) VALUES ('e1', 'a1')")
            close()
        }
        val db = helper.runMigrationsAndValidate(name, 5, true, Migrations.MIGRATION_4_5)
        db.query("SELECT (SELECT COUNT(*) FROM entries), (SELECT COUNT(*) FROM drafts), (SELECT COUNT(*) FROM entry_audio_cross_ref), (SELECT coverImageId FROM entries), (SELECT pinned FROM entries)").use { c ->
            c.moveToFirst()
            assertEquals(1, c.getInt(0))
            assertEquals(1, c.getInt(1))
            assertEquals(1, c.getInt(2))
            assertEquals("cover", c.getString(3))
            assertEquals(1, c.getInt(4))
        }
        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL("INSERT INTO image_refs (id, source, width, height, mimeType, byteSize, createdAt) VALUES ('i1', 'CAMERA', 10, 20, 'image/jpeg', 5, 4000)")
        db.execSQL("INSERT INTO image_refs (id, source, width, height, mimeType, byteSize, createdAt) VALUES ('r1', 'DRAWING', 30, 40, 'image/jpeg', 5, 4000)")
        db.execSQL("INSERT INTO entry_image_cross_ref (entryId, imageId) VALUES ('e1', 'i1')")
        db.execSQL("INSERT INTO draft_image_cross_ref (draftId, imageId) VALUES ('d1', 'i1')")
        db.execSQL(
            "INSERT INTO drawings (id, baseImageId, renderImageId, aspectRatio, strokesFile, strokeCount, createdAt, updatedAt) " +
                "VALUES ('dr1', 'i1', 'r1', 0.75, 'dr1', 3, 4000, 4000)",
        )
        // RESTRICT: images named by a body or a drawing can't be deleted.
        assertTrue("image in a body", runCatching { db.execSQL("DELETE FROM image_refs WHERE id = 'i1'") }.isFailure)
        assertTrue("drawing render", runCatching { db.execSQL("DELETE FROM image_refs WHERE id = 'r1'") }.isFailure)
        // A drawing can't name an image that doesn't exist.
        assertTrue(
            runCatching {
                db.execSQL("INSERT INTO drawings (id, baseImageId, renderImageId, aspectRatio, strokesFile, strokeCount, createdAt, updatedAt) VALUES ('dr2', NULL, 'nope', 1, 'dr2', 0, 1, 1)")
            }.isFailure,
        )
        // CASCADE: cross-refs go with their entry / draft.
        db.execSQL("DELETE FROM entries WHERE id = 'e1'")
        db.execSQL("DELETE FROM drafts WHERE id = 'd1'")
        db.query("SELECT (SELECT COUNT(*) FROM entry_image_cross_ref), (SELECT COUNT(*) FROM draft_image_cross_ref)").use { c ->
            c.moveToFirst()
            assertEquals(0, c.getInt(0))
            assertEquals(0, c.getInt(1))
        }
        // Still held by the drawing until it goes.
        assertTrue(runCatching { db.execSQL("DELETE FROM image_refs WHERE id = 'i1'") }.isFailure)
        db.execSQL("DELETE FROM drawings WHERE id = 'dr1'")
        db.execSQL("DELETE FROM image_refs WHERE id IN ('i1', 'r1')")
        db.close()
        appContext.deleteDatabase(name)
    }

    /** 5 -> 6 adds letters (#160): rows are kept, none becomes a letter, and the index still works. */
    @Test fun migrate5To6KeepsDataAndAddsLetters() {
        appContext.deleteDatabase(name)
        helper.createDatabase(name, 5).apply {
            execSQL(
                "INSERT INTO entries (id, title, body, bodyPlain, coverImageId, defaultCoverKey, accentColor, " +
                    "experiencedOn, createdAt, updatedAt, pinned, pinnedAt) " +
                    "VALUES ('e1', 'Lighthouse', 'b', 'tower', NULL, 'dusk', 7, 20000, 1000, 1001, 1, 1002)",
            )
            execSQL("INSERT INTO drafts (id, entryId, title, body, experiencedOn, createdAt, updatedAt, coverImageId, coverAccentColor) VALUES ('d1', 'e1', NULL, 'draft', 20001, 2000, 2001, NULL, 3)")
            close()
        }
        val db = helper.runMigrationsAndValidate(name, 6, true, Migrations.MIGRATION_5_6)
        db.query("SELECT title, defaultCoverKey, pinnedAt, opensOn, letterReadAt FROM entries").use { c ->
            assertEquals(1, c.count)
            c.moveToFirst()
            assertEquals("Lighthouse", c.getString(0))
            assertEquals("dusk", c.getString(1))
            assertEquals(1002L, c.getLong(2))
            assertTrue(c.isNull(3) && c.isNull(4))
        }
        db.query("SELECT body, coverAccentColor, opensOn FROM drafts").use { c ->
            c.moveToFirst()
            assertEquals("draft", c.getString(0))
            assertEquals(3, c.getInt(1))
            assertTrue(c.isNull(2))
        }
        db.execSQL("UPDATE entries SET opensOn = 30000 WHERE id = 'e1'")
        db.query("SELECT COUNT(*) FROM entries_fts WHERE entries_fts MATCH 'tower'").use { c ->
            c.moveToFirst()
            assertEquals(1, c.getInt(0))
        }
        db.close()
        appContext.deleteDatabase(name)
    }

    /**
     * 6 -> 7 adds the Details row (#166–#176): rows and draft cross-refs are kept, the new columns
     * are empty, the index finds old text and the new column, the draft link is SET NULL with its
     * entry, and the Comfort pile is made first in order.
     */
    @Test fun migrate6To7KeepsDataAndAddsDetails() {
        appContext.deleteDatabase(name)
        helper.createDatabase(name, 6).apply {
            execSQL("INSERT INTO image_refs (id, source, width, height, mimeType, byteSize, createdAt) VALUES ('i1', 'DEVICE', 10, 20, 'image/jpeg', 5, 1000)")
            execSQL("INSERT INTO audio_refs (id, mimeType, byteSize, durationMs, waveform, source, createdAt) VALUES ('a1', 'audio/mp4', 10, 5000, X'00FF', 'RECORDED', 3000)")
            execSQL(
                "INSERT INTO entries (id, title, body, bodyPlain, coverImageId, defaultCoverKey, accentColor, experiencedOn, createdAt, updatedAt, pinned, pinnedAt, opensOn, letterReadAt) " +
                    "VALUES ('e1', 'Lighthouse', 'b', 'tower', 'i1', 'dusk', 7, 20000, 1000, 1001, 1, 1002, NULL, NULL), " +
                    "('e2', 'Other', 'c', 'c', NULL, 'moss', NULL, 20001, 1000, 1001, 0, NULL, 30000, NULL)",
            )
            execSQL(
                "INSERT INTO drafts (id, entryId, title, body, experiencedOn, createdAt, updatedAt, coverImageId, coverAccentColor, opensOn) " +
                    "VALUES ('d1', 'e1', 'Draft title', 'draft\n[[voice:a1]]', 20002, 2000, 2001, 'i1', 3, NULL)",
            )
            execSQL("INSERT INTO draft_audio_cross_ref (draftId, audioId) VALUES ('d1', 'a1')")
            execSQL("INSERT INTO draft_image_cross_ref (draftId, imageId) VALUES ('d1', 'i1')")
            execSQL("INSERT INTO folders (id, name, nameKey, createdAt, sortOrder) VALUES ('f1', 'Anime', 'anime', 1000, 0)")
            execSQL("INSERT INTO entry_folder_cross_ref (entryId, folderId) VALUES ('e1', 'f1')")
            close()
        }
        val db = helper.runMigrationsAndValidate(name, 7, true, Migrations.MIGRATION_6_7)
        db.query("SELECT title, coverImageId, pinnedAt, opensOn, stamps, threadId, favouriteMomentSec, favouriteMomentNote, experience, unfinished, detailsPlain FROM entries ORDER BY id").use { c ->
            assertEquals(2, c.count)
            c.moveToFirst()
            assertEquals("Lighthouse", c.getString(0))
            assertEquals("i1", c.getString(1))
            assertEquals(1002L, c.getLong(2))
            assertTrue((3..8).all { c.isNull(it) })
            assertEquals(0, c.getInt(9))
            assertTrue(c.isNull(10))
            c.moveToNext()
            assertEquals(30000L, c.getLong(3))
        }
        db.query("SELECT entryId, title, body, coverImageId, coverAccentColor, stamps, experience, unfinished, linkToEntryId, inComfortPile FROM drafts").use { c ->
            assertEquals(1, c.count)
            c.moveToFirst()
            assertEquals("e1", c.getString(0))
            assertEquals("Draft title", c.getString(1))
            assertEquals("draft\n[[voice:a1]]", c.getString(2))
            assertEquals("i1", c.getString(3))
            assertEquals(3, c.getInt(4))
            assertTrue(c.isNull(5) && c.isNull(6) && c.isNull(8))
            assertEquals(0, c.getInt(7))
            assertEquals(0, c.getInt(9))
        }
        db.query("SELECT (SELECT COUNT(*) FROM draft_audio_cross_ref), (SELECT COUNT(*) FROM draft_image_cross_ref), (SELECT COUNT(*) FROM entry_folder_cross_ref)").use { c ->
            c.moveToFirst()
            assertEquals(1, c.getInt(0))
            assertEquals(1, c.getInt(1))
            assertEquals(1, c.getInt(2))
        }
        db.query("SELECT name, nameKey, builtIn FROM folders ORDER BY (builtIn IS NULL), sortOrder").use { c ->
            assertEquals(2, c.count)
            c.moveToFirst()
            assertEquals("Comfort pile", c.getString(0))
            assertEquals("comfort pile", c.getString(1))
            assertEquals("COMFORT", c.getString(2))
            c.moveToNext()
            assertEquals("Anime", c.getString(0))
            assertTrue(c.isNull(2))
        }
        // The rebuilt index has the old text and the new column. Its sync triggers are made by Room
        // when the app opens the database (onPostMigrate), so version1To7OpensThroughRoom checks those.
        fun matches(q: String) = db.query("SELECT COUNT(*) FROM entries_fts WHERE entries_fts MATCH '$q'").use { c -> c.moveToFirst(); c.getInt(0) }
        assertEquals(1, matches("tower"))
        db.query("SELECT detailsPlain FROM entries_fts").use { c -> assertEquals(2, c.count) }
        // Only one built-in Comfort pile can exist; a second "comfort pile" name is refused too.
        assertTrue(runCatching { db.execSQL("INSERT INTO folders (id, name, nameKey, createdAt, sortOrder, builtIn) VALUES ('x', 'X', 'x', 1, 1, 'COMFORT')") }.isFailure)
        assertTrue(runCatching { db.execSQL("INSERT INTO folders (id, name, nameKey, createdAt, sortOrder) VALUES ('y', 'Comfort Pile', 'comfort pile', 1, 1)") }.isFailure)
        // A draft's link is cleared, not cascaded, when its entry goes.
        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL("UPDATE drafts SET linkToEntryId = 'e2' WHERE id = 'd1'")
        db.execSQL("DELETE FROM entries WHERE id = 'e2'")
        db.query("SELECT COUNT(*), linkToEntryId FROM drafts").use { c ->
            c.moveToFirst()
            assertEquals(1, c.getInt(0))
            assertTrue(c.isNull(1))
        }
        db.close()
        appContext.deleteDatabase(name)
    }

    /** 6 -> 7 adopts a user folder already called "comfort Pile" (any case) with its entries: no second one. */
    @Test fun migrate6To7AdoptsAnExistingComfortPileFolder() {
        appContext.deleteDatabase(name)
        helper.createDatabase(name, 6).apply {
            execSQL(
                "INSERT INTO entries (id, title, body, bodyPlain, coverImageId, defaultCoverKey, accentColor, experiencedOn, createdAt, updatedAt, pinned, pinnedAt) " +
                    "VALUES ('e1', 'Perfect Days', 'b', 'b', NULL, 'dusk', NULL, 20000, 1000, 1001, 0, NULL)",
            )
            execSQL("INSERT INTO folders (id, name, nameKey, createdAt, sortOrder) VALUES ('f0', 'Books', 'books', 1000, 0), ('mine', 'comfort Pile', 'comfort pile', 1000, 1)")
            execSQL("INSERT INTO entry_folder_cross_ref (entryId, folderId) VALUES ('e1', 'mine')")
            close()
        }
        val db = helper.runMigrationsAndValidate(name, 7, true, Migrations.MIGRATION_6_7)
        db.query("SELECT id, name, builtIn FROM folders WHERE nameKey = 'comfort pile' OR builtIn IS NOT NULL").use { c ->
            assertEquals(1, c.count)
            c.moveToFirst()
            assertEquals("mine", c.getString(0))
            assertEquals("Comfort pile", c.getString(1))
            assertEquals("COMFORT", c.getString(2))
        }
        db.query("SELECT (SELECT COUNT(*) FROM folders), (SELECT COUNT(*) FROM entry_folder_cross_ref WHERE folderId = 'mine')").use { c ->
            c.moveToFirst()
            assertEquals(2, c.getInt(0))
            assertEquals(1, c.getInt(1))
        }
        // Running it again (every open does) changes nothing.
        ComfortPile.ensure(db)
        db.query("SELECT COUNT(*) FROM folders").use { c -> c.moveToFirst(); assertEquals(2, c.getInt(0)) }
        db.close()
        appContext.deleteDatabase(name)
    }

    /**
     * 7 -> 8, the first migration on released installs (1.0.0, #212): it only adds. Every column of
     * every existing entry, draft, folder and cross-ref is byte-for-byte what it was, nothing is in
     * a diary, the four built-ins exist once, and deleting a diary clears its entries' `diaryId`.
     */
    @Test fun migrate7To8OnlyAddsDiaries() {
        appContext.deleteDatabase(name)
        val tables = listOf("entries", "drafts", "folders", "entry_folder_cross_ref", "entry_audio_cross_ref", "image_refs", "audio_refs")
        fun dump(db: androidx.sqlite.db.SupportSQLiteDatabase, table: String, skip: Set<String> = emptySet()): List<List<String?>> =
            db.query("SELECT * FROM $table ORDER BY rowid").use { c ->
                val cols = c.columnNames.indices.filter { c.getColumnName(it) !in skip }
                buildList { while (c.moveToNext()) add(cols.map { i -> c.getColumnName(i) + "=" + (if (c.getType(i) == android.database.Cursor.FIELD_TYPE_BLOB) c.getBlob(i).toList().toString() else c.getString(i)) }) }
            }

        lateinit var old: Map<String, List<List<String?>>>
        helper.createDatabase(name, 7).apply {
            execSQL("INSERT INTO image_refs (id, source, width, height, mimeType, byteSize, createdAt) VALUES ('i1', 'DEVICE', 10, 20, 'image/jpeg', 5, 1000)")
            execSQL("INSERT INTO audio_refs (id, mimeType, byteSize, durationMs, waveform, source, createdAt) VALUES ('a1', 'audio/mp4', 10, 5000, X'00FF', 'RECORDED', 3000)")
            execSQL(
                "INSERT INTO entries (id, title, body, bodyPlain, coverImageId, defaultCoverKey, accentColor, experiencedOn, createdAt, updatedAt, " +
                    "pinned, pinnedAt, opensOn, letterReadAt, stamps, threadId, favouriteMomentSec, favouriteMomentNote, experience, unfinished, detailsPlain) " +
                    "VALUES ('e1', 'Lighthouse', 'b\n[[voice:a1]]', 'tower', 'i1', 'dusk', 7, 20000, 1000, 1001, 1, 1002, NULL, NULL, 's1:f:CRIED', 't1', 4360, 'the bell', 'AGAIN', 1, 'Cried\nthe bell'), " +
                    "('e2', 'Other', 'c', 'c', NULL, 'moss', NULL, 20001, 1000, 1001, 0, NULL, 30000, 2000, NULL, 't1', NULL, NULL, 'FIRST', 0, NULL)",
            )
            execSQL("INSERT INTO entries_fts(entries_fts) VALUES ('rebuild')")
            execSQL("INSERT INTO entry_audio_cross_ref (entryId, audioId) VALUES ('e1', 'a1')")
            execSQL(
                "INSERT INTO drafts (id, entryId, title, body, experiencedOn, createdAt, updatedAt, coverImageId, coverAccentColor, opensOn, stamps, " +
                    "favouriteMomentSec, favouriteMomentNote, experience, unfinished, linkToEntryId, inComfortPile) " +
                    "VALUES ('d1', 'e1', 'Draft', 'draft', 20002, 2000, 2001, 'i1', 3, NULL, 's1:c:harbour', 60, 'n', 'AGAIN', 1, NULL, 0), " +
                    "('d2', NULL, NULL, 'new', 20003, 2000, 2001, NULL, NULL, 40000, NULL, NULL, NULL, NULL, 0, 'e2', 1)",
            )
            execSQL("INSERT INTO folders (id, name, nameKey, createdAt, sortOrder, builtIn) VALUES ('f0', 'Comfort pile', 'comfort pile', 1, -1, 'COMFORT'), ('f1', 'Movies', 'movies', 1000, 0, NULL)")
            execSQL("INSERT INTO entry_folder_cross_ref (entryId, folderId) VALUES ('e1', 'f1'), ('e2', 'f0')")
            old = tables.associateWith { dump(this, it) }
            close()
        }
        val db = helper.runMigrationsAndValidate(name, 8, true, Migrations.MIGRATION_7_8)
        tables.forEach { t -> assertEquals("table $t unchanged", old.getValue(t), dump(db, t, skip = setOf("diaryId"))) }
        db.query("SELECT COUNT(*) FROM entries WHERE diaryId IS NOT NULL").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
        db.query("SELECT COUNT(*) FROM drafts WHERE diaryId IS NOT NULL").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
        fun builtIns() = db.query("SELECT builtIn, name, nameKey, hidden, sortOrder FROM diaries ORDER BY sortOrder").use { c ->
            buildList { while (c.moveToNext()) add("${c.getString(0)}|${c.getString(1)}|${c.getString(2)}|${c.getInt(3)}|${c.getInt(4)}") }
        }
        val expected = listOf("ANIME_MANGA|Anime & Manga|anime & manga|0|0", "MOVIES|Movies|movies|0|1", "TV|TV|tv|0|2", "BOOKS|Books|books|0|3")
        assertEquals(expected, builtIns())
        // Every open runs it again: nothing changes.
        Diaries.ensure(db)
        assertEquals(expected, builtIns())
        fun matches(q: String) = db.query("SELECT COUNT(*) FROM entries_fts WHERE entries_fts MATCH '$q'").use { c -> c.moveToFirst(); c.getInt(0) }
        assertEquals(1, matches("tower"))
        assertEquals(1, matches("bell"))
        // A user diary deleted: its entry and draft leave it, nothing else happens.
        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL("INSERT INTO diaries (id, name, nameKey, builtIn, hidden, sortOrder, createdAt) VALUES ('x', 'Games', 'games', NULL, 0, 4, 1)")
        db.execSQL("UPDATE entries SET diaryId = 'x' WHERE id = 'e1'")
        db.execSQL("UPDATE drafts SET diaryId = 'x' WHERE id = 'd1'")
        db.execSQL("DELETE FROM diaries WHERE id = 'x'")
        db.query("SELECT (SELECT COUNT(*) FROM entries), (SELECT COUNT(*) FROM drafts), (SELECT COUNT(*) FROM entries WHERE diaryId IS NOT NULL), (SELECT COUNT(*) FROM drafts WHERE diaryId IS NOT NULL)").use { c ->
            c.moveToFirst()
            assertEquals(listOf(2, 2, 0, 0), (0..3).map { c.getInt(it) })
        }
        db.close()
        appContext.deleteDatabase(name)
    }

    /** 7 -> 8 through Room, as the update from 1.0.0 does it: entries, search and the draft survive. */
    @Test fun version7To8OpensThroughRoom() = runTest {
        appContext.deleteDatabase(name)
        helper.createDatabase(name, 7).apply {
            execSQL(
                "INSERT INTO entries (id, title, body, bodyPlain, coverImageId, defaultCoverKey, accentColor, experiencedOn, createdAt, updatedAt, pinned, pinnedAt, unfinished) " +
                    "VALUES ('e1', 'Frieren', 'b', 'the bell tower', NULL, 'dusk', NULL, 20000, 1000, 1000, 0, NULL, 0)",
            )
            execSQL("INSERT INTO entries_fts(entries_fts) VALUES ('rebuild')")
            execSQL("INSERT INTO drafts (id, entryId, title, body, experiencedOn, createdAt, updatedAt, unfinished, inComfortPile) VALUES ('d1', NULL, NULL, 'half', 20003, 1, 2, 0, 0)")
            close()
        }
        val db = CommunisDatabase.build(appContext, encryptedFactory(), name)
        assertEquals(listOf("e1"), db.entryDao().observeAllByCreatedAt(java.time.LocalDate.of(2026, 12, 12)).first().map { it.id })
        assertEquals("half", db.draftDao().getById("d1")?.body)
        val sql = db.openHelper.writableDatabase
        sql.query("SELECT COUNT(*) FROM entries_fts WHERE entries_fts MATCH 'tower'").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
        sql.query("SELECT COUNT(*) FROM diaries").use { c -> c.moveToFirst(); assertEquals(4, c.getInt(0)) }
        db.close()
        appContext.deleteDatabase(name)
    }

    /** B6 (#237): the opener's hook copies the old file before Room migrates it, so the copy is still version 7. */
    @Test fun anUpdateCopiesTheOldDatabaseBeforeRoomMigratesIt() = runTest {
        appContext.deleteDatabase(name)
        helper.createDatabase(name, 7).close()
        val root = java.io.File(appContext.cacheDir, "pre-update-test").apply { deleteRecursively() }
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
        val prefs = io.github.akileshd.communis.feature.backup.auto.data.AutoBackupPreferences(
            androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(scope = scope) { java.io.File(root, "prefs.preferences_pb") },
        )
        val hooks = io.github.akileshd.communis.feature.backup.auto.data.PreUpdateCopy(
            appContext.getDatabasePath(name), java.io.File(root, "pre-update"), { 10000L }, 10100L, prefs,
            java.time.Clock.systemUTC(), java.time.ZoneOffset.UTC,
        )
        val db = CommunisDatabase.build(appContext, encryptedFactory(), name)
        assertEquals(DatabaseOpenResult.Ready, DatabaseOpener(db, kotlinx.coroutines.Dispatchers.IO, hooks).open())
        assertEquals(CommunisDatabase.VERSION, db.openHelper.writableDatabase.version)
        db.close()
        val copy = java.io.File(root, "pre-update/10000/$name")
        assertTrue(copy.exists())
        val old = encryptedFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(appContext).name(copy.absolutePath)
                .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(7) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                }).build(),
        )
        assertEquals(7, old.readableDatabase.version)
        old.close()
        assertTrue("the first clean start makes the next automatic backup due", prefs.current().updateRunPending)
        scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        root.deleteRecursively()
        appContext.deleteDatabase(name)
    }
}
