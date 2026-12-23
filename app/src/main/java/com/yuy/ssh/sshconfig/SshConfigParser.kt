package com.yuy.ssh.sshconfig

data class SshConfigHost(
    val alias: String,
    val hostName: String,
    val port: Int,
    val user: String?,
    /** IdentityFile 的原始值（可能含 ~），导入时按文件名匹配已导入的密钥。 */
    val identityFile: String? = null,
    /** ProxyJump 原始值（`[user@]host[:port][,hop2...]`）。 */
    val proxyJump: String? = null,
)

/**
 * OpenSSH `ssh_config` 解析器（6C 增强）。
 * - 支持 Host / HostName / Port / User / IdentityFile / ProxyJump；
 * - 只含通配符的块（如 `Host *`）作为后续主机的默认值（具体块里的值优先于默认值）；
 * - 具体 `Host a b` 多个别名各生成一条；`Match` 块忽略；`Include` 不展开。
 */
object SshConfigParser {

    fun parse(text: String): List<SshConfigHost> {
        val result = ArrayList<SshConfigHost>()
        var current = ArrayList<Builder>()
        var wildcardBlock = false
        var inMatch = false
        val defaults = Builder(alias = "")

        fun flush() {
            for (b in current) if (b.alias.isNotEmpty()) result.add(b.build())
            current = ArrayList()
        }

        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val idx = line.indexOfFirst { it.isWhitespace() }
            val key = (if (idx < 0) line else line.substring(0, idx)).lowercase()
            val value = if (idx < 0) "" else line.substring(idx).trim().trim('"')

            if (key == "match") {
                flush()
                inMatch = true
                wildcardBlock = false
                continue
            }
            if (key == "host") {
                flush()
                inMatch = false
                val patterns = value.split(Regex("\\s+")).filter { it.isNotEmpty() }
                val concrete = patterns.filter { !it.contains("*") && !it.contains("?") }
                if (concrete.isEmpty()) {
                    // 只含通配符（如 Host *）→ 作为默认值，后面的主机继承
                    wildcardBlock = true
                    continue
                }
                wildcardBlock = false
                for (p in concrete) {
                    current.add(
                        Builder(
                            alias = p,
                            hostName = defaults.hostName,
                            port = defaults.port,
                            user = defaults.user,
                            identityFile = defaults.identityFile,
                            proxyJump = defaults.proxyJump,
                        )
                    )
                }
                continue
            }
            if (inMatch) continue
            if (wildcardBlock) {
                applyDirective(defaults, key, value)
            } else {
                for (b in current) applyDirective(b, key, value)
            }
        }
        flush()
        return result
    }

    private fun applyDirective(b: Builder, key: String, value: String) {
        when (key) {
            "hostname" -> if (value.isNotEmpty()) b.hostName = value
            "port" -> value.toIntOrNull()?.let { b.port = it }
            "user" -> if (value.isNotEmpty()) b.user = value
            "identityfile" -> if (value.isNotEmpty() && b.identityFile == null) b.identityFile = value
            "proxyjump" -> {
                val v = value.trim()
                b.proxyJump = if (v.isEmpty() || v.equals("none", ignoreCase = true)) null else v
            }
            else -> Unit
        }
    }

    private class Builder(
        val alias: String,
        var hostName: String = "",
        var port: Int = 22,
        var user: String? = null,
        var identityFile: String? = null,
        var proxyJump: String? = null,
    ) {
        fun build() = SshConfigHost(
            alias = alias,
            hostName = hostName.ifEmpty { alias },
            port = port,
            user = user,
            identityFile = identityFile,
            proxyJump = proxyJump,
        )
    }
}
