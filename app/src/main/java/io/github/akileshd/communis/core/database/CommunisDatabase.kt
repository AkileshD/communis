package io.github.akileshd.communis.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteOpenHelper
import io.github.akileshd.communis.core.database.dao.AudioDao
import io.github.akileshd.communis.core.database.dao.BackupDao
import io.github.akileshd.communis.core.database.dao.DraftDao
import io.github.akileshd.communis.core.database.dao.EntryDao
import io.github.akileshd.communis.core.database.dao.FolderDao
import io.github.akileshd.communis.core.database.dao.ImageRefDao
import io.github.akileshd.communis.core.database.entity.AudioRefEntity
import io.github.akileshd.communis.core.database.entity.DraftAudioCrossRef
import io.github.akileshd.communis.core.database.entity.DraftImageCrossRef
import io.github.akileshd.communis.core.database.entity.DrawingEntity
import io.github.akileshd.communis.core.database.entity.DiaryEntity
import io.github.akileshd.communis.core.database.dao.DiaryDao
import io.github.akileshd.communis.core.database.entity.EntryImageCrossRef
import io.github.akileshd.communis.core.database.dao.DrawingDao
import io.github.akileshd.communis.core.database.entity.DraftEntity
import io.github.akileshd.communis.core.database.entity.EntryAudioCrossRef
import io.github.akileshd.communis.core.database.entity.VoiceMarkerEntity
import io.github.akileshd.communis.core.database.entity.EntryEntity
import io.github.akileshd.communis.core.database.entity.EntryFolderCrossRef
import io.github.akileshd.communis.core.database.entity.EntryFtsEntity
import io.github.akileshd.communis.core.database.entity.FolderEntity
import io.github.akileshd.communis.core.database.entity.ImageRefEntity

/**
 * Schema changes: bump [version], add a Migration to [Migrations.ALL] and a test in
 * MigrationTest. Schemas are exported to app/schemas/ and committed. Never destructive.
 */
@Database(
    entities = [
        EntryEntity::class,
        EntryFtsEntity::class,
        FolderEntity::class,
        EntryFolderCrossRef::class,
        ImageRefEntity::class,
        DraftEntity::class,
        AudioRefEntity::class,
        VoiceMarkerEntity::class,
        EntryAudioCrossRef::class,
        DraftAudioCrossRef::class,
        EntryImageCrossRef::class,
        DraftImageCrossRef::class,
        DrawingEntity::class,
        DiaryEntity::class,
    ],
    version = CommunisDatabase.VERSION,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class CommunisDatabase : RoomDatabase() {
    abstract fun entryDao(): EntryDao
    abstract fun folderDao(): FolderDao
    abstract fun imageRefDao(): ImageRefDao
    abstract fun draftDao(): DraftDao
    abstract fun audioDao(): AudioDao
    abstract fun drawingDao(): DrawingDao
    abstract fun diaryDao(): DiaryDao

    abstract fun backupDao(): BackupDao

    companion object {
        const val VERSION = 8
        const val NAME = "communis.db"

        /** [openHelperFactory] must be the encrypted factory in production. */
        fun build(
            context: Context,
            openHelperFactory: SupportSQLiteOpenHelper.Factory,
            name: String = NAME,
        ): CommunisDatabase =
            Room.databaseBuilder(context, CommunisDatabase::class.java, name)
                .openHelperFactory(openHelperFactory)
                .addMigrations(*Migrations.ALL)
                .addCallback(ComfortPile.callback)
                .addCallback(Diaries.callback)
                .build()
    }
}
