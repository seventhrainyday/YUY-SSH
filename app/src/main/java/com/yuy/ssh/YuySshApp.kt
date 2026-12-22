package com.yuy.ssh

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.yuy.ssh.data.settings.AppSettings
import com.yuy.ssh.lock.AppLockManager
import com.yuy.ssh.notify.ExpiryReminder
import com.yuy.ssh.notify.ExpiryWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class YuySshApp : Application() {

    @Inject
    lateinit var appLockManager: AppLockManager

    @Inject
    lateinit var appSettings: AppSettings

    @Inject
    lateinit var expiryReminder: ExpiryReminder

    override fun onCreate() {
        super.onCreate()
        // Re-lock when the app goes to background (respecting the configured lock timeout).
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                appLockManager.onForeground()
            }

            override fun onStop(owner: LifecycleOwner) {
                appLockManager.onBackground()
                if (appSettings.clearClipboardOnBackground.value) clearClipboard()
            }
        })
        // Expiry reminders: daily WorkManager job (re-scheduled after reboot by WorkManager) + an immediate check.
        if (appSettings.expiryReminderEnabled.value) ExpiryWorker.schedule(this)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { expiryReminder.checkAndNotify() }
        }
    }

    private fun clearClipboard() {
        runCatching {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                cm.clearPrimaryClip()
            } else {
                cm.setPrimaryClip(ClipData.newPlainText("", ""))
            }
        }
    }
}
