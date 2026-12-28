package com.example.novaaiagent.worker

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import java.util.concurrent.TimeUnit

data class ScheduledNovaTask(
    val id: String,
    val title: String,
    val runAtMillis: Long,
    val state: WorkInfo.State
)

class BackgroundTaskScheduler(context: Context) {
    private val workManager = WorkManager.getInstance(context.applicationContext)

    fun enqueueSyncTask(label: String = "NOVA Sync") {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<NovaBackgroundWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .setInputData(workDataOf(NovaBackgroundWorker.KEY_TASK_LABEL to label))
            .build()
        workManager.enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }

    fun scheduleReminder(title: String, runAtMillis: Long): String {
        require(title.isNotBlank()) { "Task title cannot be blank." }
        require(runAtMillis > System.currentTimeMillis()) { "Scheduled time must be in the future." }
        val id = UUID.randomUUID().toString()
        val delayMillis = runAtMillis - System.currentTimeMillis()
        val request = OneTimeWorkRequestBuilder<NovaBackgroundWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .addTag(SCHEDULED_TASK_TAG)
            .setInputData(
                workDataOf(
                    NovaBackgroundWorker.KEY_TASK_LABEL to title.trim(),
                    NovaBackgroundWorker.KEY_SCHEDULED_TASK_ID to id,
                    NovaBackgroundWorker.KEY_RUN_AT_MILLIS to runAtMillis,
                    NovaBackgroundWorker.KEY_IS_REMINDER to true
                )
            )
            .build()
        workManager.enqueueUniqueWork(
            scheduledWorkName(id),
            ExistingWorkPolicy.REPLACE,
            request
        )
        return id
    }

    fun cancelScheduledTask(id: String) {
        if (id.isNotBlank()) workManager.cancelUniqueWork(scheduledWorkName(id))
    }

    fun observeScheduledTasks(): Flow<List<ScheduledNovaTask>> =
        workManager.getWorkInfosByTagFlow(SCHEDULED_TASK_TAG).map { infos ->
            infos.asSequence()
                .filter { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING }
                .mapNotNull { info ->
                    val id = info.inputData.getString(NovaBackgroundWorker.KEY_SCHEDULED_TASK_ID)
                        ?: return@mapNotNull null
                    val title = info.inputData.getString(NovaBackgroundWorker.KEY_TASK_LABEL)
                        ?: "NOVA reminder"
                    val runAt = info.inputData.getLong(NovaBackgroundWorker.KEY_RUN_AT_MILLIS, 0L)
                    ScheduledNovaTask(id, title, runAt, info.state)
                }
                .sortedBy { it.runAtMillis }
                .toList()
        }

    fun cancelAll() {
        workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
    }

    fun getStatusSummary(): String {
        val infos = runCatching {
            workManager.getWorkInfosForUniqueWork(UNIQUE_WORK_NAME).get()
        }.getOrDefault(emptyList())
        if (infos.isEmpty()) return "IDLE"
        return infos.joinToString(", ") { info ->
            when (info.state) {
                WorkInfo.State.ENQUEUED -> "ENQUEUED"
                WorkInfo.State.RUNNING -> "RUNNING"
                WorkInfo.State.SUCCEEDED -> "SUCCEEDED"
                WorkInfo.State.FAILED -> "FAILED"
                WorkInfo.State.BLOCKED -> "BLOCKED"
                WorkInfo.State.CANCELLED -> "CANCELLED"
            }
        }
    }

    private fun scheduledWorkName(id: String) = "nova_scheduled_$id"

    companion object {
        const val UNIQUE_WORK_NAME = "nova_unique_bg_sync"
        const val SCHEDULED_TASK_TAG = "nova_scheduled_reminders"
    }
}
