package io.github.akileshd.communis.core.database

import io.github.akileshd.communis.core.common.IoDispatcher
import io.github.akileshd.communis.core.crypto.DatabaseKeyException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

/** Opens the encrypted database once at startup so the UI can show the key-loss screen (#55) instead of crashing. */
@Singleton
class DatabaseOpener @Inject constructor(
    private val db: CommunisDatabase,
    @IoDispatcher private val io: CoroutineDispatcher,
    private val hooks: OpenHooks = OpenHooks.None,
) {
    suspend fun open(): DatabaseOpenResult = withContext(io) {
        try {
            // Before Room can migrate: the copy a fixed release could migrate from (#237).
            hooks.beforeOpen()
            db.openHelper.writableDatabase
            hooks.afterCleanStart()
            DatabaseOpenResult.Ready
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // DatabaseKeyException is a checked exception; SQLCipher's are runtime ones. Both land here.
            classify(e)
        }
    }

    companion object {
        internal fun classify(e: Throwable): DatabaseOpenResult {
            val chain = generateSequence(e) { it.cause }.take(MAX_CAUSES).toList()
            val keyProblem = chain.any { it is DatabaseKeyException } ||
                // SQLITE_NOTADB: the key does not match the file (or the file is not a database).
                chain.any { it.message?.contains("not a database", ignoreCase = true) == true }
            return if (keyProblem) DatabaseOpenResult.KeyLost else DatabaseOpenResult.Failed(e)
        }

        private const val MAX_CAUSES = 16
    }
}

/** Work around the first open: the pre-update copy before it, counting clean starts after it (#237). */
interface OpenHooks {
    suspend fun beforeOpen()

    suspend fun afterCleanStart()

    object None : OpenHooks {
        override suspend fun beforeOpen() = Unit

        override suspend fun afterCleanStart() = Unit
    }
}

sealed interface DatabaseOpenResult {
    data object Ready : DatabaseOpenResult

    /** The journal exists but can't be decrypted on this phone. Only a backup can help (#55). */
    data object KeyLost : DatabaseOpenResult

    /** Anything else; may be transient, so the UI offers a retry. Nothing is ever deleted. */
    data class Failed(val cause: Throwable) : DatabaseOpenResult
}
