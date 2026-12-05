package com.mallocgfw.app.sync

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.mallocgfw.app.MainActivity
import com.mallocgfw.app.model.tr

object SyncNotifications {
    private const val CHANNEL_ID = "mallocgfw_sync_updates"
    private const val NOTIFICATION_ID = 2202
    private const val BACKUP_FAILED_NOTIFICATION_ID = 2203

    fun showSyncCompleted(
        context: Context,
        summary: String,
    ) {
        if (!canPostNotifications(context)) return
        ensureChannel(context)
        val launchIntent = PendingIntent.getActivity(
            context,
            1,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setContentTitle("Hopoint")
            .setContentText(summary)
            // Expandable: the summary can carry what dropped nodes cleared.
            .setStyle(Notification.BigTextStyle().bigText(summary))
            .setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
            .setAutoCancel(true)
            .setContentIntent(launchIntent)
            .build()
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, notification)
    }

    /** A failed automatic WebDAV backup: a notice, not a retry — the next day's run tries again. */
    fun showBackupFailed(
        context: Context,
        detail: String,
    ) {
        if (!canPostNotifications(context)) return
        ensureChannel(context)
        val launchIntent = PendingIntent.getActivity(
            context,
            1,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val summary = tr("WebDAV 自动备份失败", "WebDAV auto-backup failed", "Автобэкап WebDAV не удался") +
            if (detail.isBlank()) "" else "：$detail"
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setContentTitle("Hopoint")
            .setContentText(summary)
            .setStyle(Notification.BigTextStyle().bigText(summary))
            .setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
            .setAutoCancel(true)
            .setContentIntent(launchIntent)
            .build()
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(BACKUP_FAILED_NOTIFICATION_ID, notification)
    }

    private fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                tr("落点的节点源更新", "Hopoint node source updates", "Обновления источников узлов Hopoint"),
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
    }
}
