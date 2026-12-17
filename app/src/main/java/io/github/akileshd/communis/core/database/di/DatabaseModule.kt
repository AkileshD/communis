package io.github.akileshd.communis.core.database.di

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.akileshd.communis.core.crypto.DatabaseKeyManager
import io.github.akileshd.communis.core.crypto.KeystoreKeyWrapper
import io.github.akileshd.communis.core.database.CommunisDatabase
import io.github.akileshd.communis.core.database.EncryptedOpenHelperFactory
import io.github.akileshd.communis.core.database.repository.RoomAudioRepository
import io.github.akileshd.communis.core.database.repository.RoomDraftRepository
import io.github.akileshd.communis.core.database.repository.RoomEntryRepository
import io.github.akileshd.communis.core.database.repository.RoomFolderRepository
import io.github.akileshd.communis.core.database.repository.RoomImageRefRepository
import io.github.akileshd.communis.domain.repository.AudioRepository
import io.github.akileshd.communis.core.database.repository.RoomDrawingRepository
import io.github.akileshd.communis.domain.repository.DrawingRepository
import io.github.akileshd.communis.domain.repository.DraftRepository
import io.github.akileshd.communis.domain.repository.EntryRepository
import io.github.akileshd.communis.domain.repository.FolderRepository
import io.github.akileshd.communis.domain.repository.ImageRefRepository
import java.io.File
import java.security.SecureRandom
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    private const val KEYSTORE_ALIAS = "communis_db_kek"
    const val KEY_FILE = "communis_db.key"

    @Provides
    @Singleton
    fun provideDatabaseKeyManager(@ApplicationContext context: Context): DatabaseKeyManager =
        DatabaseKeyManager(
            keyFile = File(context.noBackupFilesDir, KEY_FILE),
            databaseFile = context.getDatabasePath(CommunisDatabase.NAME),
            wrapper = KeystoreKeyWrapper(KEYSTORE_ALIAS),
            random = SecureRandom(),
        )

    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context,
        keyManager: DatabaseKeyManager,
    ): CommunisDatabase = CommunisDatabase.build(context, EncryptedOpenHelperFactory(keyManager::getOrCreateKey))
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    abstract fun bindEntryRepository(impl: RoomEntryRepository): EntryRepository

    @Binds
    abstract fun bindFolderRepository(impl: RoomFolderRepository): FolderRepository

    @Binds
    abstract fun bindImageRefRepository(impl: RoomImageRefRepository): ImageRefRepository

    @Binds
    abstract fun bindDraftRepository(impl: RoomDraftRepository): DraftRepository

    @Binds
    abstract fun bindDrawingRepository(impl: RoomDrawingRepository): DrawingRepository

    @Binds
    abstract fun bindDiaryRepository(impl: io.github.akileshd.communis.core.database.repository.RoomDiaryRepository): io.github.akileshd.communis.domain.repository.DiaryRepository

    @Binds
    abstract fun bindAudioRepository(impl: RoomAudioRepository): AudioRepository
}
