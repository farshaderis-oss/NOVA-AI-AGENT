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
import java.util.concurrent.TimeUnit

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
        workManager.enqueueUniqueWork(
            UNIQUE_WORK_NAME,
            ExistingWorkPolicy.KEEP,
            request
        )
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

    companion object {
        const val UNIQUE_WORK_NAME = "nova_unique_bg_sync"
    }
}
