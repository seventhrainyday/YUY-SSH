package com.pocketssh.lock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinHasherTest {
    @Test
    fun hash_is_deterministic_and_salt_dependent() {
        val s1 = PinHasher.newSalt()
        val s2 = PinHasher.newSalt()
        val h1 = PinHasher.hash("1234", s1)

        assertEquals(h1, PinHasher.hash("1234", s1))
        assertNotEquals(h1, PinHasher.hash("1234", s2))
        assertNotEquals(h1, PinHasher.hash("12345", s1))

        assertTrue(PinHasher.verify("1234", s1, h1))
        assertFalse(PinHasher.verify("0000", s1, h1))
    }
}
