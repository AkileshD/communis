package io.github.akileshd.communis.feature.voice.data

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class VoiceModule {
    @Binds abstract fun bindRecorderFactory(impl: AndroidVoiceRecorderFactory): VoiceRecorderFactory

    @Binds abstract fun bindClock(impl: SystemMonotonicClock): MonotonicClock

    @Binds abstract fun bindPermission(impl: AndroidMicPermission): MicPermission

    @Binds abstract fun bindPlayback(impl: VoicePlayer): VoicePlayback
}
