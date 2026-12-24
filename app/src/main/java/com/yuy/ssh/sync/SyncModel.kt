package com.yuy.ssh.sync

import com.yuy.ssh.backup.BackupCodec
import com.yuy.ssh.backup.BackupData
import org.json.JSONArray
import org.json.JSONObject

/** 墓碑：某类条目按 key 被删除过（用于把删除同步到其他设备，防止旧数据「复活」）。 */
data class Tombstone(val kind: String, val key: String, val at: Long)

/** 合并冲突：同一项两边都改了（或一边删一边改），不静默覆盖，交给用户选。 */
data class SyncConflict(val kind: String, val key: String, val reason: String) {
    fun label(): String = SyncKinds.label(kind) + "「" + SyncKinds.displayKey(kind, key) + "」· " + reason
}

object SyncKinds {
    const val CONNECTION = "connection"
    const val SNIPPET = "snippet"
    const val KNOWN_HOST = "knownHost"
    const val PROXY = "proxy"
    const val PORT_FORWARD = "portForward"
    const val IDENTITY = "identity"
    const val AUTH_IDENTITY = "authIdentity"
    const val CERTIFICATE = "certificate"
    const val PASSWORD = "password"
    /** 1.13：分组（名称 + 手动顺序）。 */
    const val GROUP = "group"

    val ALL = listOf(
        CONNECTION, GROUP, SNIPPET, KNOWN_HOST, PROXY, PORT_FORWARD,
        IDENTITY, AUTH_IDENTITY, CERTIFICATE, PASSWORD,
    )

    /** BackupCodec 的 JSON 字段名。 */
    fun jsonKey(kind: String): String = when (kind) {
        CONNECTION -> "connections"
        SNIPPET -> "snippets"
        KNOWN_HOST -> "knownHosts"
        PROXY -> "proxies"
        PORT_FORWARD -> "portForwards"
        IDENTITY -> "identities"
        AUTH_IDENTITY -> "authIdentities"
        CERTIFICATE -> "certificates"
        PASSWORD -> "passwords"
        GROUP -> "groups"
        else -> error("unknown kind $kind")
    }

    fun label(kind: String): String = when (kind) {
        CONNECTION -> "主机"
        SNIPPET -> "片段"
        KNOWN_HOST -> "已知主机"
        PROXY -> "代理"
        PORT_FORWARD -> "端口转发"
        IDENTITY -> "密钥"
        AUTH_IDENTITY -> "身份"
        CERTIFICATE -> "证书"
        PASSWORD -> "密码"
        GROUP -> "分组"
        else -> kind
    }

    /** 条目的稳定 key（按名字/自然主键；不依赖自增 id）。 */
    fun itemKey(kind: String, o: JSONObject): String = when (kind) {
        CONNECTION, GROUP, PROXY, IDENTITY, AUTH_IDENTITY, CERTIFICATE, PASSWORD -> o.optString("name")
        SNIPPET -> o.optString("category") + "\u0000" + o.optString("title")
        KNOWN_HOST -> o.optString("host") + ":" + o.optInt("port") + ":" + o.optString("keyType")
        PORT_FORWARD -> listOf("connectionName", "type", "bindHost", "bindPort", "destHost", "destPort")
            .joinToString("|") { o.optString(it) }
        else -> error("unknown kind $kind")
    }

    fun displayKey(kind: String, key: String): String = key.replace("\u0000", " / ")
}

/**
 * 规范 JSON 字符串（对象 key 排序、无空白）。Android 的 org.json.JSONObject 没有实现 equals，
 * 所以比较条目是否相同一律用规范串，而不是对象本身。
 */
object JsonCanon {
    fun of(o: JSONObject): String {
        val sb = StringBuilder("{")
        val keys = o.keys().asSequence().toList().sorted()
        keys.forEachIndexed { i, k ->
            if (i > 0) sb.append(',')
            sb.append(JSONObject.quote(k)).append(':').append(valueOf(o.get(k)))
        }
        return sb.append('}').toString()
    }

    private fun valueOf(v: Any?): String = when (v) {
        is JSONObject -> of(v)
        is JSONArray -> "[" + (0 until v.length()).joinToString(",") { valueOf(v.get(it)) } + "]"
        is String -> JSONObject.quote(v)
        is Number, is Boolean -> v.toString()
        JSONObject.NULL -> "null"
        else -> JSONObject.quote(v.toString())
    }
}

/** 快照：kind → (itemKey → 条目规范 JSON 串)，外加 settings（规范 JSON 串）。 */
class SyncSnapshot(
    val items: Map<String, Map<String, String>>,
    val settings: String?,
) {
    companion object {
        fun from(data: BackupData): SyncSnapshot = fromJson(JSONObject(BackupCodec.encode(data)))

        fun fromJson(root: JSONObject): SyncSnapshot {
            val map = LinkedHashMap<String, LinkedHashMap<String, String>>()
            for (kind in SyncKinds.ALL) {
                val arr = root.optJSONArray(SyncKinds.jsonKey(kind)) ?: JSONArray()
                val m = LinkedHashMap<String, String>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    m[SyncKinds.itemKey(kind, o)] = JsonCanon.of(o)
                }
                map[kind] = m
            }
            val st = root.optJSONObject("settings")
            return SyncSnapshot(map, st?.let { JsonCanon.of(it) })
        }
    }
}

/** 同步载荷（明文，上传前用同步密码加密）。服务器只看到密文。 */
data class SyncPayload(
    val schema: Int = 1,
    val syncVersion: Long = 0,
    val deviceId: String = "",
    val updatedAt: Long = 0,
    val data: BackupData,
    val tombstones: List<Tombstone> = emptyList(),
)

object SyncCodec {
    fun encode(p: SyncPayload): String {
        val root = JSONObject()
        root.put("schema", p.schema)
        root.put("syncVersion", p.syncVersion)
        root.put("deviceId", p.deviceId)
        root.put("updatedAt", p.updatedAt)
        root.put("data", JSONObject(BackupCodec.encode(p.data)))
        val arr = JSONArray()
        for (t in p.tombstones) {
            arr.put(JSONObject().put("kind", t.kind).put("key", t.key).put("at", t.at))
        }
        root.put("tombstones", arr)
        return root.toString()
    }

    fun decode(json: String): SyncPayload {
        val root = JSONObject(json)
        val data = BackupCodec.decode(root.optJSONObject("data")?.toString() ?: "{}")
        val tarr = root.optJSONArray("tombstones") ?: JSONArray()
        val tombs = (0 until tarr.length()).mapNotNull { i ->
            val o = tarr.optJSONObject(i) ?: return@mapNotNull null
            Tombstone(o.optString("kind"), o.optString("key"), o.optLong("at"))
        }
        return SyncPayload(
            schema = root.optInt("schema", 1),
            syncVersion = root.optLong("syncVersion", 0),
            deviceId = root.optString("deviceId"),
            updatedAt = root.optLong("updatedAt", 0),
            data = data,
            tombstones = tombs,
        )
    }
}

data class MergeResult(
    val data: BackupData,
    /** 合并后的数据是否与本地不同（不同 → 需要应用到本地）。 */
    val localChanged: Boolean,
    val tombstones: List<Tombstone>,
    val conflicts: List<SyncConflict>,
)

/**
 * 6B：三路合并（base = 上次同步成功的快照，local = 本机当前，remote = 服务器上最新）。
 *
 * 规则（按条目 key）：
 * - 两边相同 → 保留；
 * - 只有一边相对 base 变了 → 用变了的那边（删除也按「变了」传播，所以删掉的主机不会被旧设备复活）；
 * - 两边都变了且不同（含一边删一边改）→ 冲突，不自动决定，返回给用户选（本地覆盖 / 远程覆盖 / 保留两份）；
 * - 例外（1.13）：主机/分组的「只差 sortOrder（手动顺序）」的冲突 → 按同步版本后写胜出，取远程（服务器上的版本比 base 新），不弹冲突；
 *   删除仍按墓碑/一边删除规则，旧设备不会复活被删条目；
 * - 墓碑：记录删除，合并后仍存在同名条目的墓碑会被丢弃（重新创建同一台主机视为新意图）；
 * - 设置：按字段三路合并，两边都改同一字段时以本地为准（不弹冲突，避免调个主题也弹窗）。
 */
object SyncMerge {
    private const val TOMBSTONE_MAX_AGE_MS = 90L * 24 * 3600 * 1000

    /** base 有而 local 没有的条目 = 本地删除 → 墓碑（at = now）。 */
    fun localDeletions(base: SyncSnapshot?, local: SyncSnapshot, now: Long): List<Tombstone> {
        if (base == null) return emptyList()
        val out = ArrayList<Tombstone>()
        for (kind in SyncKinds.ALL) {
            val b = base.items[kind].orEmpty()
            val l = local.items[kind].orEmpty()
            for (k in b.keys) if (k !in l) out += Tombstone(kind, k, now)
        }
        return out
    }

    fun merge(
        base: SyncSnapshot?,
        baseTombstones: List<Tombstone>,
        local: SyncSnapshot,
        localTombstones: List<Tombstone>,
        remote: SyncSnapshot,
        remoteTombstones: List<Tombstone>,
        remoteUpdatedAt: Long,
        now: Long,
    ): MergeResult {
        val tombMap = HashMap<String, Tombstone>()
        fun addTomb(t: Tombstone) {
            val k = t.kind + "\u0000" + t.key
            val cur = tombMap[k]
            if (cur == null || t.at > cur.at) tombMap[k] = t
        }
        baseTombstones.forEach(::addTomb)
        localTombstones.forEach(::addTomb)
        remoteTombstones.forEach(::addTomb)
        // 兼容没写墓碑的旧端：base 有、remote 没有 → 视为远程删除
        if (base != null) {
            for (kind in SyncKinds.ALL) {
                val b = base.items[kind].orEmpty()
                val r = remote.items[kind].orEmpty()
                for (k in b.keys) if (k !in r) addTomb(Tombstone(kind, k, remoteUpdatedAt))
            }
        }

        val merged = LinkedHashMap<String, LinkedHashMap<String, String>>()
        val conflicts = ArrayList<SyncConflict>()
        for (kind in SyncKinds.ALL) {
            val b = base?.items?.get(kind).orEmpty()
            val l = local.items[kind].orEmpty()
            val r = remote.items[kind].orEmpty()
            val keys = LinkedHashSet<String>()
            keys += b.keys; keys += l.keys; keys += r.keys
            val out = LinkedHashMap<String, String>()
            for (key in keys) {
                val bv = b[key]
                val lv = l[key]
                val rv = r[key]
                val res: String? = when {
                    lv == rv -> lv
                    lv == bv -> rv
                    rv == bv -> lv
                    else -> {
                        val orderOnly = lv != null && rv != null && bv != null &&
                            (kind == SyncKinds.CONNECTION || kind == SyncKinds.GROUP) &&
                            stripOrder(lv) == stripOrder(rv) && stripOrder(lv) == stripOrder(bv)
                        if (orderOnly) {
                            // 顺序冲突：后写胜出（远程 payload 的 syncVersion 比 base 新）
                            rv
                        } else {
                            conflicts += SyncConflict(
                                kind, key,
                                when {
                                    lv == null -> "本地删除，远程有改动"
                                    rv == null -> "远程删除，本地有改动"
                                    else -> "两边都修改"
                                },
                            )
                            null
                        }
                    }
                }
                if (res != null) out[key] = res
            }
            merged[kind] = out
        }

        val mergedSettings = mergeSettings(base?.settings, local.settings, remote.settings)
        val mergedSettingsCanon = mergedSettings?.let { JsonCanon.of(it) }
        val tombstones = tombMap.values
            .filter { t -> merged[t.kind]?.containsKey(t.key) != true }
            .filter { t -> now - t.at <= TOMBSTONE_MAX_AGE_MS }
            .sortedWith(compareBy({ it.kind }, { it.key }))

        val data = toBackupData(merged, mergedSettings)
        val localChanged = !sameSnapshot(local, SyncSnapshot(merged, mergedSettingsCanon))
        return MergeResult(data, localChanged, tombstones, conflicts)
    }

    /** 去掉 sortOrder 后的规范串：用于判断冲突是否「只差手动顺序」。 */
    private fun stripOrder(canon: String): String {
        val o = runCatching { JSONObject(canon) }.getOrNull() ?: return canon
        o.remove("sortOrder")
        return JsonCanon.of(o)
    }

    fun sameData(a: BackupData, b: BackupData): Boolean =
        sameSnapshot(SyncSnapshot.from(a), SyncSnapshot.from(b))

    fun sameSnapshot(a: SyncSnapshot, b: SyncSnapshot): Boolean {
        if (a.settings != b.settings) return false
        for (kind in SyncKinds.ALL) {
            val am = a.items[kind].orEmpty()
            val bm = b.items[kind].orEmpty()
            if (am.size != bm.size) return false
            for ((k, v) in am) if (bm[k] != v) return false
        }
        return true
    }

    private fun mergeSettings(baseCanon: String?, localCanon: String?, remoteCanon: String?): JSONObject? {
        val base = baseCanon?.let { JSONObject(it) }
        val local = localCanon?.let { JSONObject(it) }
        val remote = remoteCanon?.let { JSONObject(it) }
        if (local == null && remote == null) return null
        val keys = LinkedHashSet<String>()
        base?.keys()?.forEach { keys += it }
        local?.keys()?.forEach { keys += it }
        remote?.keys()?.forEach { keys += it }
        val out = JSONObject()
        for (k in keys) {
            val bv = if (base != null && base.has(k)) base.get(k) else null
            val lv = if (local != null && local.has(k)) local.get(k) else null
            val rv = if (remote != null && remote.has(k)) remote.get(k) else null
            val chosen = when {
                lv == rv -> lv
                lv == bv -> rv
                rv == bv -> lv
                else -> lv // 两边都改同一设置字段 → 以本地为准
            }
            if (chosen != null) out.put(k, chosen)
        }
        return if (out.length() == 0) null else out
    }

    private fun toBackupData(
        items: Map<String, Map<String, String>>,
        settings: JSONObject?,
    ): BackupData {
        val root = JSONObject()
        root.put("version", 4)
        for (kind in SyncKinds.ALL) {
            val arr = JSONArray()
            items[kind]?.values?.forEach { arr.put(JSONObject(it)) }
            root.put(SyncKinds.jsonKey(kind), arr)
        }
        if (settings != null) root.put("settings", settings)
        return BackupCodec.decode(root.toString())
    }
}
