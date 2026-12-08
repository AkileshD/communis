package io.github.akileshd.communis.core.crypto

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.akileshd.communis.core.database.appContext
import java.io.File
import java.security.SecureRandom
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The real Keystore path end to end: create, reload, and loss of the Keystore key. */
@RunWith(AndroidJUnit4::class)
class DatabaseKeyManagerKeystoreTest {
    private val dir = File(appContext.noBackupFilesDir, "keytest").apply { deleteRecursively() }
    private val wrapper = KeystoreKeyWrapper("communis_test_db_kek")

    private fun manager() = DatabaseKeyManager(File(dir, "db.key"), File(dir, "db"), wrapper, SecureRandom())

    @After fun tearDown() {
        wrapper.deleteKey()
        dir.deleteRecursively()
    }

    @Test fun keySurvivesReload() {
        val first = manager().getOrCreateKey()
        assertArrayEquals(first, manager().getOrCreateKey())
    }

    @Test fun lostKeystoreKeyIsReported() {
        manager().getOrCreateKey()
        wrapper.deleteKey()
        val error = runCatching { manager().getOrCreateKey() }.exceptionOrNull()
        assertTrue("got $error", error is DatabaseKeyException.KeyUnavailable)
    }
}
