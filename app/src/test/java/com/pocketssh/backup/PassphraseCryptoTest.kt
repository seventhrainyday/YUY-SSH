package com.pocketssh.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PassphraseCryptoTest {

    @Test
    fun encrypt_decrypt_roundtrip_with_utf8() {
        val enc = PassphraseCrypto.encrypt("my-pass", "hello 中文 🔐".toByteArray())
        assertEquals("hello 中文 🔐", String(PassphraseCrypto.decrypt("my-pass", enc)))
    }

    @Test
    fun wrong_passphrase_fails() {
        val enc = PassphraseCrypto.encrypt("right", "secret".toByteArray())
        assertThrows(Exception::class.java) { PassphraseCrypto.decrypt("wrong", enc) }
    }

    @Test
    fun fresh_ciphertext_each_time() {
        val a = PassphraseCrypto.encrypt("pw", "x".toByteArray())
        val b = PassphraseCrypto.encrypt("pw", "x".toByteArray())
        assertNotEquals(a, b)
    }
}
