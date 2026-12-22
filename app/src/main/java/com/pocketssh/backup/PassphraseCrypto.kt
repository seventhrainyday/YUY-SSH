package com.pocketssh.backup

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Passphrase-based encryption for config export/import:
 * PBKDF2-HMAC-SHA256 -> AES-256-GCM. Output = Base64(salt(16) | ivLen(1) | iv | ciphertext).
 */
object PassphraseCrypto {
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val SALT_LEN = 16

    private fun derive(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, ITERATIONS, KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val key = factory.generateSecret(spec).encoded
        return SecretKeySpec(key, "AES")
    }

    fun encrypt(passphrase: String, plaintext: ByteArray): String {
        val salt = ByteArray(SALT_LEN).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, derive(passphrase, salt))
        val ct = cipher.doFinal(plaintext)
        val iv = cipher.iv
        val out = ByteArray(SALT_LEN + 1 + iv.size + ct.size)
        System.arraycopy(salt, 0, out, 0, SALT_LEN)
        out[SALT_LEN] = iv.size.toByte()
        System.arraycopy(iv, 0, out, SALT_LEN + 1, iv.size)
        System.arraycopy(ct, 0, out, SALT_LEN + 1 + iv.size, ct.size)
        return Base64.getEncoder().encodeToString(out)
    }

    fun decrypt(passphrase: String, encoded: String): ByteArray {
        val all = Base64.getDecoder().decode(encoded)
        require(all.size > SALT_LEN + 1) { "数据太短" }
        val salt = all.copyOfRange(0, SALT_LEN)
        val ivLen = all[SALT_LEN].toInt() and 0xFF
        val iv = all.copyOfRange(SALT_LEN + 1, SALT_LEN + 1 + ivLen)
        val ct = all.copyOfRange(SALT_LEN + 1 + ivLen, all.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, derive(passphrase, salt), GCMParameterSpec(128, iv))
        return cipher.doFinal(ct)
    }
}
