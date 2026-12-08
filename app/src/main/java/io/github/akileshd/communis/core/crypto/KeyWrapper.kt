package io.github.akileshd.communis.core.crypto

/** Ciphertext of a wrapped secret plus the GCM nonce used to produce it. */
class WrappedKey(val iv: ByteArray, val ciphertext: ByteArray)

/** Encrypts small secrets under a key that never leaves secure hardware. */
interface KeyWrapper {
    /** @throws KeyWrapException */
    fun wrap(plain: ByteArray): WrappedKey

    /** @throws KeyWrapException */
    fun unwrap(wrapped: WrappedKey): ByteArray
}

sealed class KeyWrapException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    /** The wrapping key does not exist (e.g. app data was partly restored or the Keystore was reset). */
    class KeyMissing : KeyWrapException("wrapping key missing")

    /** The wrapping key exists but can no longer be used (e.g. permanently invalidated). */
    class KeyInvalidated(cause: Throwable) : KeyWrapException("wrapping key invalidated", cause)

    /** Authentication failed or the cipher reported an error. */
    class CipherFailure(cause: Throwable) : KeyWrapException("cipher failure", cause)
}
