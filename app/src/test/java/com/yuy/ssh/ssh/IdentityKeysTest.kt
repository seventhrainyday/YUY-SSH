package com.yuy.ssh.ssh

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IdentityKeysTest {

    @Test
    fun parse_generated_ed25519_public_key() {
        val g = KeyGen.generate(KeyGen.KeyType.ED25519)
        val (type, fp) = IdentityKeys.parse(g.publicKeyAuthorized)!!
        assertEquals("ssh-ed25519", type)
        assertTrue(fp.startsWith("SHA256:"))
    }

    @Test
    fun parse_generated_rsa_public_key() {
        val g = KeyGen.generate(KeyGen.KeyType.RSA)
        val (type, fp) = IdentityKeys.parse(g.publicKeyAuthorized)!!
        assertEquals("ssh-rsa", type)
        assertTrue(fp.startsWith("SHA256:"))
    }

    @Test
    fun parse_rejects_garbage() {
        assertNull(IdentityKeys.parse(""))
        assertNull(IdentityKeys.parse("nonsense"))
        assertNull(IdentityKeys.parse("ssh-ed25519 !!!notbase64!!!"))
    }
}
