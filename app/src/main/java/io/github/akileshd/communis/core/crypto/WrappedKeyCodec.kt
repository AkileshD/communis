package io.github.akileshd.communis.core.crypto

/**
 * On-disk format of the wrapped DB key. Strict: anything unexpected is rejected.
 *
 * ```
 * magic "CMK" | version u8 (=1) | ivLen u8 (=12) | iv | ciphertext (= 32-byte key + 16-byte GCM tag)
 * ```
 */
object WrappedKeyCodec {
    private val MAGIC = byteArrayOf('C'.code.toByte(), 'M'.code.toByte(), 'K'.code.toByte())
    private const val VERSION: Byte = 1
    const val IV_BYTES = 12
    const val KEY_BYTES = 32
    private const val TAG_BYTES = 16
    private const val CIPHERTEXT_BYTES = KEY_BYTES + TAG_BYTES
    private const val HEADER_BYTES = 3 + 1 + 1
    const val ENCODED_BYTES = HEADER_BYTES + IV_BYTES + CIPHERTEXT_BYTES

    fun encode(key: WrappedKey): ByteArray {
        require(key.iv.size == IV_BYTES) { "unexpected IV length" }
        require(key.ciphertext.size == CIPHERTEXT_BYTES) { "unexpected ciphertext length" }
        return MAGIC + byteArrayOf(VERSION, IV_BYTES.toByte()) + key.iv + key.ciphertext
    }

    /** Returns null if [bytes] is not a well-formed version-1 wrapped key. */
    fun decode(bytes: ByteArray): WrappedKey? {
        if (bytes.size != ENCODED_BYTES) return null
        if (!bytes.copyOfRange(0, 3).contentEquals(MAGIC)) return null
        if (bytes[3] != VERSION || bytes[4].toInt() != IV_BYTES) return null
        val iv = bytes.copyOfRange(HEADER_BYTES, HEADER_BYTES + IV_BYTES)
        val ciphertext = bytes.copyOfRange(HEADER_BYTES + IV_BYTES, ENCODED_BYTES)
        return WrappedKey(iv, ciphertext)
    }
}
