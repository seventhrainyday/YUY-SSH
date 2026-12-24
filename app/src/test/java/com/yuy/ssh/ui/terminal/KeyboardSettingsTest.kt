package com.yuy.ssh.ui.terminal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.yuy.ssh.data.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class KeyboardSettingsTest {

    @Test
    fun default_is_two_rows_and_reset_restores_defaults() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val s = AppSettings(ctx)
        assertTrue("默认应为两行大键", s.keyboardTwoRows.value)
        assertEquals(emptyList<String>(), s.keyboardKeyOrder.value)

        s.setKeyboardTwoRows(false)
        s.setKeyboardKeyOrder(listOf("ALT", "F1", "PgUp"))
        assertEquals(listOf("ALT", "F1", "PgUp"), s.keyboardKeyOrder.value)

        s.resetKeyboardDefaults()
        assertTrue(s.keyboardTwoRows.value)
        assertEquals(emptyList<String>(), s.keyboardKeyOrder.value)
    }
}
