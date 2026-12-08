package io.github.akileshd.communis.core.storage

import io.github.akileshd.communis.core.crypto.DatabaseKeyException
import io.github.akileshd.communis.core.database.DatabaseOpenResult
import io.github.akileshd.communis.core.database.DatabaseOpener
import io.github.akileshd.communis.core.designsystem.cover.CoverPalettes
import io.github.akileshd.communis.domain.model.DefaultCoverKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultCoverKeysTest {
    @Test fun deterministicAndSpread() {
        val ids = (0 until 400).map { "00000000-0000-4000-8000-%012d".format(it) }
        ids.forEach { assertEquals(DefaultCoverKeys.forId(it), DefaultCoverKeys.forId(it)) }
        assertEquals("every palette gets used", DefaultCoverKeys.ALL.toSet(), ids.map(DefaultCoverKeys::forId).toSet())
    }

    @Test fun unknownKeyFallsBackToIdPick() {
        assertEquals(DefaultCoverKeys.forId("abc"), DefaultCoverKeys.resolve("retired-key", "abc"))
        assertEquals("moss", DefaultCoverKeys.resolve("moss", "abc"))
    }

    @Test fun everyKeyHasAPalette() {
        DefaultCoverKeys.ALL.forEach { assertEquals(it, CoverPalettes.forEntry(it, "x").key) }
    }
}

class DatabaseOpenerClassifyTest {
    @Test fun keyExceptionsAnywhereInTheChainMeanKeyLost() {
        val wrapped = IllegalStateException("room", RuntimeException(DatabaseKeyException.KeyFileMissing()))
        assertEquals(DatabaseOpenResult.KeyLost, DatabaseOpener.classify(wrapped))
    }

    @Test fun notADatabaseMeansKeyLost() {
        assertEquals(DatabaseOpenResult.KeyLost, DatabaseOpener.classify(RuntimeException("file is not a database (code 26)")))
    }

    @Test fun anythingElseIsRetryable() {
        assertTrue(DatabaseOpener.classify(RuntimeException("disk I/O error")) is DatabaseOpenResult.Failed)
    }
}
