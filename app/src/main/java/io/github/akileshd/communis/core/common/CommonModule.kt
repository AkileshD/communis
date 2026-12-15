package io.github.akileshd.communis.core.common

import android.os.Process
import android.os.SystemClock
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import java.time.ZoneId
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

@Module
@InstallIn(SingletonComponent::class)
object CommonModule {
    @Provides
    @IoDispatcher
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(@IoDispatcher io: CoroutineDispatcher): CoroutineScope =
        CoroutineScope(SupervisorJob() + io)

    @Provides
    fun provideClock(): Clock = Clock.systemUTC()

    /** The user's time zone, for local dates such as "experienced on". */
    @Provides
    fun provideZone(): ZoneId = ZoneId.systemDefault()

    /** For choices that should surprise (Shuffle a memory), never for keys or ids. */
    @Provides
    fun provideRandom(): kotlin.random.Random = kotlin.random.Random.Default

    @Provides
    fun provideIdGenerator(): IdGenerator = UuidIdGenerator()

    /** For time away from the app (the lock, DECISIONS.md #184): immune to clock changes. */
    @Provides
    fun provideElapsedRealtime(): ElapsedRealtime = ElapsedRealtime { SystemClock.elapsedRealtime() }

    /** Process start on the wall clock: now minus the time since the process started. */
    @Provides
    fun provideProcessStart(clock: Clock): ProcessStart = ProcessStart {
        val sinceStart = SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()
        clock.instant().minusMillis(sinceStart)
    }
}
