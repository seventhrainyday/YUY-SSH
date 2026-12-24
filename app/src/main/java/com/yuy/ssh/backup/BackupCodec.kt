package com.yuy.ssh.backup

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
    val identityName: String = "",
    val autoRunSnippets: Boolean = false,
    val authIdentityName: String = "",
    val agentForwarding: Boolean = false,
    /** 1.13：手动排序顺序（随备份/同步传播）。 */
    val sortOrder: Int = 0,
)

/** 1.13：分组顺序（随备份/同步传播）。 */
data class BackupGroup(val name: String, val sortOrder: Int = 0)

data class BackupSnippet(val category: String, val title: String, val command: String)

/** A reusable SSH key (identity); private key + passphrase are inside the encrypted envelope. */
data class BackupIdentity(
    val name: String,
    val keyType: String = "",
    val publicKey: String = "",
    val fingerprint: String = "",
    val privateKey: String = "",
    val passphrase: String = "",
)
/** 6A 认证中心：身份 / 证书 / 密码条目（引用关系按 name 回填）。 */
data class BackupAuthIdentity(
    val name: String,
    val username: String = "",
    val method: String = "KEY",
    val keyName: String = "",
    val certName: String = "",
    val passwordName: String = "",
)
data class BackupCert(
    val name: String,
    val certPublicKey: String = "",
    val keyName: String = "",
    val keyType: String = "",
    val principals: String = "",
    val validAfter: Long = 0,
    val validBefore: Long = 0,
    val fingerprint: String = "",
)
data class BackupPassword(val name: String, val username: String = "", val password: String = "")
data class BackupKnownHost(val host: String, val port: Int, val keyType: String, val fingerprint: String)
data class BackupProxy(val name: String, val type: String, val host: String, val port: Int, val username: String, val password: String)
data class BackupPortForward(
    val connectionName: String,
    val type: String,
    val bindHost: String,
    val bindPort: Int,
    val destHost: String,
    val destPort: Int,
    val autoStart: Boolean,
)

/** App settings carried in the backup (5B: fixes "backup without settings"). */
data class BackupSettings(
    val themeMode: String = "",
    val appThemeId: String = "",
    val terminalThemeId: String = "",
    val terminalFontSp: Float = 0f,
    val keepScreenOn: Boolean? = null,
    val keyboardTwoRows: Boolean? = null,
    val haptics: Boolean? = null,
    val keyboardKeyOrder: List<String> = emptyList(),
    val glassEnabled: Boolean? = null,
    val glassDim: Boolean? = null,
    val terminalFollowApp: Boolean? = null,
    val dynamicColor: Boolean? = null,
)

data class BackupData(
    val version: Int = 4,
    val connections: List<BackupConnection> = emptyList(),
    val snippets: List<BackupSnippet> = emptyList(),
    val knownHosts: List<BackupKnownHost> = emptyList(),
    val proxies: List<BackupProxy> = emptyList(),
    val portForwards: List<BackupPortForward> = emptyList(),
    val identities: List<BackupIdentity> = emptyList(),
    val authIdentities: List<BackupAuthIdentity> = emptyList(),
    val certificates: List<BackupCert> = emptyList(),
    val passwords: List<BackupPassword> = emptyList(),
    val settings: BackupSettings? = null,
    /** 1.13：分组（名称 + 顺序）；旧备份没有此字段 → 空列表。 */
    val groups: List<BackupGroup> = emptyList(),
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
            o.put("identityName", c.identityName)
            o.put("autoRunSnippets", c.autoRunSnippets)
            o.put("agentForwarding", c.agentForwarding)
            o.put("authIdentityName", c.authIdentityName)
            o.put("sortOrder", c.sortOrder)
            conns.put(o)
        }
        root.put("connections", conns)

        val groupsArr = JSONArray()
        for (g in data.groups) {
            groupsArr.put(JSONObject().put("name", g.name).put("sortOrder", g.sortOrder))
        }
        root.put("groups", groupsArr)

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

        val proxies = JSONArray()
        for (p in data.proxies) {
            proxies.put(
                JSONObject()
                    .put("name", p.name).put("type", p.type).put("host", p.host)
                    .put("port", p.port).put("username", p.username).put("password", p.password)
            )
        }
        root.put("proxies", proxies)

        val forwards = JSONArray()
        for (f in data.portForwards) {
            forwards.put(
                JSONObject()
                    .put("connectionName", f.connectionName).put("type", f.type)
                    .put("bindHost", f.bindHost).put("bindPort", f.bindPort)
                    .put("destHost", f.destHost).put("destPort", f.destPort)
                    .put("autoStart", f.autoStart)
            )
        }
        root.put("portForwards", forwards)

        val ids = JSONArray()
        for (i in data.identities) {
            ids.put(
                JSONObject()
                    .put("name", i.name).put("keyType", i.keyType).put("publicKey", i.publicKey)
                    .put("fingerprint", i.fingerprint).put("privateKey", i.privateKey)
                    .put("passphrase", i.passphrase)
            )
        }
        root.put("identities", ids)

        val authIds = JSONArray()
        for (a in data.authIdentities) {
            authIds.put(JSONObject().put("name", a.name).put("username", a.username).put("method", a.method)
                .put("keyName", a.keyName).put("certName", a.certName).put("passwordName", a.passwordName))
        }
        root.put("authIdentities", authIds)

        val certs = JSONArray()
        for (c in data.certificates) {
            certs.put(JSONObject().put("name", c.name).put("certPublicKey", c.certPublicKey).put("keyName", c.keyName)
                .put("keyType", c.keyType).put("principals", c.principals).put("validAfter", c.validAfter)
                .put("validBefore", c.validBefore).put("fingerprint", c.fingerprint))
        }
        root.put("certificates", certs)

        val pws = JSONArray()
        for (p in data.passwords) {
            pws.put(JSONObject().put("name", p.name).put("username", p.username).put("password", p.password))
        }
        root.put("passwords", pws)

        data.settings?.let { st ->
            root.put("settings", JSONObject().apply {
                put("themeMode", st.themeMode)
                put("appThemeId", st.appThemeId)
                put("terminalThemeId", st.terminalThemeId)
                put("terminalFontSp", st.terminalFontSp.toDouble())
                st.keepScreenOn?.let { put("keepScreenOn", it) }
                st.keyboardTwoRows?.let { put("keyboardTwoRows", it) }
                st.haptics?.let { put("haptics", it) }
                put("keyboardKeyOrder", JSONArray(st.keyboardKeyOrder))
                st.glassEnabled?.let { put("glassEnabled", it) }
                st.glassDim?.let { put("glassDim", it) }
                st.terminalFollowApp?.let { put("terminalFollowApp", it) }
                st.dynamicColor?.let { put("dynamicColor", it) }
            })
        }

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
                    identityName = o.optString("identityName"),
                    autoRunSnippets = o.optBoolean("autoRunSnippets", false),
                    agentForwarding = o.optBoolean("agentForwarding", false),
                    authIdentityName = o.optString("authIdentityName"),
                    sortOrder = o.optInt("sortOrder", 0),
                )
            )
        }

        val groups = ArrayList<BackupGroup>()
        val groupsArr = root.optJSONArray("groups") ?: JSONArray()
        for (i in 0 until groupsArr.length()) {
            val o = groupsArr.getJSONObject(i)
            groups.add(BackupGroup(name = o.optString("name"), sortOrder = o.optInt("sortOrder", 0)))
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
            groups = groups,
            version = root.optInt("version", 1),
            connections = connections,
            snippets = snippets,
            knownHosts = knownHosts,
            proxies = (0 until (root.optJSONArray("proxies")?.length() ?: 0)).map { i ->
                val o = root.optJSONArray("proxies")!!.getJSONObject(i)
                BackupProxy(
                    name = o.optString("name"),
                    type = o.optString("type", "SOCKS5"),
                    host = o.optString("host"),
                    port = o.optInt("port", 1080),
                    username = o.optString("username"),
                    password = o.optString("password"),
                )
            },
            portForwards = (0 until (root.optJSONArray("portForwards")?.length() ?: 0)).map { i ->
                val o = root.optJSONArray("portForwards")!!.getJSONObject(i)
                BackupPortForward(
                    connectionName = o.optString("connectionName"),
                    type = o.optString("type", "LOCAL"),
                    bindHost = o.optString("bindHost", "127.0.0.1"),
                    bindPort = o.optInt("bindPort", 0),
                    destHost = o.optString("destHost"),
                    destPort = o.optInt("destPort", 0),
                    autoStart = o.optBoolean("autoStart", false),
                )
            },
            settings = root.optJSONObject("settings")?.let { o ->
                BackupSettings(
                    themeMode = o.optString("themeMode"),
                    appThemeId = o.optString("appThemeId"),
                    terminalThemeId = o.optString("terminalThemeId"),
                    terminalFontSp = o.optDouble("terminalFontSp", 0.0).toFloat(),
                    keepScreenOn = if (o.has("keepScreenOn")) o.optBoolean("keepScreenOn") else null,
                    keyboardTwoRows = if (o.has("keyboardTwoRows")) o.optBoolean("keyboardTwoRows") else null,
                    haptics = if (o.has("haptics")) o.optBoolean("haptics") else null,
                    keyboardKeyOrder = (0 until (o.optJSONArray("keyboardKeyOrder")?.length() ?: 0)).map { k ->
                        o.optJSONArray("keyboardKeyOrder")!!.optString(k)
                    },
                    glassEnabled = if (o.has("glassEnabled")) o.optBoolean("glassEnabled") else null,
                    glassDim = if (o.has("glassDim")) o.optBoolean("glassDim") else null,
                    terminalFollowApp = if (o.has("terminalFollowApp")) o.optBoolean("terminalFollowApp") else null,
                    dynamicColor = if (o.has("dynamicColor")) o.optBoolean("dynamicColor") else null,
                )
            },
            identities = (0 until (root.optJSONArray("identities")?.length() ?: 0)).map { i ->
                val o = root.optJSONArray("identities")!!.getJSONObject(i)
                BackupIdentity(
                    name = o.optString("name"),
                    keyType = o.optString("keyType"),
                    publicKey = o.optString("publicKey"),
                    fingerprint = o.optString("fingerprint"),
                    privateKey = o.optString("privateKey"),
                    passphrase = o.optString("passphrase"),
                )
            },
            authIdentities = (0 until (root.optJSONArray("authIdentities")?.length() ?: 0)).map { i ->
                val o = root.optJSONArray("authIdentities")!!.getJSONObject(i)
                BackupAuthIdentity(
                    name = o.optString("name"),
                    username = o.optString("username"),
                    method = o.optString("method", "KEY"),
                    keyName = o.optString("keyName"),
                    certName = o.optString("certName"),
                    passwordName = o.optString("passwordName"),
                )
            },
            certificates = (0 until (root.optJSONArray("certificates")?.length() ?: 0)).map { i ->
                val o = root.optJSONArray("certificates")!!.getJSONObject(i)
                BackupCert(
                    name = o.optString("name"),
                    certPublicKey = o.optString("certPublicKey"),
                    keyName = o.optString("keyName"),
                    keyType = o.optString("keyType"),
                    principals = o.optString("principals"),
                    validAfter = o.optLong("validAfter", 0L),
                    validBefore = o.optLong("validBefore", 0L),
                    fingerprint = o.optString("fingerprint"),
                )
            },
            passwords = (0 until (root.optJSONArray("passwords")?.length() ?: 0)).map { i ->
                val o = root.optJSONArray("passwords")!!.getJSONObject(i)
                BackupPassword(
                    name = o.optString("name"),
                    username = o.optString("username"),
                    password = o.optString("password"),
                )
            },
        )
    }
}
