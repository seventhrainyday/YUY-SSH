package com.yuy.ssh.notify

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.yuy.ssh.MainActivity
import com.yuy.ssh.data.entity.ConnectionEntity
import com.yuy.ssh.ui.connections.ExpiryPolicy
import com.yuy.ssh.ui.connections.HostStyle

/**
 * Builds the expiry notification (tapping it opens the host detail page).
 * Dedup: at most one notification per host per day (SharedPreferences marker).
 */
object ExpiryNotifier {
    private const val PREFS = "yuy_expiry_notify"
    private const val CHANNEL_ID = "yuy_expiry"

    /** Returns how many notifications were actually posted. */
    suspend fun checkAndNotify(context: Context, connections: List<ConnectionEntity>): Int {
        val now = System.currentTimeMillis()
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        var sent = 0
        for (c in connections) {
            if (!ExpiryPolicy.shouldNotify(c.expireAt, now)) continue
            val marker = HostStyle.dayString(now) + "@" + c.expireAt
            if (prefs.getString("n_${c.id}", null) == marker) continue
            prefs.edit().putString("n_${c.id}", marker).apply()
            if (post(context, c, now)) sent++
        }
        return sent
    }

    fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun ensureChannel(nm: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "主机到期提醒", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
    }

    private fun post(context: Context, c: ConnectionEntity, now: Long): Boolean {
        if (!hasPermission(context)) return false
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        ensureChannel(nm)
        val days = HostStyle.daysLeft(c.expireAt, now) ?: 0
        val text = if (days <= 0) "今天到期" else "剩 $days 天（${HostStyle.dayString(c.expireAt ?: 0)}）"
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra("hostId", c.id)
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val pi = PendingIntent.getActivity(
            context, c.id.toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("主机即将到期：${c.name.ifBlank { c.host }}")
            .setContentText(text)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(c.id.toInt(), n) }
        return true
    }
}
