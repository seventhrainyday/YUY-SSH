package com.yuy.ssh.ui.terminal

import org.junit.Assert.assertEquals
import org.junit.Test

class RetryCountdownTest {
    @Test
    fun countdown_seconds() {
        assertEquals(0, RetryCountdown.secondsUntil(null, 1_000))
        assertEquals(0, RetryCountdown.secondsUntil(900, 1_000))
        assertEquals(1, RetryCountdown.secondsUntil(1_001, 1_000))
        assertEquals(2, RetryCountdown.secondsUntil(3_000, 1_000))
        assertEquals(2, RetryCountdown.secondsUntil(2_999, 1_000))
    }
}
