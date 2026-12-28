package com.example.novaaiagent.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class NovaBackgroundWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val taskLabel = inputData.getString(KEY_TASK_LABEL) ?: "NOVA Sync"
        val isReminder = inputData.getBoolean(KEY_IS_REMINDER, false)
        return try {
            notifyCompletion(taskLabel, isReminder)
            Result.success()
        } catch (_: Exception) {
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }

    private fun notifyCompletion(taskLabel: String, isReminder: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "NOVA Background Tasks", NotificationManager.IMPORTANCE_DEFAULT)
        )
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(if (isReminder) "یادآور NOVA" else "NOVA AI Agent")
            .setContentText(if (isReminder) taskLabel else "$taskLabel completed")
            .setStyle(NotificationCompat.BigTextStyle().bigText(taskLabel))
            .setAutoCancel(true)
            .build()
        val notificationId = inputData.getString(KEY_SCHEDULED_TASK_ID)?.hashCode()
            ?: taskLabel.hashCode()
        NotificationManagerCompat.from(applicationContext).notify(notificationId, notification)
    }

    companion object {
        const val KEY_TASK_LABEL = "task_label"
        const val KEY_SCHEDULED_TASK_ID = "scheduled_task_id"
        const val KEY_RUN_AT_MILLIS = "run_at_millis"
        const val KEY_IS_REMINDER = "is_reminder"
        private const val CHANNEL_ID = "nova_bg_channel"
    }
}
