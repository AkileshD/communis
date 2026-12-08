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

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2)
}
