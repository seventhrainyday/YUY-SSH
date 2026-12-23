package com.yuy.ssh.session

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.yuy.ssh.service.TransferService
import com.yuy.ssh.ssh.SftpCancelledException
import com.yuy.ssh.ssh.SftpException
import com.yuy.ssh.ssh.SftpSession
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

enum class TransferState { QUEUED, RUNNING, DONE, FAILED, CANCELED, INTERRUPTED }
enum class TransferDirection { UPLOAD, DOWNLOAD }

data class TransferUi(
    val id: Long,
    val name: String,
    val direction: TransferDirection,
    val remotePath: String,
    val totalBytes: Long,
    val transferredBytes: Long,
    val state: TransferState,
    val error: String? = null,
    val speedBps: Long = 0,
    val etaSeconds: Long? = null,
)

/**
 * App-scoped transfer queue for SFTP uploads/downloads. Runs on its own scope so a
 * transfer keeps going when the user navigates away; supports progress, speed, ETA,
 * cancel and retry.
 */
@Singleton
class SftpTransferManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sftpManager: SftpManager,
) {
    private class Task(
        val id: Long,
        val connectionId: Long,
        val name: String,
        val direction: TransferDirection,
        val remotePath: String,
        val uri: Uri,
        var total: Long,
        val onFinished: ((TransferState) -> Unit)? = null,
    ) {
        @Volatile var transferred: Long = 0
        @Volatile var state: TransferState = TransferState.QUEUED
        @Volatile var error: String? = null
        @Volatile var cancel: Boolean = false
        @Volatile var speed: Long = 0
        @Volatile var eta: Long? = null
        @Volatile var lastPublishAt: Long = 0
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = Channel<Long>(Channel.UNLIMITED)
    private val lock = Any()
    private val tasks = LinkedHashMap<Long, Task>()
    private var nextId = 1L
    @Volatile private var lastPersistAt = 0L
    @Volatile private var lastSvcAt = 0L

    private val _items = MutableStateFlow<List<TransferUi>>(emptyList())
    val items: StateFlow<List<TransferUi>> = _items.asStateFlow()

    init {
        instance = this
        loadPersisted()
        scope.launch {
            for (id in queue) runTask(id)
        }
    }

    private fun prefs() = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Persist unfinished tasks so a process restart can show them as "interrupted, retryable". */
    private fun persist() {
        val arr = org.json.JSONArray()
        synchronized(lock) {
            for (t in tasks.values) {
                if (t.state == TransferState.DONE || t.state == TransferState.CANCELED) continue
                arr.put(org.json.JSONObject().apply {
                    put("id", t.id)
                    put("connectionId", t.connectionId)
                    put("name", t.name)
                    put("direction", t.direction.name)
                    put("remotePath", t.remotePath)
                    put("uri", t.uri.toString())
                    put("total", t.total)
                })
            }
        }
        prefs().edit().putString(KEY_QUEUE, arr.toString()).apply()
    }

    private fun loadPersisted() {
        val raw = prefs().getString(KEY_QUEUE, null) ?: return
        runCatching {
            val arr = org.json.JSONArray(raw)
            synchronized(lock) {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val id = o.optLong("id")
                    if (id <= 0) continue
                    val t = Task(
                        id = id,
                        connectionId = o.optLong("connectionId"),
                        name = o.optString("name"),
                        direction = runCatching { TransferDirection.valueOf(o.optString("direction")) }
                            .getOrDefault(TransferDirection.UPLOAD),
                        remotePath = o.optString("remotePath"),
                        uri = Uri.parse(o.optString("uri")),
                        total = o.optLong("total"),
                    )
                    // whatever was queued/running when the process died is now interrupted
                    t.state = TransferState.INTERRUPTED
                    t.error = "已中断，可重试"
                    tasks[t.id] = t
                    if (t.id >= nextId) nextId = t.id + 1
                }
            }
            publish()
        }
    }

    private fun updateService() {
        val running = synchronized(lock) { tasks.values.firstOrNull { it.state == TransferState.RUNNING } }
        val queued = synchronized(lock) { tasks.values.count { it.state == TransferState.QUEUED } }
        if (running != null) {
            val pct = if (running.total > 0) (running.transferred * 100 / running.total).toInt().coerceIn(0, 100) else 0
            val arrow = if (running.direction == TransferDirection.UPLOAD) "↑" else "↓"
            TransferService.update(context, "$arrow ${running.name}", pct, running.id)
        } else if (queued > 0) {
            TransferService.update(context, "SFTP 队列：$queued 个任务", 0, -1L)
        } else {
            TransferService.stop(context)
        }
    }

    companion object {
        @Volatile var instance: SftpTransferManager? = null
        private const val PREFS = "yuy_transfer_queue"
        private const val KEY_QUEUE = "queue"
    }

    fun enqueueUpload(
        connectionId: Long,
        remotePath: String,
        uri: Uri,
        onFinished: ((TransferState) -> Unit)? = null,
    ) {
        val (name, size) = queryMeta(uri)
        val t = synchronized(lock) {
            Task(nextId++, connectionId, name, TransferDirection.UPLOAD, remotePath, uri, size, onFinished)
                .also { tasks[it.id] = it }
        }
        publish()
        queue.trySend(t.id)
    }

    fun enqueueDownload(
        connectionId: Long,
        remotePath: String,
        uri: Uri,
        onFinished: ((TransferState) -> Unit)? = null,
    ) {
        val name = remotePath.substringAfterLast('/').ifEmpty { "download" }
        val t = synchronized(lock) {
            Task(nextId++, connectionId, name, TransferDirection.DOWNLOAD, remotePath, uri, -1, onFinished)
                .also { tasks[it.id] = it }
        }
        publish()
        queue.trySend(t.id)
    }

    fun cancel(id: Long) {
        synchronized(lock) {
            val t = tasks[id] ?: return
            when (t.state) {
                TransferState.RUNNING -> t.cancel = true
                TransferState.QUEUED -> t.state = TransferState.CANCELED
                else -> Unit
            }
        }
        publish()
    }

    fun retry(id: Long) {
        synchronized(lock) {
            val t = tasks[id] ?: return
            if (t.state == TransferState.FAILED || t.state == TransferState.CANCELED || t.state == TransferState.INTERRUPTED) {
                t.state = TransferState.QUEUED
                t.error = null
                t.transferred = 0
                t.speed = 0
                t.eta = null
                t.cancel = false
            }
        }
        publish()
        queue.trySend(id)
    }

    fun remove(id: Long) {
        synchronized(lock) {
            val t = tasks[id]
            if (t != null) {
                if (t.state == TransferState.RUNNING) t.cancel = true
                tasks.remove(id)
            }
        }
        publish()
    }

    fun clearFinished() {
        synchronized(lock) {
            val ids = tasks.values
                .filter { it.state == TransferState.DONE || it.state == TransferState.CANCELED || it.state == TransferState.FAILED }
                .map { it.id }
            ids.forEach { tasks.remove(it) }
        }
        publish()
    }

    private fun queryMeta(uri: Uri): Pair<String, Long> {
        var name = "upload.bin"
        var size = -1L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null, null, null,
            )?.use { c ->
                if (c.moveToFirst()) {
                    val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (ni >= 0) c.getString(ni)?.let { name = it }
                    val si = c.getColumnIndex(OpenableColumns.SIZE)
                    if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
                }
            }
        }
        return name to size
    }

    private fun publish() {
        _items.value = synchronized(lock) {
            tasks.values.map {
                TransferUi(
                    id = it.id,
                    name = it.name,
                    direction = it.direction,
                    remotePath = it.remotePath,
                    totalBytes = it.total,
                    transferredBytes = it.transferred,
                    state = it.state,
                    error = it.error,
                    speedBps = it.speed,
                    etaSeconds = it.eta,
                )
            }
        }
        val now = System.currentTimeMillis()
        if (now - lastPersistAt > 1000) {
            lastPersistAt = now
            persist()
        }
        if (now - lastSvcAt > 500) {
            lastSvcAt = now
            updateService()
        }
    }

    private suspend fun runTask(id: Long) {
        val t = synchronized(lock) { tasks[id] } ?: return
        if (t.state == TransferState.CANCELED) return
        t.state = TransferState.RUNNING
        t.error = null
        t.cancel = false
        publish()

        var session: SftpSession? = null
        try {
            session = sftpManager.acquire(t.connectionId)
            if (t.direction == TransferDirection.DOWNLOAD) {
                t.total = runCatching { session.stat(t.remotePath).size }.getOrDefault(t.total)
            }
            val startedAt = System.currentTimeMillis()
            val onProgress: (Long, Long) -> Boolean = { done, total ->
                t.transferred = done
                if (total > 0) t.total = total
                val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(1) / 1000.0
                t.speed = (done / elapsed).toLong()
                t.eta = if (t.total > 0 && t.speed > 0) (t.total - done).coerceAtLeast(0) / t.speed else null
                val now = System.currentTimeMillis()
                if (now - t.lastPublishAt >= 100) {
                    t.lastPublishAt = now
                    publish()
                }
                !t.cancel
            }

            when (t.direction) {
                TransferDirection.UPLOAD -> {
                    val input = context.contentResolver.openInputStream(t.uri) ?: error("无法读取所选文件")
                    input.use { session.upload(t.remotePath, it, t.total, onProgress) }
                    val written = session.stat(t.remotePath).size
                    if (t.total > 0 && written != t.total) {
                        error("写入后校验失败：服务器 $written 字节 ≠ 源 ${t.total} 字节")
                    }
                }
                TransferDirection.DOWNLOAD -> {
                    val out = context.contentResolver.openOutputStream(t.uri) ?: error("无法写入所选文件")
                    out.use { session.download(t.remotePath, it, onProgress) }
                }
            }
            t.state = TransferState.DONE
            t.transferred = t.total.coerceAtLeast(t.transferred)
            publish()
        } catch (e: SftpCancelledException) {
            t.state = TransferState.CANCELED
            publish()
        } catch (e: Throwable) {
            t.state = TransferState.FAILED
            t.error = (e as? SftpException)?.message ?: e.message ?: e.javaClass.simpleName
            publish()
        } finally {
            session?.let { sftpManager.release(t.connectionId) }
            // 6D: 完成回调（用于「移动」在传输成功后删源）；异常不外抛
            runCatching { t.onFinished?.invoke(t.state) }
        }
    }
}
