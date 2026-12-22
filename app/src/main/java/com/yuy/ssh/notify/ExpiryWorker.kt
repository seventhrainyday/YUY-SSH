package com.yuy.ssh.notify

import android.content.Context
import androidx.room.Room
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.yuy.ssh.data.db.AppDatabase
import com.yuy.ssh.data.db.MIGRATION_4_5
import com.yuy.ssh.data.db.MIGRATION_5_6
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Daily WorkManager job that checks host expiry and posts notifications.
 * WorkManager persists the schedule across reboots (boot receiver is in the library).
 */
class ExpiryWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val prefs = ctx.getSharedPreferences("yuy_settings", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("expiry_reminder", false)) return Result.success()
        if (!ExpiryNotifier.hasPermission(ctx)) return Result.success()
        val db = Room.databaseBuilder(ctx, AppDatabase::class.java, AppDatabase.NAME)
            .addMigrations(MIGRATION_4_5, MIGRATION_5_6)
            .build()
        try {
            val conns = db.connectionDao().observeAll().first().map { it.connection }
            ExpiryNotifier.checkAndNotify(ctx, conns)
        } catch (_: Throwable) {
            // best-effort; try again tomorrow
        } finally {
            db.close()
        }
        return Result.success()
    }

    companion object {
        const val WORK_NAME = "yuy-expiry-daily"

        fun schedule(context: Context) {
            val req = PeriodicWorkRequestBuilder<ExpiryWorker>(1, TimeUnit.DAYS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, req,
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
