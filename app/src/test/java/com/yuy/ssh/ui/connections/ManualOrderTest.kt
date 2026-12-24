package com.yuy.ssh.ui.connections

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ManualOrderTest {

    private val groups = listOf<Long?>(1L, 2L, null)

    @Test
    fun swap_inside_same_group() {
        val hosts = mapOf<Long?, List<Long>>(1L to listOf(10L, 11L, 12L), 2L to listOf(20L), null to listOf(30L))
        val out = ManualOrder.moveHost(groups, hosts, 10L, 1)!!
        assertEquals(listOf(11L to 1L, 10L to 1L, 12L to 1L, 20L to 2L, 30L to null), out)
        val back = ManualOrder.moveHost(groups, hosts, 10L, -1)
        assertNull(back) // 已在最上
    }

    @Test
    fun cross_group_down_goes_after_neighbor_host() {
        val hosts = mapOf<Long?, List<Long>>(1L to listOf(10L), 2L to listOf(20L, 21L), null to listOf(30L))
        // 10 在组1唯一；向下一步跨到组2的 20 之后
        val out = ManualOrder.moveHost(groups, hosts, 10L, 1)!!
        assertEquals(listOf(20L to 2L, 10L to 2L, 21L to 2L, 30L to null), out)
    }

    @Test
    fun cross_group_up_goes_before_neighbor_host() {
        val hosts = mapOf<Long?, List<Long>>(1L to listOf(10L, 11L), 2L to listOf(20L), null to listOf(30L))
        val out = ManualOrder.moveHost(groups, hosts, 20L, -1)!!
        assertEquals(listOf(10L to 1L, 20L to 1L, 11L to 1L, 30L to null), out)
    }

    @Test
    fun moving_down_from_last_group_is_noop() {
        val hosts = mapOf<Long?, List<Long>>(1L to listOf(10L), 2L to listOf(20L), null to listOf(30L))
        assertNull(ManualOrder.moveHost(groups, hosts, 30L, 1))
    }

    @Test
    fun group_step_swaps_neighbors() {
        assertEquals(listOf(2L, 1L, 3L), ManualOrder.moveGroup(listOf(1L, 2L, 3L), 1L, 1))
        assertEquals(listOf(1L, 3L, 2L), ManualOrder.moveGroup(listOf(1L, 2L, 3L), 3L, -1))
        assertNull(ManualOrder.moveGroup(listOf(1L, 2L), 1L, -1))
        assertNull(ManualOrder.moveGroup(listOf(1L, 2L), 2L, 1))
    }

    @Test
    fun ungrouped_null_key_group_can_be_reordered() {
        // 回归：所有主机都在「未分组」(key = null) 时拖拽必须生效
        val hosts = linkedMapOf<Long?, List<Long>>(null to listOf(13L, 12L, 15L))
        val out = ManualOrder.moveHost(listOf(null), hosts, 12L, 1)!!
        assertEquals(listOf(13L to null, 15L to null, 12L to null), out)
        val up = ManualOrder.moveHost(listOf(null), hosts, 12L, -1)!!
        assertEquals(listOf(12L to null, 13L to null, 15L to null), up)
    }
}
