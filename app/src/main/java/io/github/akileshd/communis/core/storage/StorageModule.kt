package io.github.akileshd.communis.core.storage

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.akileshd.communis.core.storage.audio.AppAudioStore
import io.github.akileshd.communis.core.storage.audio.AudioStore
import io.github.akileshd.communis.core.storage.camera.AppCameraFiles
import io.github.akileshd.communis.core.storage.camera.CameraFiles
import io.github.akileshd.communis.core.storage.drawing.AppDrawingRenderer
import io.github.akileshd.communis.core.storage.drawing.AppDrawingStore
import io.github.akileshd.communis.core.storage.drawing.DrawingRenderer
import io.github.akileshd.communis.core.storage.drawing.DrawingStore

@Module
@InstallIn(SingletonComponent::class)
abstract class StorageModule {
    @Binds
    abstract fun bindImageStore(impl: AppImageStore): ImageStore

    @Binds
    abstract fun bindAudioStore(impl: AppAudioStore): AudioStore

    @Binds
    abstract fun bindCameraFiles(impl: AppCameraFiles): CameraFiles

    @Binds
    abstract fun bindDrawingRenderer(impl: AppDrawingRenderer): DrawingRenderer

    @Binds
    abstract fun bindDrawingStore(impl: AppDrawingStore): DrawingStore
}
