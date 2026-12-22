package com.yuy.ssh.notify

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.yuy.ssh.data.entity.ConnectionEntity
import com.yuy.ssh.data.repo.ConnectionRepository
import com.yuy.ssh.data.settings.AppSettings
import com.yuy.ssh.ui.connections.ExpiryPolicy
import com.yuy.ssh.ui.connections.HostStyle
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/** Local notification when a host is about to expire (opt-in, at most once per day per host). */
@Singleton
class ExpiryReminder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repo: ConnectionRepository,
    private val appSettings: AppSettings,
) {
    private val prefs = context.getSharedPreferences("yuy_expiry_notify", Context.MODE_PRIVATE)

    suspend fun checkAndNotify() {
        if (!appSettings.expiryReminderEnabled.value) return
        val now = System.currentTimeMillis()
        val conns = runCatching { repo.observeConnections().first() }.getOrNull() ?: return
        for (cw in conns) {
            val c = cw.connection
            if (!ExpiryPolicy.shouldNotify(c.expireAt, now)) continue
            val marker = HostStyle.dayString(now) + "@" + c.expireAt
            if (prefs.getString("n_${c.id}", null) == marker) continue
            prefs.edit().putString("n_${c.id}", marker).apply()
            notify(c, now)
        }
    }

    private fun ensureChannel(nm: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "主机到期提醒", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
    }

    private fun notify(c: ConnectionEntity, now: Long) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        ensureChannel(nm)
        val days = HostStyle.daysLeft(c.expireAt, now) ?: 0
        val text = if (days <= 0) "今天到期" else "剩 $days 天（${HostStyle.dayString(c.expireAt ?: 0)}）"
        val n = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("主机即将到期：${c.name.ifBlank { c.host }}")
            .setContentText(text)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(c.id.toInt(), n) }
    }

    private companion object {
        const val CHANNEL_ID = "yuy_expiry"
    }
}
