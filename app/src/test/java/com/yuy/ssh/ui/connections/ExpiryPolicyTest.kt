package com.yuy.ssh.ui.connections

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpiryPolicyTest {
    private val day = 86_400_000L
    private val now = 1_700_000_000_000L

    @Test
    fun notifies_within_window() {
        assertTrue(ExpiryPolicy.shouldNotify(now + 3 * day, now))
        assertTrue(ExpiryPolicy.shouldNotify(now, now))
        assertTrue(ExpiryPolicy.shouldNotify(now + 7 * day, now))
    }

    @Test
    fun does_not_notify_outside_window() {
        assertFalse(ExpiryPolicy.shouldNotify(now + 8 * day, now))
        assertFalse(ExpiryPolicy.shouldNotify(now - day, now))
        assertFalse(ExpiryPolicy.shouldNotify(null, now))
    }
}
