package io.github.akileshd.communis.core.storage

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.akileshd.communis.core.storage.audio.AppAudioStore
import io.github.akileshd.communis.core.storage.audio.AudioStore

@Module
@InstallIn(SingletonComponent::class)
abstract class StorageModule {
    @Binds
    abstract fun bindImageStore(impl: AppImageStore): ImageStore

    @Binds
    abstract fun bindAudioStore(impl: AppAudioStore): AudioStore
}
