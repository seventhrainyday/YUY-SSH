package com.yuy.ssh.notify

import android.content.Context
import com.yuy.ssh.data.repo.ConnectionRepository
import com.yuy.ssh.data.settings.AppSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Immediate expiry check (used when the user turns the reminder on).
 * The daily schedule is owned by [ExpiryWorker] via WorkManager.
 */
@Singleton
class ExpiryReminder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repo: ConnectionRepository,
    private val appSettings: AppSettings,
) {
    suspend fun checkAndNotify() {
        if (!appSettings.expiryReminderEnabled.value) return
        val conns = runCatching { repo.observeConnections().first() }.getOrNull() ?: return
        ExpiryNotifier.checkAndNotify(context, conns.map { it.connection })
    }
}
