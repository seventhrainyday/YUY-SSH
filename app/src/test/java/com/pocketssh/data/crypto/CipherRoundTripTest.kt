package com.pocketssh.data.crypto

import com.pocketssh.data.dao.SecretDao
import com.pocketssh.data.entity.SecretEntity
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.AEADBadTagException
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** JVM test double for [Cipher] with the same envelope shape as KeystoreCipher. */
private class JvmAesGcmCipher(private val key: SecretKeySpec) : Cipher {
    override fun encrypt(plaintext: ByteArray): SecretEnvelope {
        val c = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        c.init(javax.crypto.Cipher.ENCRYPT_MODE, key)
        return SecretEnvelope(c.doFinal(plaintext), c.iv, 1)
    }

    override fun decrypt(envelope: SecretEnvelope): ByteArray {
        val c = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        c.init(javax.crypto.Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, envelope.iv))
        return c.doFinal(envelope.ciphertext)
    }
}

private class FakeSecretDao : SecretDao {
    private val map = mutableMapOf<String, SecretEntity>()
    override suspend fun get(alias: String): SecretEntity? = map[alias]
    override suspend fun upsert(secret: SecretEntity) { map[secret.alias] = secret }
    override suspend fun delete(alias: String) { map.remove(alias) }
    override suspend fun allAliases(): List<String> = map.keys.toList()
}

class CipherRoundTripTest {

    private fun key(): SecretKeySpec = SecretKeySpec(ByteArray(32) { (it + 1).toByte() }, "AES")

    @Test
    fun envelope_roundtrip_and_fresh_iv_each_time() {
        val cipher = JvmAesGcmCipher(key())
        val a = cipher.encrypt("s3cr3t-password".toByteArray())
        val b = cipher.encrypt("s3cr3t-password".toByteArray())
        assertFalse("IV must be fresh per encryption", a.iv.contentEquals(b.iv))
        assertEquals("s3cr3t-password", String(cipher.decrypt(a)))
        assertEquals("s3cr3t-password", String(cipher.decrypt(b)))
        assertArrayEquals(a.iv, a.iv)
    }

    @Test(expected = AEADBadTagException::class)
    fun tampered_ciphertext_is_rejected() {
        val cipher = JvmAesGcmCipher(key())
        val env = cipher.encrypt("secret".toByteArray())
        val tampered = env.ciphertext.copyOf().also { it[0] = (it[0].toInt() xor 0xFF).toByte() }
        cipher.decrypt(SecretEnvelope(tampered, env.iv, env.version))
    }

    @Test
    fun secrets_store_roundtrip_and_no_plaintext_at_rest() = runTest {
        val dao = FakeSecretDao()
        val store = SecretsStore(dao, JvmAesGcmCipher(key()))

        val alias = store.newAlias()
        val plain = "p@ssw0rd-中文-🔐"
        store.put(alias, plain)

        assertEquals(plain, store.get(alias))

        val row = dao.get(alias)!!
        assertTrue("stored row must be ciphertext+iv only", row.ciphertext.isNotEmpty() && row.iv.isNotEmpty())
        assertFalse("plaintext must not appear in ciphertext", row.ciphertext.contains("p@ssw0rd"))

        store.delete(alias)
        assertNull(store.get(alias))
    }

    @Test
    fun unknown_alias_returns_null() = runTest {
        val store = SecretsStore(FakeSecretDao(), JvmAesGcmCipher(key()))
        assertNull(store.get("does-not-exist"))
    }
}
