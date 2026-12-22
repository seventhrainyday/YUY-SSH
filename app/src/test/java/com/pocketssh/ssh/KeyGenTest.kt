package com.pocketssh.ssh

import com.jcraft.jsch.JSch
import com.jcraft.jsch.KeyPair
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyGenTest {

    @Test
    fun ed25519_generate_is_loadable_and_public_key_formatted() {
        val gen = KeyGen.generate(KeyGen.KeyType.ED25519)
        assertTrue(gen.publicKeyAuthorized.startsWith("ssh-ed25519 "))
        assertTrue(gen.privateKeyPem.contains("BEGIN OPENSSH PRIVATE KEY"))

        val kp = KeyPair.load(JSch(), gen.privateKeyPem.toByteArray(), null)
        assertNotNull(kp)
        assertEquals(KeyPair.ED25519, kp.keyType)
    }

    @Test
    fun rsa_and_ecdsa_generate() {
        val rsa = KeyPair.load(JSch(), KeyGen.generate(KeyGen.KeyType.RSA).privateKeyPem.toByteArray(), null)
        assertEquals(KeyPair.RSA, rsa.keyType)
        val ecdsa = KeyPair.load(JSch(), KeyGen.generate(KeyGen.KeyType.ECDSA).privateKeyPem.toByteArray(), null)
        assertEquals(KeyPair.ECDSA, ecdsa.keyType)
    }

    @Test
    fun passphrase_protected_key_requires_decrypt() {
        val gen = KeyGen.generate(KeyGen.KeyType.ED25519, passphrase = "pw123")
        val kp = KeyPair.load(JSch(), gen.privateKeyPem.toByteArray(), null)
        assertTrue("key should be marked encrypted", kp.isEncrypted)
        assertTrue("correct passphrase should decrypt", kp.decrypt("pw123"))
    }
}
