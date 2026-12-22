package com.pocketssh.data.crypto

import com.pocketssh.data.dao.SecretDao
import com.pocketssh.data.entity.SecretEntity
import java.util.Base64
import java.util.UUID

/**
 * High-level secret storage. Encrypts via [cipher], persists only Base64
 * ciphertext+IV in Room. Callers pass plaintext Strings; nothing is logged.
 */
class SecretsStore(
    private val dao: SecretDao,
    private val cipher: Cipher,
) {
    private val encoder: Base64.Encoder = Base64.getEncoder()
    private val decoder: Base64.Decoder = Base64.getDecoder()

    suspend fun put(alias: String, plaintext: String) {
        val envelope = cipher.encrypt(plaintext.toByteArray(Charsets.UTF_8))
        dao.upsert(
            SecretEntity(
                alias = alias,
                ciphertext = encoder.encodeToString(envelope.ciphertext),
                iv = encoder.encodeToString(envelope.iv),
                version = envelope.version,
            )
        )
    }

    /** Returns null if no secret exists for [alias]. */
    suspend fun get(alias: String): String? {
        val row = dao.get(alias) ?: return null
        val envelope = SecretEnvelope(
            ciphertext = decoder.decode(row.ciphertext),
            iv = decoder.decode(row.iv),
            version = row.version,
        )
        return String(cipher.decrypt(envelope), Charsets.UTF_8)
    }

    suspend fun delete(alias: String) = dao.delete(alias)

    fun newAlias(): String = UUID.randomUUID().toString()
}
