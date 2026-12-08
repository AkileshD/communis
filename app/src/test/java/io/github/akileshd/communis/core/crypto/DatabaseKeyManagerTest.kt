package io.github.akileshd.communis.core.crypto

import java.io.File
import java.security.SecureRandom
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DatabaseKeyManagerTest {
    @get:Rule val tmp = TemporaryFolder()

    private lateinit var keyFile: File
    private lateinit var dbFile: File
    private val wrapper = SoftwareKeyWrapper()

    @Before fun setUp() {
        keyFile = File(tmp.root, "keys/db.key")
        dbFile = File(tmp.root, "databases/communis.db")
    }

    private fun manager() = DatabaseKeyManager(keyFile, dbFile, wrapper, SecureRandom())

    @Test fun firstRunCreatesKeyAndFile() {
        val key = manager().getOrCreateKey()
        assertEquals(32, key.size)
        assertFalse("key must not be all zero", key.all { it == 0.toByte() })
        assertTrue(keyFile.exists())
        assertEquals(1, wrapper.wrapCalls)
    }

    @Test fun keyFileNeverContainsPlainKey() {
        val key = manager().getOrCreateKey()
        val bytes = keyFile.readBytes()
        assertFalse(bytes.toList().windowed(32).any { it.toByteArray().contentEquals(key) })
    }

    @Test fun laterRunsReturnSameKey() {
        val first = manager().getOrCreateKey()
        val second = manager().getOrCreateKey()
        assertArrayEquals(first, second)
        assertEquals(1, wrapper.wrapCalls)
    }

    @Test fun twoInstallsGetDifferentKeys() {
        val a = manager().getOrCreateKey()
        keyFile.delete()
        val b = manager().getOrCreateKey()
        assertFalse(a.contentEquals(b))
    }

    @Test(expected = DatabaseKeyException.KeyFileMissing::class)
    fun databaseWithoutKeyFileFails() {
        dbFile.parentFile?.mkdirs()
        dbFile.writeBytes(byteArrayOf(1, 2, 3))
        manager().getOrCreateKey()
    }

    @Test fun databaseWithoutKeyFileIsNotTouched() {
        dbFile.parentFile?.mkdirs()
        dbFile.writeBytes(byteArrayOf(1, 2, 3))
        runCatching { manager().getOrCreateKey() }
        assertArrayEquals(byteArrayOf(1, 2, 3), dbFile.readBytes())
        assertFalse(keyFile.exists())
    }

    @Test(expected = DatabaseKeyException.KeyFileUnreadable::class)
    fun corruptKeyFileFails() {
        manager().getOrCreateKey()
        keyFile.writeBytes(ByteArray(10))
        manager().getOrCreateKey()
    }

    @Test fun tamperedCiphertextFailsAndKeepsFile() {
        manager().getOrCreateKey()
        val bytes = keyFile.readBytes().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte() }
        keyFile.writeBytes(bytes)
        val error = runCatching { manager().getOrCreateKey() }.exceptionOrNull()
        assertTrue(error is DatabaseKeyException.KeyUnavailable)
        assertArrayEquals(bytes, keyFile.readBytes())
    }

    @Test fun lostWrappingKeyFails() {
        manager().getOrCreateKey()
        wrapper.key = null
        val error = runCatching { manager().getOrCreateKey() }.exceptionOrNull()
        assertTrue(error is DatabaseKeyException.KeyUnavailable)
        assertTrue(error?.cause is KeyWrapException.KeyMissing)
    }

    @Test fun wrapFailureLeavesNoKeyFile() {
        wrapper.key = null
        val error = runCatching { manager().getOrCreateKey() }.exceptionOrNull()
        assertTrue(error is DatabaseKeyException.KeyUnavailable)
        assertFalse(keyFile.exists())
    }
}
