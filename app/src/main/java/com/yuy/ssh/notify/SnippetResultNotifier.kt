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

/** 6D.3：小部件「执行片段」的结果通知（成功/失败，点击打开 App）。 */
object SnippetResultNotifier {
    private const val CHANNEL_ID = "yuy_snippet_result"

    fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun ensureChannel(nm: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "片段执行结果", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
    }

    fun notifyResult(
        context: Context,
        title: String,
        hostName: String,
        ok: Boolean,
        output: String,
        tag: Int = ((System.currentTimeMillis() and 0xFFFF).toInt()),
    ) {
        if (!hasPermission(context)) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        ensureChannel(nm)
        val body = output.trim().ifBlank { if (ok) "（无输出）" else "执行失败" }
            .let { if (it.length > 300) it.take(300) + "…" else it }
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val pi = PendingIntent.getActivity(
            context, tag, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle((if (ok) "片段已执行：" else "片段执行失败：") + title)
            .setContentText("$hostName · $body")
            .setStyle(Notification.BigTextStyle().bigText("$hostName\n$body"))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(tag, n) }
    }
}
