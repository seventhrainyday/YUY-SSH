package com.pocketssh.data.crypto

/**
 * Authenticated-encryption abstraction. Kept small so the Android Keystore
 * implementation and a JVM test double share the exact same envelope shape.
 */
data class SecretEnvelope(
    val ciphertext: ByteArray,
    val iv: ByteArray,
    val version: Int,
) {
    // ByteArray needs explicit equals/hashCode for data-class semantics.
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SecretEnvelope) return false
        return version == other.version &&
            ciphertext.contentEquals(other.ciphertext) &&
            iv.contentEquals(other.iv)
    }

    override fun hashCode(): Int {
        var result = ciphertext.contentHashCode()
        result = 31 * result + iv.contentHashCode()
        result = 31 * result + version
        return result
    }
}

interface Cipher {
    /** Encrypt [plaintext]; a fresh random IV must be used per call. */
    fun encrypt(plaintext: ByteArray): SecretEnvelope

    /** Decrypt an [envelope] produced by [encrypt]. Throws on tamper. */
    fun decrypt(envelope: SecretEnvelope): ByteArray
}
