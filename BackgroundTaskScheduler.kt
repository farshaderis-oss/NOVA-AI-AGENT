package com.example.novaaiagent.worker

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.novaaiagent.agent.BackgroundAgentPolicy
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
    private val appContext = context.applicationContext
    private val workManager = WorkManager.getInstance(appContext)
    private val preferences = appContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun enqueueNotificationTest() {
        val request = OneTimeWorkRequestBuilder<NovaBackgroundWorker>()
            .setInputData(workDataOf(NovaBackgroundWorker.KEY_TASK_LABEL to "NOVA • آزمایش اعلان / Notification test"))
            .build()
        workManager.enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }

    /**
     * Persist only known read-only tool IDs and the initiating message/conversation IDs.
     * No prompt, provider credential or external request is stored in WorkManager.
     */
    suspend fun enqueueAgentDiagnostics(requestId: String, conversationId: String, toolIds: List<String>, isFa: Boolean) {
        require(BackgroundAgentPolicy.validIds(toolIds))
        require(requestId.isNotBlank() && conversationId.isNotBlank())
        val request = OneTimeWorkRequestBuilder<NovaBackgroundWorker>()
            .addTag(AGENT_DIAGNOSTICS_TAG)
            .setInputData(workDataOf(
                NovaBackgroundWorker.KEY_AGENT_REQUEST to requestId,
                NovaBackgroundWorker.KEY_AGENT_CONVERSATION to conversationId,
                NovaBackgroundWorker.KEY_AGENT_TOOLS to toolIds.toTypedArray(),
                NovaBackgroundWorker.KEY_AGENT_FA to isFa
            )).build()
        withContext(Dispatchers.IO) {
            workManager.enqueueUniqueWork("nova_agent_$requestId", ExistingWorkPolicy.KEEP, request).result.get()
        }
    }

    /** Only IDs and previously loaded model identity are persisted in WorkManager. */
    suspend fun enqueueOfflineAnalysis(requestId: String, conversationId: String, modelName: String, modelPath: String, isFa: Boolean) {
        require(requestId.isNotBlank() && conversationId.isNotBlank())
        require(modelName.length in 1..200 && modelPath.length in 1..600)
        val request = OneTimeWorkRequestBuilder<NovaBackgroundWorker>()
            .addTag(AGENT_DIAGNOSTICS_TAG)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).setRequiresStorageNotLow(true).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .setInputData(workDataOf(
                NovaBackgroundWorker.KEY_AGENT_REQUEST to requestId,
                NovaBackgroundWorker.KEY_AGENT_CONVERSATION to conversationId,
                NovaBackgroundWorker.KEY_AGENT_ANALYSIS to true,
                NovaBackgroundWorker.KEY_AGENT_MODEL_NAME to modelName,
                NovaBackgroundWorker.KEY_AGENT_MODEL_PATH to modelPath,
                NovaBackgroundWorker.KEY_AGENT_FA to isFa
            )).build()
        withContext(Dispatchers.IO) {
            workManager.enqueueUniqueWork("nova_agent_$requestId", ExistingWorkPolicy.KEEP, request).result.get()
        }
    }

    fun cancelAgentDiagnostics() {
        workManager.cancelAllWorkByTag(AGENT_DIAGNOSTICS_TAG)
    }

    fun scheduleReminder(title: String, runAtMillis: Long): String {
        require(title.isNotBlank()) { "Task title cannot be blank." }
        require(runAtMillis > System.currentTimeMillis()) { "Scheduled time must be in the future." }
        val id = UUID.randomUUID().toString()
        val request = OneTimeWorkRequestBuilder<NovaBackgroundWorker>()
            .setInitialDelay(runAtMillis - System.currentTimeMillis(), TimeUnit.MILLISECONDS)
            .addTag(SCHEDULED_TASK_TAG)
            .addTag(taskIdTag(id))
            .setInputData(
                workDataOf(
                    NovaBackgroundWorker.KEY_TASK_LABEL to title.trim(),
                    NovaBackgroundWorker.KEY_SCHEDULED_TASK_ID to id,
                    NovaBackgroundWorker.KEY_RUN_AT_MILLIS to runAtMillis,
                    NovaBackgroundWorker.KEY_IS_REMINDER to true
                )
            )
            .build()
        preferences.edit()
            .putString(titleKey(id), title.trim())
            .putLong(timeKey(id), runAtMillis)
            .apply()
        workManager.enqueueUniqueWork(scheduledWorkName(id), ExistingWorkPolicy.REPLACE, request)
        return id
    }

    fun cancelScheduledTask(id: String) {
        if (id.isBlank()) return
        workManager.cancelUniqueWork(scheduledWorkName(id))
        forgetReminder(id)
    }

    internal fun forgetReminder(id: String) {
        preferences.edit().remove(titleKey(id)).remove(timeKey(id)).apply()
    }

    fun observeScheduledTasks(): Flow<List<ScheduledNovaTask>> =
        workManager.getWorkInfosByTagFlow(SCHEDULED_TASK_TAG).map { infos ->
            // Also clean up completed jobs from older installations.
            infos.filter { it.state.isFinished }.forEach { info ->
                info.tags.firstOrNull { it.startsWith(TASK_ID_TAG_PREFIX) }
                    ?.removePrefix(TASK_ID_TAG_PREFIX)?.let(::forgetReminder)
            }
            infos.asSequence()
                .filter { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING }
                .mapNotNull { info ->
                    val id = info.tags.firstOrNull { it.startsWith(TASK_ID_TAG_PREFIX) }
                        ?.removePrefix(TASK_ID_TAG_PREFIX) ?: return@mapNotNull null
                    val title = preferences.getString(titleKey(id), null) ?: "NOVA reminder"
                    val runAt = preferences.getLong(timeKey(id), 0L)
                    ScheduledNovaTask(id, title, runAt, info.state)
                }
                .sortedBy { it.runAtMillis }
                .toList()
        }

    fun cancelAll() {
        workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
    }

    fun observeNotificationTest(): Flow<String> =
        workManager.getWorkInfosForUniqueWorkFlow(UNIQUE_WORK_NAME).map { infos ->
            (infos.firstOrNull { !it.state.isFinished } ?: infos.firstOrNull())?.state?.name ?: "IDLE"
        }

    fun observeFailedReminders(): Flow<Int> =
        workManager.getWorkInfosByTagFlow(SCHEDULED_TASK_TAG).map { infos ->
            infos.count { it.state == WorkInfo.State.FAILED }
        }

    private fun scheduledWorkName(id: String) = "nova_scheduled_$id"
    private fun taskIdTag(id: String) = TASK_ID_TAG_PREFIX + id
    private fun titleKey(id: String) = "title_$id"
    private fun timeKey(id: String) = "time_$id"

    companion object {
        const val UNIQUE_WORK_NAME = "nova_unique_bg_sync"
        const val SCHEDULED_TASK_TAG = "nova_scheduled_reminders"
        const val AGENT_DIAGNOSTICS_TAG = "nova_agent_read_only_diagnostics"
        private const val PREFERENCES_NAME = "nova_scheduled_tasks"
        private const val TASK_ID_TAG_PREFIX = "nova_scheduled_id:"
    }
}
