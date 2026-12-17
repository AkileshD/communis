package io.github.akileshd.communis.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Every schema change gets a hand-written, tested migration here (CLAUDE.md §8). No destructive
 * fallback is configured, so a missing migration fails loudly instead of wiping user data.
 */
object Migrations {
    /** v2 adds the `drafts` table (DECISIONS.md #61). SQL copied from the exported 2.json. */
    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `drafts` (`id` TEXT NOT NULL, `entryId` TEXT, `title` TEXT, " +
                    "`body` TEXT NOT NULL, `experiencedOn` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, " +
                    "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`entryId`) " +
                    "REFERENCES `entries`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_drafts_entryId` ON `drafts` (`entryId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_drafts_updatedAt` ON `drafts` (`updatedAt`)")
        }
    }

    /**
     * v3 lets a draft hold a cover (DECISIONS.md #111): `coverImageId` (FK to image_refs, SET NULL,
     * indexed) and `coverAccentColor`. SQLite can't add a foreign key to an existing table, so the
     * table is rebuilt and every row copied. SQL copied from the exported 3.json.
     */
    val MIGRATION_2_3: Migration = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `drafts_new` (`id` TEXT NOT NULL, `entryId` TEXT, `title` TEXT, " +
                    "`body` TEXT NOT NULL, `experiencedOn` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, " +
                    "`updatedAt` INTEGER NOT NULL, `coverImageId` TEXT, `coverAccentColor` INTEGER, PRIMARY KEY(`id`), " +
                    "FOREIGN KEY(`entryId`) REFERENCES `entries`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                    "FOREIGN KEY(`coverImageId`) REFERENCES `image_refs`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
            )
            db.execSQL(
                "INSERT INTO `drafts_new` (`id`, `entryId`, `title`, `body`, `experiencedOn`, `createdAt`, `updatedAt`) " +
                    "SELECT `id`, `entryId`, `title`, `body`, `experiencedOn`, `createdAt`, `updatedAt` FROM `drafts`",
            )
            db.execSQL("DROP TABLE `drafts`")
            db.execSQL("ALTER TABLE `drafts_new` RENAME TO `drafts`")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_drafts_entryId` ON `drafts` (`entryId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_drafts_updatedAt` ON `drafts` (`updatedAt`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_drafts_coverImageId` ON `drafts` (`coverImageId`)")
        }
    }

    /**
     * v4 adds voice notes (DECISIONS.md #122–#126): `audio_refs`, `voice_markers` (CASCADE with
     * their audio) and the entry/draft cross-refs (CASCADE with the entry/draft, RESTRICT on the
     * audio). New tables only: no existing row changes (no body holds a token yet). SQL copied
     * from the exported 4.json.
     */
    val MIGRATION_3_4: Migration = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `audio_refs` (`id` TEXT NOT NULL, `mimeType` TEXT NOT NULL, " +
                    "`byteSize` INTEGER NOT NULL, `durationMs` INTEGER NOT NULL, `waveform` BLOB NOT NULL, " +
                    "`source` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `voice_markers` (`id` TEXT NOT NULL, `audioId` TEXT NOT NULL, " +
                    "`positionMs` INTEGER NOT NULL, `label` TEXT, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`), " +
                    "FOREIGN KEY(`audioId`) REFERENCES `audio_refs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_voice_markers_audioId` ON `voice_markers` (`audioId`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `entry_audio_cross_ref` (`entryId` TEXT NOT NULL, `audioId` TEXT NOT NULL, " +
                    "PRIMARY KEY(`entryId`, `audioId`), " +
                    "FOREIGN KEY(`entryId`) REFERENCES `entries`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                    "FOREIGN KEY(`audioId`) REFERENCES `audio_refs`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_entry_audio_cross_ref_audioId` ON `entry_audio_cross_ref` (`audioId`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `draft_audio_cross_ref` (`draftId` TEXT NOT NULL, `audioId` TEXT NOT NULL, " +
                    "PRIMARY KEY(`draftId`, `audioId`), " +
                    "FOREIGN KEY(`draftId`) REFERENCES `drafts`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                    "FOREIGN KEY(`audioId`) REFERENCES `audio_refs`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_draft_audio_cross_ref_audioId` ON `draft_audio_cross_ref` (`audioId`)")
        }
    }

    /**
     * v5 adds inline images and drawings (DECISIONS.md #136–#142): the entry/draft image cross-refs
     * (CASCADE with the entry/draft, RESTRICT on the image) and `drawings` (RESTRICT on its render
     * and base). New tables only: no v4 body holds an image token yet, so nothing is back-filled.
     * `ImageRef.source` gains CAMERA and DRAWING, stored by name: no column change. SQL copied from
     * the exported 5.json.
     */
    val MIGRATION_4_5: Migration = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `entry_image_cross_ref` (`entryId` TEXT NOT NULL, `imageId` TEXT NOT NULL, " +
                    "PRIMARY KEY(`entryId`, `imageId`), " +
                    "FOREIGN KEY(`entryId`) REFERENCES `entries`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                    "FOREIGN KEY(`imageId`) REFERENCES `image_refs`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_entry_image_cross_ref_imageId` ON `entry_image_cross_ref` (`imageId`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `draft_image_cross_ref` (`draftId` TEXT NOT NULL, `imageId` TEXT NOT NULL, " +
                    "PRIMARY KEY(`draftId`, `imageId`), " +
                    "FOREIGN KEY(`draftId`) REFERENCES `drafts`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                    "FOREIGN KEY(`imageId`) REFERENCES `image_refs`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_draft_image_cross_ref_imageId` ON `draft_image_cross_ref` (`imageId`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `drawings` (`id` TEXT NOT NULL, `baseImageId` TEXT, `renderImageId` TEXT NOT NULL, " +
                    "`aspectRatio` REAL NOT NULL, `strokesFile` TEXT NOT NULL, `strokeCount` INTEGER NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`), " +
                    "FOREIGN KEY(`baseImageId`) REFERENCES `image_refs`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , " +
                    "FOREIGN KEY(`renderImageId`) REFERENCES `image_refs`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_drawings_baseImageId` ON `drawings` (`baseImageId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_drawings_renderImageId` ON `drawings` (`renderImageId`)")
        }
    }

    /**
     * v6 adds letters to later (DECISIONS.md #160): three nullable columns. Existing rows get NULL,
     * so no entry or draft becomes a letter.
     */
    val MIGRATION_5_6: Migration = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `entries` ADD COLUMN `opensOn` INTEGER")
            db.execSQL("ALTER TABLE `entries` ADD COLUMN `letterReadAt` INTEGER")
            db.execSQL("ALTER TABLE `drafts` ADD COLUMN `opensOn` INTEGER")
        }
    }

    /**
     * v7 adds the Details row (DECISIONS.md #166–#176). `entries` gains the marks, `threadId`
     * (indexed) and `detailsPlain`; the FTS4 table is rebuilt with `detailsPlain` as a third
     * column and refilled (Room drops and re-creates its sync triggers around every migration).
     * `drafts` gains the marks, `linkToEntryId` (FK SET NULL, so the table is rebuilt like 2→3) and
     * `inComfortPile`; its audio and image cross-refs are copied aside and back, so a cascade can
     * never drop them whatever the foreign-key setting. `folders` gains `builtIn` (unique), then
     * the Comfort pile is made or adopted. Existing rows keep their data; every new column is NULL
     * or 0. SQL copied from the exported 7.json.
     */
    val MIGRATION_6_7: Migration = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            listOf("stamps TEXT", "threadId TEXT", "favouriteMomentSec INTEGER", "favouriteMomentNote TEXT", "experience TEXT",
                "unfinished INTEGER NOT NULL DEFAULT 0", "detailsPlain TEXT").forEach { column ->
                val (name, type) = column.split(" ", limit = 2)
                db.execSQL("ALTER TABLE `entries` ADD COLUMN `$name` $type")
            }
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_entries_threadId` ON `entries` (`threadId`)")

            listOf("BEFORE_UPDATE", "BEFORE_DELETE", "AFTER_UPDATE", "AFTER_INSERT").forEach {
                db.execSQL("DROP TRIGGER IF EXISTS room_fts_content_sync_entries_fts_$it")
            }
            db.execSQL("DROP TABLE IF EXISTS `entries_fts`")
            db.execSQL(
                "CREATE VIRTUAL TABLE IF NOT EXISTS `entries_fts` USING FTS4(`title` TEXT, `bodyPlain` TEXT NOT NULL, " +
                    "`detailsPlain` TEXT, tokenize=unicode61, content=`entries`)",
            )
            db.execSQL("INSERT INTO `entries_fts`(`entries_fts`) VALUES ('rebuild')")

            db.execSQL("CREATE TEMP TABLE `keep_draft_audio` AS SELECT * FROM `draft_audio_cross_ref`")
            db.execSQL("CREATE TEMP TABLE `keep_draft_image` AS SELECT * FROM `draft_image_cross_ref`")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `drafts_new` (`id` TEXT NOT NULL, `entryId` TEXT, `title` TEXT, `body` TEXT NOT NULL, " +
                    "`experiencedOn` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `coverImageId` TEXT, " +
                    "`coverAccentColor` INTEGER, `opensOn` INTEGER, `stamps` TEXT, `favouriteMomentSec` INTEGER, `favouriteMomentNote` TEXT, " +
                    "`experience` TEXT, `unfinished` INTEGER NOT NULL DEFAULT 0, `linkToEntryId` TEXT, `inComfortPile` INTEGER NOT NULL DEFAULT 0, " +
                    "PRIMARY KEY(`id`), FOREIGN KEY(`entryId`) REFERENCES `entries`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                    "FOREIGN KEY(`coverImageId`) REFERENCES `image_refs`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , " +
                    "FOREIGN KEY(`linkToEntryId`) REFERENCES `entries`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
            )
            db.execSQL(
                "INSERT INTO `drafts_new` (`id`, `entryId`, `title`, `body`, `experiencedOn`, `createdAt`, `updatedAt`, `coverImageId`, " +
                    "`coverAccentColor`, `opensOn`) SELECT `id`, `entryId`, `title`, `body`, `experiencedOn`, `createdAt`, `updatedAt`, " +
                    "`coverImageId`, `coverAccentColor`, `opensOn` FROM `drafts`",
            )
            db.execSQL("DROP TABLE `drafts`")
            db.execSQL("ALTER TABLE `drafts_new` RENAME TO `drafts`")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_drafts_entryId` ON `drafts` (`entryId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_drafts_updatedAt` ON `drafts` (`updatedAt`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_drafts_coverImageId` ON `drafts` (`coverImageId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_drafts_linkToEntryId` ON `drafts` (`linkToEntryId`)")
            db.execSQL("INSERT OR IGNORE INTO `draft_audio_cross_ref` SELECT * FROM `keep_draft_audio`")
            db.execSQL("INSERT OR IGNORE INTO `draft_image_cross_ref` SELECT * FROM `keep_draft_image`")
            db.execSQL("DROP TABLE `keep_draft_audio`")
            db.execSQL("DROP TABLE `keep_draft_image`")

            db.execSQL("ALTER TABLE `folders` ADD COLUMN `builtIn` TEXT")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_folders_builtIn` ON `folders` (`builtIn`)")
            ComfortPile.ensure(db)
        }
    }

    /**
     * v8 adds diaries (DECISIONS.md #233), the first migration that runs on released installs
     * (1.0.0 shipped v7, #212). It only adds: the `diaries` table, then `entries.diaryId` and
     * `drafts.diaryId` with `ALTER TABLE … ADD COLUMN … REFERENCES` (allowed because the default is
     * NULL), so no table is rebuilt and no existing row is rewritten; every entry and draft starts
     * in no diary. The four built-ins go into the new, empty table, so no `nameKey` can clash.
     * SQL copied from the exported 8.json.
     */
    val MIGRATION_7_8: Migration = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `diaries` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `nameKey` TEXT NOT NULL, " +
                    "`builtIn` TEXT, `hidden` INTEGER NOT NULL DEFAULT 0, `sortOrder` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`id`))",
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_diaries_nameKey` ON `diaries` (`nameKey`)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_diaries_builtIn` ON `diaries` (`builtIn`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_diaries_sortOrder` ON `diaries` (`sortOrder`)")
            listOf("entries", "drafts").forEach { table ->
                db.execSQL(
                    "ALTER TABLE `$table` ADD COLUMN `diaryId` TEXT REFERENCES `diaries`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_${table}_diaryId` ON `$table` (`diaryId`)")
            }
            Diaries.ensure(db)
        }
    }

    val ALL: Array<Migration> = arrayOf(
        MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8,
    )
}
