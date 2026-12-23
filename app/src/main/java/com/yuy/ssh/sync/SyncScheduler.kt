package com.yuy.ssh.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import androidx.room.InvalidationTracker
import com.yuy.ssh.data.db.AppDatabase
import com.yuy.ssh.data.settings.AppSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 6B 自动同步调度：
 * - 启动时触发一次（应用进程启动 / 回到前台）；
 * - 本地数据或设置改动 → 防抖（4.5s）后触发，连续改多处只同步一次；
 * - 网络恢复（ConnectivityManager 回调）→ 触发，补做离线时没传上去的改动；
 * - 应用自身导入合并结果时会静默（[SyncManager.suppressAutoUntil]），避免自己触发自己。
 */
@OptIn(FlowPreview::class)
@Singleton
class SyncScheduler @Inject constructor(
    private val sync: SyncManager,
    private val db: AppDatabase,
    private val appSettings: AppSettings,
    @ApplicationContext private val context: Context,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val trigger = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
    @Volatile private var started = false

    fun start() {
        if (started) return
        started = true
        scope.launch {
            trigger.debounce(DEBOUNCE_MS).collect {
                if (sync.autoSync && sync.isConfigured()) sync.sync()
            }
        }
        // 同步范围内的表发生任何增删改
        val observer = object : InvalidationTracker.Observer(SYNC_TABLES) {
            override fun onInvalidated(tables: Set<String>) { notifyChanged() }
        }
        runCatching { db.invalidationTracker.addObserver(observer) }
        // 设置变化（主题、终端、键盘等）
        scope.launch {
            appSettings.syncWatchFlows.forEach { flow ->
                launch { flow.collect { notifyChanged() } }
            }
        }
        // 网络恢复 → 补同步
        runCatching {
            val cm = context.getSystemService(ConnectivityManager::class.java)
            cm?.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) { notifyChanged() }
            })
        }
        // 启动同步
        notifyChanged()
    }

    /** 回到前台时调用：如果之前离线/被跳过，这里会补一次（防抖后）。 */
    fun onForeground() { notifyChanged() }

    fun notifyChanged() {
        if (System.currentTimeMillis() < SyncManager.suppressAutoUntil) return
        trigger.tryEmit(Unit)
    }

    companion object {
        const val DEBOUNCE_MS = 4_500L
        val SYNC_TABLES = arrayOf(
            "connections", "snippets", "known_hosts", "proxies", "port_forwards",
            "identities", "auth_identities", "certificates", "password_entries",
        )
    }
}
