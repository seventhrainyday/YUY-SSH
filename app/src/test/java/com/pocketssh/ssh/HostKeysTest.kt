package com.pocketssh.ssh

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HostKeysTest {

    private fun wireString(s: String): ByteArray {
        val b = s.toByteArray(Charsets.US_ASCII)
        return byteArrayOf(
            (b.size ushr 24).toByte(),
            (b.size ushr 16).toByte(),
            (b.size ushr 8).toByte(),
            b.size.toByte(),
        ) + b
    }

    @Test
    fun parse_key_type_from_wire_blob() {
        val blob = wireString("ssh-ed25519") + byteArrayOf(1, 2, 3, 4)
        assertEquals("ssh-ed25519", HostKeys.parseKeyType(blob))
    }

    @Test
    fun parse_key_type_handles_garbage() {
        assertEquals("unknown", HostKeys.parseKeyType(byteArrayOf(1, 2)))
        assertEquals("unknown", HostKeys.parseKeyType(byteArrayOf(0, 0, 0, 50)))
    }

    @Test
    fun fingerprint_is_sha256_prefixed_and_deterministic() {
        val blob = wireString("ssh-rsa") + byteArrayOf(7, 8, 9)
        val f1 = HostKeys.fingerprintSha256(blob)
        val f2 = HostKeys.fingerprintSha256(blob)
        assertEquals(f1, f2)
        assertTrue(f1.startsWith("SHA256:"))
        // base64 without padding, SHA-256 = 32 bytes -> 43 chars
        assertEquals(7 + 43, f1.length)
    }
}
