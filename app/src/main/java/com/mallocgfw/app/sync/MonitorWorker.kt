package com.mallocgfw.app.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mallocgfw.app.xray.AppLogManager
import com.mallocgfw.app.xray.NodeMonitor
import java.util.concurrent.TimeUnit

/**
 * S2/F1 — background monitoring (Hiddify `monitoring` product shape,
 * Hopoint app layer): one periodic round of [NodeMonitor.runRound], same
 * shape as [DailySyncWorker] and [WebDavBackupWorker].
 *
 * The round itself decides whether to run: it skips when the VPN is not
 * connected and when every node was measured within the interval, so a
 * tick while disconnected or freshly measured costs one state load and a
 * log line, nothing more.
 *
 * A failure is only logged, never retried: the worker returns success so
 * WorkManager never retries in a loop against a broken probe — the next
 * period tries again (same rule as [WebDavBackupWorker]).
 */
class MonitorWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        return runCatching {
            NodeMonitor.runRound(applicationContext)
            Result.success()
        }.getOrElse { error ->
            AppLogManager.append(applicationContext, "MONITOR", "后台监测失败", error)
            Result.success()
        }
    }
}

object MonitorScheduler {
    private const val UNIQUE_WORK_NAME = "mallocgfw_node_monitor"

    /**
     * (Re-)plans the periodic round from the interval setting; re-planning
     * with [ExistingPeriodicWorkPolicy.UPDATE] is how an interval change
     * takes effect. WorkManager periodic work cannot tick faster than
     * 15 minutes, so [NodeMonitor.effectiveWorkIntervalMinutes] clamps the
     * configured interval up — sub-15-minute intervals only tick while the
     * app is in the foreground (see MallocGfwApp's foreground leg).
     */
    fun schedule(context: Context, intervalMinutes: Int) {
        val minutes = NodeMonitor.effectiveWorkIntervalMinutes(intervalMinutes).toLong()
        val request = PeriodicWorkRequestBuilder<MonitorWorker>(minutes, TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder()
                    // Latency probes are one small request per node, so any
                    // network type is fine (metered or not) and no charging
                    // requirement — the same cost as the user tapping
                    // "测延迟" once per interval. CONNECTED only keeps a
                    // round from burning per-node timeouts with no network.
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
    }
}
