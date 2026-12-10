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

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3)
}
