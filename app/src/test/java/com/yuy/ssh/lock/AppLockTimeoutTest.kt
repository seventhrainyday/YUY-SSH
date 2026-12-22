package com.yuy.ssh.lock

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppLockTimeoutTest {

    private lateinit var mgr: AppLockManager
    private var t = 1_000_000L

    @Before
    fun setUp() {
        mgr = AppLockManager(ApplicationProvider.getApplicationContext())
        mgr.clock = { t }
    }

    private fun enable(timeout: Int) {
        mgr.setPin("1234")
        mgr.setEnabled(true)
        mgr.unlock()
        mgr.setLockTimeoutSeconds(timeout)
    }

    @Test
    fun immediate_timeout_locks_when_backgrounded() {
        enable(0)
        mgr.onBackground()
        assertTrue(mgr.locked.value)
    }

    @Test
    fun timeout_60_does_not_lock_within_window_but_locks_after() {
        enable(60)
        mgr.onBackground()
        assertFalse(mgr.locked.value)
        t += 30_000
        mgr.onForeground()
        assertFalse(mgr.locked.value)

        mgr.onBackground()
        t += 61_000
        mgr.onForeground()
        assertTrue(mgr.locked.value)
    }

    @Test
    fun foreground_without_remembered_background_locks() {
        enable(60)
        mgr.onForeground()
        assertTrue(mgr.locked.value)
    }

    @Test
    fun disabled_lock_never_locks() {
        mgr.setLockTimeoutSeconds(60)
        mgr.setEnabled(false)
        mgr.unlock()
        mgr.onBackground()
        mgr.onForeground()
        assertFalse(mgr.locked.value)
    }
}
