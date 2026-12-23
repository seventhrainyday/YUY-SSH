package com.yuy.ssh.sshconfig

/** 现有连接的最小信息（用于匹配同名/跳板机）。 */
data class SshExistingConn(val id: Long, val name: String, val host: String)

/** 一台要导入的主机 + 解析出的绑定关系（纯数据，便于单测）。 */
data class SshImportItem(
    val host: SshConfigHost,
    /** 已有同名连接 → 更新它而不是新建。 */
    val existingConnectionId: Long?,
    /** 按 IdentityFile 文件名匹配到的已有密钥名（null = 不绑定）。 */
    val identityName: String?,
    /** ProxyJump 每一跳匹配到的连接名（按连接名或 host）。 */
    val jumpNames: List<String>,
)

data class SshImportPlan(
    val items: List<SshImportItem>,
    val warnings: List<String>,
)

/**
 * 6C：把解析出的 ssh_config 主机映射到导入动作。
 * - 同名连接已存在 → 更新已有连接（不重复创建）；
 * - IdentityFile 的文件名与已有密钥名相同 → 绑定该密钥；
 * - ProxyJump 的每一跳按「连接名 或 连接 host」匹配（含本次一起导入的主机）。
 */
object SshConfigImport {

    fun baseName(path: String): String =
        path.trim().trim('"').substringAfterLast('/').substringAfterLast('\\')

    /** `[user@]host[:port][,hop2...]` → 每一跳的 host 部分。 */
    fun proxyJumpHops(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(",").mapNotNull { part ->
            var s = part.trim()
            if (s.isEmpty()) return@mapNotNull null
            s = s.substringAfterLast('@') // 去掉 user@
            if (s.startsWith("[")) { // [ipv6]:port
                val end = s.indexOf(']')
                s = if (end > 0) s.substring(1, end) else s
                return@mapNotNull s.ifEmpty { null }
            }
            val colon = s.lastIndexOf(':')
            if (colon > 0 && s.substring(colon + 1).all { it.isDigit() }) {
                s = s.substring(0, colon)
            }
            s.ifEmpty { null }
        }
    }

    fun plan(
        hosts: List<SshConfigHost>,
        existing: List<SshExistingConn>,
        identityNames: Set<String>,
    ): SshImportPlan {
        val existingByName = existing.associateBy { it.name }
        // 导入后「可用名字 → host」：已有连接 + 本文件里的主机（本次新建的也会在导入时拿到名字）
        val known = LinkedHashMap<String, String>()
        existing.forEach { known[it.name] = it.host }
        hosts.forEach { known.putIfAbsent(it.alias, it.hostName) }

        val warnings = ArrayList<String>()
        val items = ArrayList<SshImportItem>()
        val emitted = HashSet<String>()

        for (h in hosts) {
            if (!emitted.add(h.alias)) {
                warnings += "ssh_config 里 Host「${h.alias}」重复出现：只按第一次导入"
                continue
            }
            val key = h.identityFile?.let { baseName(it) }
            val identity = key?.takeIf { it in identityNames }
            if (key != null && identity == null) {
                warnings += "主机「${h.alias}」的 IdentityFile（$key）没有同名密钥：已导入，未绑定密钥"
            }
            val jumpNames = ArrayList<String>()
            for (hop in proxyJumpHops(h.proxyJump)) {
                val matchName = known.entries.firstOrNull { it.key == hop || it.value == hop }?.key
                if (matchName == null) {
                    warnings += "主机「${h.alias}」的跳板机「$hop」不在现有连接/本次导入里：未设置跳板"
                } else {
                    jumpNames += matchName
                }
            }
            items += SshImportItem(
                host = h,
                existingConnectionId = existingByName[h.alias]?.id,
                identityName = identity,
                jumpNames = jumpNames,
            )
        }
        return SshImportPlan(items, warnings)
    }
}
