package com.pocketssh.sshconfig

data class SshConfigHost(
    val alias: String,
    val hostName: String,
    val port: Int,
    val user: String?,
)

/**
 * Minimal OpenSSH `ssh_config` parser. Handles Host / HostName / Port / User.
 * Wildcard host patterns (e.g. `Host *`) and other directives are ignored.
 */
object SshConfigParser {

    fun parse(text: String): List<SshConfigHost> {
        val result = ArrayList<SshConfigHost>()
        var current = ArrayList<Builder>()

        fun flush() {
            for (b in current) if (b.alias.isNotEmpty()) result.add(b.build())
            current = ArrayList()
        }

        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val idx = line.indexOfFirst { it.isWhitespace() }
            val key = (if (idx < 0) line else line.substring(0, idx)).lowercase()
            val value = if (idx < 0) "" else line.substring(idx).trim()

            when (key) {
                "host" -> {
                    flush()
                    for (pattern in value.split(Regex("\\s+"))) {
                        if (pattern.isEmpty()) continue
                        if (pattern.contains("*") || pattern.contains("?")) continue
                        current.add(Builder(alias = pattern))
                    }
                }
                "hostname" -> current.forEach { it.hostName = value }
                "port" -> {
                    val p = value.toIntOrNull()
                    if (p != null) current.forEach { it.port = p }
                }
                "user" -> current.forEach { it.user = value }
                else -> Unit
            }
        }
        flush()
        return result
    }

    private class Builder(val alias: String) {
        var hostName: String = ""
        var port: Int = 22
        var user: String? = null

        fun build() = SshConfigHost(
            alias = alias,
            hostName = hostName.ifEmpty { alias },
            port = port,
            user = user,
        )
    }
}
