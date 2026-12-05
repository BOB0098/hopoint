package com.mallocgfw.app.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mallocgfw.app.BuildConfig
import com.mallocgfw.app.core.AppController
import com.mallocgfw.app.xray.AppLogManager
import java.util.concurrent.TimeUnit

/**
 * Daily WebDAV auto-backup, same shape as [DailySyncWorker]: one periodic
 * worker, scheduled from the settings toggle. Runs once a day on unmetered
 * Wi-Fi while charging, so it never burns mobile data or a low battery.
 *
 * A failure is only logged and notified: the worker still returns success,
 * so WorkManager never retries in a loop against a broken server — the next
 * day's run tries again.
 */
class WebDavBackupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        return runCatching {
            AppController.init(applicationContext)
            val state = AppController.current()
            val config = WebDavBackup.configOf(state.settings)
            if (config == null || !state.settings.webDavAutoBackup) return Result.success()
            val nowMs = WebDavBackup.uploadNow(config, state, BuildConfig.VERSION_NAME)
            WebDavBackup.markBackedUp(nowMs)
            AppLogManager.append(applicationContext, "WEBDAV", "自动备份已上传到 WebDAV")
            Result.success()
        }.getOrElse { error ->
            AppLogManager.append(applicationContext, "WEBDAV", "自动备份失败", error)
            runCatching { SyncNotifications.showBackupFailed(applicationContext, error.message.orEmpty()) }
            Result.success()
        }
    }
}

object WebDavBackupScheduler {
    private const val UNIQUE_WORK_NAME = "mallocgfw_webdav_backup"

    fun schedule(context: Context, enabled: Boolean) {
        val workManager = WorkManager.getInstance(context)
        if (!enabled) {
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<WebDavBackupWorker>(1, TimeUnit.DAYS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.UNMETERED)
                    .setRequiresCharging(true)
                    .build(),
            )
            .build()
        workManager.enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }
}
