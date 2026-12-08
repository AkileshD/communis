package io.github.akileshd.communis.core.crypto

import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** JVM stand-in for the Keystore wrapper: same AES-256-GCM, key held in memory. */
class SoftwareKeyWrapper : KeyWrapper {
    var key: SecretKey? = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    var wrapCalls = 0

    override fun wrap(plain: ByteArray): WrappedKey {
        wrapCalls++
        val k = key ?: throw KeyWrapException.KeyMissing()
        val iv = ByteArray(12).also(SecureRandom()::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, k, GCMParameterSpec(128, iv))
        return WrappedKey(iv, cipher.doFinal(plain))
    }

    override fun unwrap(wrapped: WrappedKey): ByteArray {
        val k = key ?: throw KeyWrapException.KeyMissing()
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, wrapped.iv))
            cipher.doFinal(wrapped.ciphertext)
        } catch (e: GeneralSecurityException) {
            throw KeyWrapException.CipherFailure(e)
        }
    }
}
