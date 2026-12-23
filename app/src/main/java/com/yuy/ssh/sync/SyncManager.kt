package com.yuy.ssh.sync

import android.content.SharedPreferences
import com.yuy.ssh.backup.BackupManager
import com.yuy.ssh.backup.PassphraseCrypto
import com.yuy.ssh.data.crypto.SecretsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLException

sealed interface SyncOutcome {
    data object NotConfigured : SyncOutcome
    data object Offline : SyncOutcome
    data object NoChange : SyncOutcome
    data object Uploaded : SyncOutcome
    data object Downloaded : SyncOutcome
    data object Merged : SyncOutcome
    data class Conflict(val conflicts: List<SyncConflict>) : SyncOutcome
    data class Error(val message: String) : SyncOutcome
}

enum class SyncState { IDLE, SYNCING, OK, OFFLINE, CONFLICT, ERROR }

data class SyncStatus(
    val configured: Boolean = false,
    val state: SyncState = SyncState.IDLE,
    val lastSyncAt: Long = 0L,
    val message: String = "",
    /** 有本地改动还没传上去（例如离线时改了东西）→ 下次自动补同步。 */
    val pending: Boolean = false,
    val conflictCount: Int = 0,
)

data class ConflictCopy(val name: String, val savedAt: Long, val sizeBytes: Long)

/** 同步的本地持久化位置（预置项 + 加密 base 快照 + 冲突副本目录）；测试可给每个「设备」独立一份。 */
class SyncStorage(val prefs: SharedPreferences, val baseFile: File) {
    val conflictsDir: File get() = File(baseFile.parentFile ?: File("."), "sync-conflicts")
}

/**
 * 6B WebDAV 同步（端到端加密）。
 *
 * - 载荷 = SyncPayload（整份配置 + 墓碑 + 版本号）→ 用「同步密码」经 PassphraseCrypto
 *   （PBKDF2-HMAC-SHA256 120k 轮 + AES-256-GCM）加密 → PUT 到用户给的 WebDAV 文件 URL。
 *   服务器只拿到 Base64 密文，拿不到主机/密码/私钥明文。
 * - 合并是三路合并（base = 上次同步成功留在本机的加密快照）：只有一边改 → 用改的那边；
 *   两边都改 / 一删一改 → 冲突，不静默覆盖，UI 让用户选：本地覆盖 / 远程覆盖 / 保留两份。
 * - 删除靠墓碑（+ base 差集推导）传播：一台设备删了主机，另一台旧设备同步后也会删掉它，不会复活。
 * - 离线（无网络 / 超时）不弹错、不打扰：状态标为 OFFLINE + pending，等下一次触发（联网 / 启动 / 改动 / 手动）补同步。
 */
@Singleton
class SyncManager @Inject constructor(
    private val backup: BackupManager,
    private val secrets: SecretsStore,
    private val storage: SyncStorage,
) {
    companion object {
        const val DEFAULT_FILE = "yuy-ssh-sync.enc"
        private const val KEY_URL = "url"
        private const val KEY_USER = "username"
        private const val KEY_REMOTE_ALIAS = "remotePassAlias"
        private const val KEY_PASS_ALIAS = "syncPassAlias"
        private const val KEY_AUTO = "auto"
        private const val KEY_DEVICE = "deviceId"
        const val KEY_VERSION = "syncVersion"

        /** 自动同步在应用本地改动（导入合并结果）后短暂静默，避免自己触发自己形成循环。 */
        @Volatile var suppressAutoUntil: Long = 0L
    }

    private val prefs = storage.prefs
    private val baseFile = storage.baseFile
    private val conflictsDir = storage.conflictsDir
    private val mutex = Mutex()

    private val _status = MutableStateFlow(readStatus())
    val status: StateFlow<SyncStatus> = _status.asStateFlow()

    val url: String get() = prefs.getString(KEY_URL, "").orEmpty()
    val username: String get() = prefs.getString(KEY_USER, "").orEmpty()
    val autoSync: Boolean get() = prefs.getBoolean(KEY_AUTO, true)
    val hasSyncPassword: Boolean get() = prefs.getString(KEY_PASS_ALIAS, "").orEmpty().isNotBlank()
    val hasRemotePassword: Boolean get() = prefs.getString(KEY_REMOTE_ALIAS, "").orEmpty().isNotBlank()
    val lastSyncAt: Long get() = prefs.getLong("lastSyncAt", 0L)

    fun isConfigured(): Boolean = url.isNotBlank() && hasSyncPassword

    fun setAuto(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO, enabled).apply()
    }

    /** 清洗 URL：去掉首尾空白；以 / 结尾视为目录 → 自动补默认文件名。 */
    fun normalizeUrl(raw: String): String {
        val u = raw.trim()
        if (u.isEmpty()) return u
        return if (u.endsWith("/")) u + DEFAULT_FILE else u
    }

    suspend fun configure(url: String, username: String, password: String, syncPassword: String) = mutex.withLock {
        val newUrl = normalizeUrl(url)
        val edit = prefs.edit().putString(KEY_URL, newUrl).putString(KEY_USER, username.trim())
        var reset = newUrl != this.url
        if (password.isNotEmpty()) {
            val a = secrets.newAlias()
            secrets.put(a, password)
            edit.putString(KEY_REMOTE_ALIAS, a)
        }
        if (syncPassword.isNotEmpty()) {
            val a = secrets.newAlias()
            secrets.put(a, syncPassword)
            edit.putString(KEY_PASS_ALIAS, a)
            reset = true
        }
        edit.apply()
        if (reset) {
            baseFile.delete()
            prefs.edit().putLong(KEY_VERSION, 0L).putLong("lastSyncAt", 0L).apply()
        }
        updateStatus { it.copy(configured = isConfigured(), pending = it.pending || reset) }
    }

    private fun readStatus(): SyncStatus = SyncStatus(
        configured = isConfigured(),
        state = runCatching { SyncState.valueOf(prefs.getString("state", "IDLE") ?: "IDLE") }.getOrDefault(SyncState.IDLE),
        lastSyncAt = prefs.getLong("lastSyncAt", 0L),
        message = prefs.getString("message", "").orEmpty(),
        pending = prefs.getBoolean("pending", false),
        conflictCount = prefs.getInt("conflictCount", 0),
    )

    private fun updateStatus(block: (SyncStatus) -> SyncStatus) {
        val next = block(_status.value).copy(configured = isConfigured())
        _status.value = next
        prefs.edit()
            .putString("state", next.state.name)
            .putString("message", next.message)
            .putLong("lastSyncAt", next.lastSyncAt)
            .putBoolean("pending", next.pending)
            .putInt("conflictCount", next.conflictCount)
            .apply()
    }

    private fun markOk(message: String, pending: Boolean = false) {
        updateStatus {
            it.copy(state = SyncState.OK, message = message, lastSyncAt = System.currentTimeMillis(), pending = pending, conflictCount = 0)
        }
    }

    private fun markOffline() {
        updateStatus { it.copy(state = SyncState.OFFLINE, message = "离线：稍后自动补同步", pending = true) }
    }

    private fun markConflict(count: Int) {
        updateStatus {
            it.copy(state = SyncState.CONFLICT, message = "冲突：$count 项（未覆盖任何一边）", lastSyncAt = System.currentTimeMillis(), conflictCount = count)
        }
    }

    private fun markError(msg: String) {
        updateStatus { it.copy(state = SyncState.ERROR, message = "失败：$msg", lastSyncAt = System.currentTimeMillis()) }
    }

    private fun deviceId(): String {
        prefs.getString(KEY_DEVICE, null)?.takeIf { it.isNotBlank() }?.let { return it }
        val id = UUID.randomUUID().toString()
        prefs.edit().putString(KEY_DEVICE, id).apply()
        return id
    }

    private suspend fun remotePassword(): String {
        val a = prefs.getString(KEY_REMOTE_ALIAS, "").orEmpty()
        return if (a.isBlank()) "" else secrets.get(a).orEmpty()
    }

    private suspend fun syncPassword(): String {
        val a = prefs.getString(KEY_PASS_ALIAS, "").orEmpty()
        return if (a.isBlank()) "" else secrets.get(a).orEmpty()
    }

    private fun loadBase(pass: String): SyncPayload? {
        if (!baseFile.exists()) return null
        return runCatching { SyncCodec.decode(String(PassphraseCrypto.decrypt(pass, baseFile.readText()), Charsets.UTF_8)) }.getOrNull()
    }

    private fun saveBase(pass: String, payload: SyncPayload) {
        baseFile.writeText(PassphraseCrypto.encrypt(pass, SyncCodec.encode(payload).toByteArray(Charsets.UTF_8)))
        prefs.edit().putLong(KEY_VERSION, payload.syncVersion).apply()
    }

    // ------------------------------------------------------------------ sync

    suspend fun sync(): SyncOutcome = mutex.withLock { withContext(Dispatchers.IO) { doSync() } }

    private suspend fun doSync(): SyncOutcome {
        if (!isConfigured()) {
            updateStatus { it.copy(configured = false, state = SyncState.IDLE, message = "未配置同步", pending = false) }
            return SyncOutcome.NotConfigured
        }
        val pass = syncPassword()
        if (pass.isBlank()) {
            markError("未设置同步密码")
            return SyncOutcome.Error("未设置同步密码")
        }
        updateStatus { it.copy(state = SyncState.SYNCING, message = "同步中…") }
        try {
            val rpw = remotePassword()
            val now = System.currentTimeMillis()
            val localData = backup.snapshotData()
            val localSnap = SyncSnapshot.from(localData)
            val base = loadBase(pass)
            val baseSnap = base?.let { SyncSnapshot.from(it.data) }
            val localTomb = (base?.tombstones ?: emptyList()) + SyncMerge.localDeletions(baseSnap, localSnap, now)

            val remoteEnc = httpGet(rpw)
            if (remoteEnc == null) {
                // 服务器还没有这个文件 → 本机快照作为初始版本上传
                val payload = SyncPayload(
                    syncVersion = (base?.syncVersion ?: 0L) + 1,
                    deviceId = deviceId(),
                    updatedAt = now,
                    data = localData,
                    tombstones = pruneTombstones(localTomb, localSnap),
                )
                httpPut(rpw, encrypt(pass, payload))
                saveBase(pass, payload)
                markOk("已上传（首次同步）")
                return SyncOutcome.Uploaded
            }

            val remotePayload = SyncCodec.decode(String(PassphraseCrypto.decrypt(pass, remoteEnc), Charsets.UTF_8))
            val remoteSnap = SyncSnapshot.from(remotePayload.data)

            val merged = SyncMerge.merge(
                base = baseSnap,
                baseTombstones = base?.tombstones ?: emptyList(),
                local = localSnap,
                localTombstones = localTomb,
                remote = remoteSnap,
                remoteTombstones = remotePayload.tombstones,
                remoteUpdatedAt = remotePayload.updatedAt,
                now = now,
            )
            if (merged.conflicts.isNotEmpty()) {
                markConflict(merged.conflicts.size)
                return SyncOutcome.Conflict(merged.conflicts)
            }

            val remoteDiffers = !SyncMerge.sameData(remotePayload.data, merged.data)
            val tombDiffers = merged.tombstones != remotePayload.tombstones
            if (!merged.localChanged && !remoteDiffers && !tombDiffers) {
                saveBase(pass, remotePayload)
                markOk("无变化")
                return SyncOutcome.NoChange
            }
            if (merged.localChanged) {
                suppressAutoUntil = System.currentTimeMillis() + 4_000
                backup.applySyncSnapshot(merged.data)
            }
            if (remoteDiffers || tombDiffers) {
                val payload = SyncPayload(
                    syncVersion = remotePayload.syncVersion + 1,
                    deviceId = deviceId(),
                    updatedAt = now,
                    data = merged.data,
                    tombstones = merged.tombstones,
                )
                httpPut(rpw, encrypt(pass, payload))
                saveBase(pass, payload)
                suppressAutoUntil = System.currentTimeMillis() + 4_000
                markOk(if (merged.localChanged) "已合并并上传" else "已上传本地改动")
                return if (merged.localChanged) SyncOutcome.Merged else SyncOutcome.Uploaded
            }
            saveBase(pass, remotePayload)
            markOk(if (merged.localChanged) "已拉取远程更新" else "无变化")
            return if (merged.localChanged) SyncOutcome.Downloaded else SyncOutcome.NoChange
        } catch (e: OfflineException) {
            // 断网不打扰：不打错误弹窗，只记状态，等下次触发补同步
            markOffline()
            return SyncOutcome.Offline
        } catch (e: Exception) {
            val msg = describe(e)
            markError(msg)
            return SyncOutcome.Error(msg)
        }
    }

    private fun describe(e: Exception): String = when (e) {
        is HttpAuthException -> e.message ?: "认证失败"
        is SSLException -> "TLS 错误：${e.message ?: e.javaClass.simpleName}"
        else -> e.message ?: e.javaClass.simpleName
    }

    private fun encrypt(pass: String, payload: SyncPayload): String =
        PassphraseCrypto.encrypt(pass, SyncCodec.encode(payload).toByteArray(Charsets.UTF_8))

    private fun pruneTombstones(list: List<Tombstone>, snap: SyncSnapshot): List<Tombstone> {
        val now = System.currentTimeMillis()
        return list.asSequence()
            .filter { snap.items[it.kind]?.containsKey(it.key) != true }
            .filter { now - it.at <= 90L * 24 * 3600 * 1000 }
            .distinctBy { it.kind + "\u0000" + it.key }
            .sortedWith(compareBy({ it.kind }, { it.key }))
            .toList()
    }

    // ------------------------------------------------------ conflict resolution

    /** 冲突：用本地覆盖远程（上传本地快照为新版本；远程的墓碑里与本地仍存在的条目冲突者被丢弃）。 */
    suspend fun resolveLocalWins(): SyncOutcome = mutex.withLock { withContext(Dispatchers.IO) {
        try {
            val pass = syncPassword()
            if (pass.isBlank()) return@withContext SyncOutcome.Error("未设置同步密码")
            val rpw = remotePassword()
            val remoteEnc = httpGet(rpw) ?: return@withContext SyncOutcome.Error("服务器上没有同步文件")
            val remotePayload = SyncCodec.decode(String(PassphraseCrypto.decrypt(pass, remoteEnc), Charsets.UTF_8))
            val now = System.currentTimeMillis()
            val localData = backup.snapshotData()
            val localSnap = SyncSnapshot.from(localData)
            val base = loadBase(pass)
            val baseSnap = base?.let { SyncSnapshot.from(it.data) }
            val tombs = pruneTombstones(
                (base?.tombstones ?: emptyList()) + SyncMerge.localDeletions(baseSnap, localSnap, now) + remotePayload.tombstones,
                localSnap,
            )
            val payload = SyncPayload(syncVersion = remotePayload.syncVersion + 1, deviceId = deviceId(), updatedAt = now, data = localData, tombstones = tombs)
            httpPut(rpw, encrypt(pass, payload))
            saveBase(pass, payload)
            markOk("冲突：已用本地覆盖远程")
            SyncOutcome.Uploaded
        } catch (e: OfflineException) {
            markOffline(); SyncOutcome.Offline
        } catch (e: Exception) {
            val msg = describe(e); markError(msg); SyncOutcome.Error(msg)
        }
    } }

    /** 冲突：用远程覆盖本地（应用服务器版本）。 */
    suspend fun resolveRemoteWins(): SyncOutcome = mutex.withLock { withContext(Dispatchers.IO) {
        try {
            val pass = syncPassword()
            if (pass.isBlank()) return@withContext SyncOutcome.Error("未设置同步密码")
            val remoteEnc = httpGet(remotePassword()) ?: return@withContext SyncOutcome.Error("服务器上没有同步文件")
            val remotePayload = SyncCodec.decode(String(PassphraseCrypto.decrypt(pass, remoteEnc), Charsets.UTF_8))
            suppressAutoUntil = System.currentTimeMillis() + 4_000
            backup.applySyncSnapshot(remotePayload.data)
            saveBase(pass, remotePayload)
            markOk("冲突：已采用远程版本")
            SyncOutcome.Downloaded
        } catch (e: OfflineException) {
            markOffline(); SyncOutcome.Offline
        } catch (e: Exception) {
            val msg = describe(e); markError(msg); SyncOutcome.Error(msg)
        }
    } }

    /** 冲突：保留两份 — 本地快照另存为加密副本（可在同步页恢复），本地改用远程版本。 */
    suspend fun resolveKeepBoth(): SyncOutcome = mutex.withLock { withContext(Dispatchers.IO) {
        try {
            val pass = syncPassword()
            if (pass.isBlank()) return@withContext SyncOutcome.Error("未设置同步密码")
            val remoteEnc = httpGet(remotePassword()) ?: return@withContext SyncOutcome.Error("服务器上没有同步文件")
            val remotePayload = SyncCodec.decode(String(PassphraseCrypto.decrypt(pass, remoteEnc), Charsets.UTF_8))
            val now = System.currentTimeMillis()
            val localData = backup.snapshotData()
            val localSnap = SyncSnapshot.from(localData)
            val base = loadBase(pass)
            val baseSnap = base?.let { SyncSnapshot.from(it.data) }
            val tombs = pruneTombstones((base?.tombstones ?: emptyList()) + SyncMerge.localDeletions(baseSnap, localSnap, now), localSnap)
            val localPayload = SyncPayload(syncVersion = remotePayload.syncVersion, deviceId = deviceId(), updatedAt = now, data = localData, tombstones = tombs)
            val name = saveConflictCopy(pass, localPayload)
            suppressAutoUntil = System.currentTimeMillis() + 4_000
            backup.applySyncSnapshot(remotePayload.data)
            saveBase(pass, remotePayload)
            markOk("冲突：本地副本已另存（$name），已采用远程版本")
            SyncOutcome.Downloaded
        } catch (e: OfflineException) {
            markOffline(); SyncOutcome.Offline
        } catch (e: Exception) {
            val msg = describe(e); markError(msg); SyncOutcome.Error(msg)
        }
    } }

    private fun saveConflictCopy(pass: String, payload: SyncPayload): String {
        conflictsDir.mkdirs()
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        var name = "conflict-$stamp-local.enc"
        var n = 1
        while (File(conflictsDir, name).exists()) {
            name = "conflict-$stamp-$n-local.enc"
            n++
        }
        File(conflictsDir, name).writeText(PassphraseCrypto.encrypt(pass, SyncCodec.encode(payload).toByteArray(Charsets.UTF_8)))
        return name
    }

    fun listConflictCopies(): List<ConflictCopy> {
        val files = conflictsDir.listFiles { f -> f.isFile && f.name.endsWith(".enc") } ?: return emptyList()
        return files.sortedByDescending { it.lastModified() }
            .map { ConflictCopy(it.name, it.lastModified(), it.length()) }
    }

    /** 恢复某个冲突副本：把它的数据应用到本地（下次同步会把这份本地副本上传）。 */
    suspend fun restoreConflictCopy(name: String): Boolean = mutex.withLock { withContext(Dispatchers.IO) {
        try {
            val f = File(conflictsDir, name)
            if (!f.isFile) return@withContext false
            val pass = syncPassword()
            if (pass.isBlank()) return@withContext false
            val payload = SyncCodec.decode(String(PassphraseCrypto.decrypt(pass, f.readText()), Charsets.UTF_8))
            suppressAutoUntil = System.currentTimeMillis() + 4_000
            backup.applySyncSnapshot(payload.data)
            updateStatus { it.copy(state = SyncState.OK, message = "已恢复本地副本 $name（下次同步将上传）", pending = true, conflictCount = 0) }
            true
        } catch (e: Exception) {
            false
        }
    } }

    // ------------------------------------------------------------ WebDAV HTTP

    private class OfflineException(cause: Throwable) : Exception(cause.message, cause)
    private class HttpAuthException(message: String) : Exception(message)

    private fun open(method: String, pw: String): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 15_000
        c.readTimeout = 20_000
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", "YUY-SSH-Sync/1")
        if (username.isNotBlank()) {
            val token = Base64.getEncoder().encodeToString((username + ":" + pw).toByteArray(Charsets.UTF_8))
            c.setRequestProperty("Authorization", "Basic $token")
        }
        return c
    }

    private fun mapIo(e: IOException): Exception =
        when (e) {
            is SSLException -> IllegalStateException("TLS 错误：${e.message ?: "证书或协议不被接受"}")
            is UnknownHostException, is ConnectException, is SocketTimeoutException, is NoRouteToHostException ->
                OfflineException(e)
            else -> OfflineException(e)
        }

    /** 读远程密文；服务器上没有文件（404/空文件）→ null。 */
    private fun httpGet(pw: String): String? {
        val c = open("GET", pw)
        try {
            c.setRequestProperty("Accept", "text/plain, */*")
            val code = try { c.responseCode } catch (e: IOException) { throw mapIo(e) }
            when {
                code == 404 || code == 409 -> return null
                code == 401 || code == 403 -> throw HttpAuthException("认证失败（HTTP $code）：检查 WebDAV 用户名/密码")
                code !in 200..299 -> throw IllegalStateException("GET 失败：HTTP $code")
            }
            val body = try {
                c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } catch (e: IOException) { throw mapIo(e) }
            return body.trim().ifEmpty { null }
        } finally { c.disconnect() }
    }

    private fun httpPut(pw: String, ciphertext: String) {
        val c = open("PUT", pw)
        try {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "text/plain; charset=utf-8")
            try {
                c.outputStream.use { it.write(ciphertext.toByteArray(Charsets.UTF_8)) }
            } catch (e: IOException) { throw mapIo(e) }
            val code = try { c.responseCode } catch (e: IOException) { throw mapIo(e) }
            when {
                code in 200..299 -> Unit
                code == 401 || code == 403 -> throw HttpAuthException("认证失败（HTTP $code）：检查 WebDAV 用户名/密码")
                code == 409 -> throw IllegalStateException("PUT 失败：HTTP 409（目录不存在，先在 WebDAV 里建好文件夹）")
                else -> throw IllegalStateException("PUT 失败：HTTP $code")
            }
        } finally { c.disconnect() }
    }
}
