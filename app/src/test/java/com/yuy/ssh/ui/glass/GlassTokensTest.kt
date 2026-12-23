package com.yuy.ssh.ui.glass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassTokensTest {
    @Test
    fun surface_tint_matches_spec_ranges() {
        val dark = Glass.surfaceTint(dark = true, dim = false).alpha
        val darkDim = Glass.surfaceTint(dark = true, dim = true).alpha
        val light = Glass.surfaceTint(dark = false, dim = false).alpha
        val lightDim = Glass.surfaceTint(dark = false, dim = true).alpha
        assertTrue(dark in 0.08f..0.25f)
        assertTrue(darkDim > dark)
        assertTrue(light in 0.55f..0.70f)
        assertTrue(lightDim > light)
        assertEquals(26f, Glass.corner.value)
    }
}
