package com.yuy.ssh.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.yuy.ssh.MainActivity
import com.yuy.ssh.session.SftpTransferManager

/**
 * Foreground service while SFTP transfers are in progress: keeps the process alive
 * (so transfers are not killed in the background) and shows a progress notification
 * with a Cancel action.
 */
class TransferService : Service() {

    private val cancelReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val id = intent?.getLongExtra(EXTRA_CANCEL_ID, -1L) ?: -1L
            if (id > 0) SftpTransferManager.instance?.cancel(id)
        }
    }

    override fun onCreate() {
        super.onCreate()
        ContextCompat.registerReceiver(
            this, cancelReceiver, IntentFilter(ACTION_CANCEL), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(cancelReceiver) }
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val title = intent?.getStringExtra(EXTRA_TITLE) ?: "SFTP 传输"
        val percent = intent?.getIntExtra(EXTRA_PERCENT, 0) ?: 0
        val cancelId = intent?.getLongExtra(EXTRA_CANCEL_ID, -1L) ?: -1L
        startForeground(NOTIF_ID, buildNotification(title, percent, cancelId))
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification(title: String, percent: Int, cancelId: Long): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "SFTP 传输", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val b = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle(title)
            .setContentText("传输中 $percent%")
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
        if (percent in 0..100) b.setProgress(100, percent, false)
        if (cancelId > 0) {
            val cancel = PendingIntent.getBroadcast(
                this, 1,
                Intent(ACTION_CANCEL).setPackage(packageName).putExtra(EXTRA_CANCEL_ID, cancelId),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            b.addAction(Notification.Action.Builder(null, "取消", cancel).build())
        }
        return b.build()
    }

    companion object {
        const val ACTION_CANCEL = "com.yuy.ssh.TRANSFER_CANCEL"
        private const val CHANNEL_ID = "yuy_transfers"
        private const val NOTIF_ID = 4201
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_PERCENT = "percent"
        private const val EXTRA_CANCEL_ID = "cancelId"

        fun update(context: Context, title: String, percent: Int, cancelId: Long) {
            val i = Intent(context, TransferService::class.java)
                .putExtra(EXTRA_TITLE, title)
                .putExtra(EXTRA_PERCENT, percent)
                .putExtra(EXTRA_CANCEL_ID, cancelId)
            runCatching { ContextCompat.startForegroundService(context, i) }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, TransferService::class.java)) }
        }
    }
}
