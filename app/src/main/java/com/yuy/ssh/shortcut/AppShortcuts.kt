package com.yuy.ssh.shortcut

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.yuy.ssh.MainActivity
import com.yuy.ssh.R

/** 5D: dynamic launcher shortcuts for the 4 most recently used hosts (tap -> terminal). */
object AppShortcuts {
    const val EXTRA_HOST_ID = "yuy.shortcut.hostId"

    fun sync(context: Context, hosts: List<Pair<Long, String>>) {
        runCatching {
            val list = hosts.take(4).map { (id, name) ->
                val intent = Intent(context, MainActivity::class.java).apply {
                    action = Intent.ACTION_VIEW
                    putExtra(EXTRA_HOST_ID, id)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                ShortcutInfoCompat.Builder(context, "host-$id")
                    .setShortLabel(name.take(10))
                    .setLongLabel(name)
                    .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
                    .setIntent(intent)
                    .build()
            }
            ShortcutManagerCompat.setDynamicShortcuts(context, list)
        }
    }

    fun hostIdFrom(intent: Intent?): Long = intent?.getLongExtra(EXTRA_HOST_ID, -1L) ?: -1L
}
