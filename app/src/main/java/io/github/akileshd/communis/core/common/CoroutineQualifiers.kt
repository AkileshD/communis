package io.github.akileshd.communis.core.common

import javax.inject.Qualifier

/** Dispatcher for blocking IO (disk, Keystore). Injected so tests can swap it. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

/** Process-wide scope for work that must outlive a screen (e.g. DataStore). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope
