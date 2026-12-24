package com.yuy.ssh.ui.connections

/**
 * 1.13：手动排序的纯计算（拖拽一步）。
 * hosts：按手动顺序排列的「组 → 主机 id 列表」（组顺序由 groupOrder 给，未分组用 null 放最后）。
 */
object ManualOrder {
    fun moveHost(
        groupOrder: List<Long?>,
        hosts: Map<Long?, List<Long>>,
        dragId: Long,
        delta: Int,
    ): List<Pair<Long, Long?>>? {
        // 注意：未分组主机的 key 就是 null，不能写 `?.key ?: return null`
        val myEntry = hosts.entries.firstOrNull { dragId in it.value } ?: return null
        val myGroup = myEntry.key
        val flat = ArrayList<Pair<Long, Long?>>()
        for (g in groupOrder) hosts[g]?.forEach { flat += it to g }
        val i = flat.indexOfFirst { it.first == dragId }
        if (i < 0) return null
        val j = i + delta
        if (j !in flat.indices) return null
        val nb = flat[j]

        val lists = LinkedHashMap<Long?, MutableList<Long>>()
        for (g in groupOrder) lists[g] = (hosts[g] ?: emptyList()).toMutableList()
        if (nb.second == myGroup) {
            val l = lists[myGroup]!!
            val a = l.indexOf(dragId)
            val b = l.indexOf(nb.first)
            if (a < 0 || b < 0) return null
            l[a] = nb.first
            l[b] = dragId
        } else {
            // 跨组：移入相邻组，放在相邻主机的前/后
            lists[myGroup]!!.remove(dragId)
            val t = lists[nb.second] ?: return null
            val idx = t.indexOf(nb.first)
            if (idx < 0) return null
            t.add(if (delta > 0) idx + 1 else idx, dragId)
        }
        val out = ArrayList<Pair<Long, Long?>>()
        for (g in groupOrder) lists[g]!!.forEach { out += it to g }
        return out
    }

    fun moveGroup(groupIds: List<Long>, dragId: Long, delta: Int): List<Long>? {
        val i = groupIds.indexOf(dragId)
        val j = i + delta
        if (i < 0 || j !in groupIds.indices) return null
        val l = groupIds.toMutableList()
        l[i] = l[j]
        l[j] = dragId
        return l
    }
}
