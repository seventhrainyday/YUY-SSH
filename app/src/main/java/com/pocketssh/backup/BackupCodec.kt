package com.pocketssh.backup

import org.json.JSONArray
import org.json.JSONObject

data class BackupConnection(
    val name: String,
    val host: String,
    val port: Int,
    val username: String,
    val authType: String,
    val secret: String,
    val postLoginCommand: String,
    val vendor: String,
    val region: String,
    val expireAt: Long,
    val notes: String,
    val group: String,
    val tags: List<String>,
    val isFavorite: Boolean,
    val jumps: List<String>,
    val proxyName: String,
)

data class BackupSnippet(val category: String, val title: String, val command: String)
data class BackupKnownHost(val host: String, val port: Int, val keyType: String, val fingerprint: String)

data class BackupData(
    val version: Int = 1,
    val connections: List<BackupConnection> = emptyList(),
    val snippets: List<BackupSnippet> = emptyList(),
    val knownHosts: List<BackupKnownHost> = emptyList(),
)

/** JSON (de)serialization for [BackupData] using android org.json. */
object BackupCodec {

    fun encode(data: BackupData): String {
        val root = JSONObject()
        root.put("version", data.version)

        val conns = JSONArray()
        for (c in data.connections) {
            val o = JSONObject()
            o.put("name", c.name)
            o.put("host", c.host)
            o.put("port", c.port)
            o.put("username", c.username)
            o.put("authType", c.authType)
            o.put("secret", c.secret)
            o.put("postLoginCommand", c.postLoginCommand)
            o.put("vendor", c.vendor)
            o.put("region", c.region)
            o.put("expireAt", c.expireAt)
            o.put("notes", c.notes)
            o.put("group", c.group)
            o.put("tags", JSONArray(c.tags))
            o.put("isFavorite", c.isFavorite)
            o.put("jumps", JSONArray(c.jumps))
            o.put("proxyName", c.proxyName)
            conns.put(o)
        }
        root.put("connections", conns)

        val snips = JSONArray()
        for (s in data.snippets) {
            snips.put(JSONObject().put("category", s.category).put("title", s.title).put("command", s.command))
        }
        root.put("snippets", snips)

        val khs = JSONArray()
        for (k in data.knownHosts) {
            khs.put(
                JSONObject()
                    .put("host", k.host)
                    .put("port", k.port)
                    .put("keyType", k.keyType)
                    .put("fingerprint", k.fingerprint)
            )
        }
        root.put("knownHosts", khs)

        return root.toString()
    }

    fun decode(json: String): BackupData {
        val root = JSONObject(json)
        val connections = ArrayList<BackupConnection>()
        val connsArr = root.optJSONArray("connections") ?: JSONArray()
        for (i in 0 until connsArr.length()) {
            val o = connsArr.getJSONObject(i)
            connections.add(
                BackupConnection(
                    name = o.optString("name"),
                    host = o.optString("host"),
                    port = o.optInt("port", 22),
                    username = o.optString("username"),
                    authType = o.optString("authType", "PASSWORD"),
                    secret = o.optString("secret"),
                    postLoginCommand = o.optString("postLoginCommand"),
                    vendor = o.optString("vendor"),
                    region = o.optString("region"),
                    expireAt = o.optLong("expireAt", -1L),
                    notes = o.optString("notes"),
                    group = o.optString("group"),
                    tags = o.optJSONArray("tags")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList(),
                    isFavorite = o.optBoolean("isFavorite", false),
                    jumps = o.optJSONArray("jumps")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList(),
                    proxyName = o.optString("proxyName"),
                )
            )
        }

        val snippets = ArrayList<BackupSnippet>()
        val snipsArr = root.optJSONArray("snippets") ?: JSONArray()
        for (i in 0 until snipsArr.length()) {
            val o = snipsArr.getJSONObject(i)
            snippets.add(BackupSnippet(o.optString("category"), o.optString("title"), o.optString("command")))
        }

        val knownHosts = ArrayList<BackupKnownHost>()
        val khsArr = root.optJSONArray("knownHosts") ?: JSONArray()
        for (i in 0 until khsArr.length()) {
            val o = khsArr.getJSONObject(i)
            knownHosts.add(
                BackupKnownHost(
                    host = o.optString("host"),
                    port = o.optInt("port", 22),
                    keyType = o.optString("keyType"),
                    fingerprint = o.optString("fingerprint"),
                )
            )
        }

        return BackupData(
            version = root.optInt("version", 1),
            connections = connections,
            snippets = snippets,
            knownHosts = knownHosts,
        )
    }
}
