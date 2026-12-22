package com.yuy.ssh.ui.connections

import com.yuy.ssh.data.entity.AuthType
import java.net.URLDecoder
import java.net.URLEncoder

/** Compact, secret-free representation of a single connection for QR export/import. */
data class QrConnection(
    val name: String,
    val host: String,
    val port: Int = 22,
    val username: String = "",
    val authType: AuthType = AuthType.PASSWORD,
    val vendor: String = "",
    val region: String = "",
    val groupName: String = "",
    val tagNames: List<String> = emptyList(),
    val expireAt: Long? = null,
    val notes: String = "",
)

/**
 * Text codec for connection QR codes: "YUYSSH1:" + URL-encoded key=value pairs.
 * Never contains passwords or private keys.
 */
object ConnectionQr {
    const val PREFIX = "YUYSSH1:"

    private fun enc(v: String): String = URLEncoder.encode(v, "UTF-8")
    private fun dec(v: String): String = runCatching { URLDecoder.decode(v, "UTF-8") }.getOrDefault(v)

    fun encode(c: QrConnection): String = buildString {
        append(PREFIX)
        fun field(k: String, v: String) {
            append('|'); append(k); append('='); append(enc(v))
        }
        field("name", c.name)
        field("host", c.host)
        field("port", c.port.toString())
        field("user", c.username)
        field("auth", c.authType.name)
        field("vendor", c.vendor)
        field("region", c.region)
        field("group", c.groupName)
        field("tags", c.tagNames.joinToString(","))
        field("expire", c.expireAt?.toString() ?: "")
        field("notes", c.notes.take(300))
    }

    fun decode(text: String): QrConnection? {
        val t = text.trim()
        if (!t.startsWith(PREFIX)) return null
        val map = t.removePrefix(PREFIX).split('|').mapNotNull { part ->
            val i = part.indexOf('=')
            if (i <= 0) null else part.substring(0, i) to part.substring(i + 1)
        }.toMap()
        val host = dec(map["host"] ?: "").trim()
        if (host.isEmpty()) return null
        val auth = runCatching { AuthType.valueOf(map["auth"] ?: "PASSWORD") }.getOrDefault(AuthType.PASSWORD)
        return QrConnection(
            name = dec(map["name"] ?: "").trim().ifEmpty { host },
            host = host,
            port = map["port"]?.toIntOrNull() ?: 22,
            username = dec(map["user"] ?: "").trim(),
            authType = auth,
            vendor = dec(map["vendor"] ?: ""),
            region = dec(map["region"] ?: ""),
            groupName = dec(map["group"] ?: ""),
            tagNames = dec(map["tags"] ?: "").split(",").map { it.trim() }.filter { it.isNotEmpty() },
            expireAt = map["expire"]?.toLongOrNull(),
            notes = dec(map["notes"] ?: ""),
        )
    }
}
