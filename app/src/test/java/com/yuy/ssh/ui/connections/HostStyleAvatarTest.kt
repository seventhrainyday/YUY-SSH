package com.yuy.ssh.ui.connections

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HostStyleAvatarTest {
    @Test
    fun ungrouped_hosts_get_distinct_stable_colours_by_host_hash() {
        val names = listOf(
            "prod-web-01", "prod-db-01", "staging-nat-2222", "vps-tokyo", "vps-frankfurt", "home-router",
        )
        val keys = names.mapIndexed { i, n -> HostStyle.avatarKey(null, "10.0.0.$i", i + 1L) }
        val colors = keys.map { HostStyle.avatarColor(it) }
        val grads = keys.map { HostStyle.avatarGradient(it) }
        // stable
        assertEquals(colors, keys.map { HostStyle.avatarColor(it) })
        // spread: at least 4 distinct gradients across 6 hosts
        assertTrue("colours=$colors", grads.map { it.first() }.distinct().size >= 4)
        assertTrue(grads.all { it.size == 2 && it[0] != it[1] })
    }

    @Test
    fun grouped_hosts_share_group_colour_and_differ_from_ungrouped_key() {
        val g = HostStyle.avatarKey("生产", "10.0.0.1", 1)
        assertEquals("生产", g)
        assertEquals(HostStyle.avatarColor("生产"), HostStyle.avatarColor(g))
        assertTrue(HostStyle.avatarKey(null, "10.0.0.1", 1) != HostStyle.avatarKey(null, "10.0.0.1", 2))
    }
}
