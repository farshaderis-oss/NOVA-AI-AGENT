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
import androidx.room.withTransaction
import com.example.novaaiagent.NovaApp
import com.example.novaaiagent.agent.BackgroundAgentPolicy
import com.example.novaaiagent.agent.ResultValidator
import com.example.novaaiagent.agent.VerifiedToolRecovery
import com.example.novaaiagent.agent.ToolInput
import com.example.novaaiagent.agent.ToolOutput
import com.example.novaaiagent.core.security.GuardDecision
import com.example.novaaiagent.data.local.AgentRunEntity
import com.example.novaaiagent.data.local.AgentStepEntity
import com.example.novaaiagent.data.local.MessageEntity
import com.example.novaaiagent.domain.model.AgentLifecycleState
import com.example.novaaiagent.domain.model.RiskLevel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.coroutineContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class NovaBackgroundWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (inputData.getString(KEY_AGENT_REQUEST) != null) return executeAgentDiagnostics()
        val taskLabel = inputData.getString(KEY_TASK_LABEL) ?: "NOVA Sync"
        val isReminder = inputData.getBoolean(KEY_IS_REMINDER, false)
        return try {
            notifyCompletion(taskLabel, isReminder)
            Result.success()
        } catch (_: Exception) {
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }

    private suspend fun executeAgentDiagnostics(): Result {
        val app = applicationContext as? NovaApp ?: return Result.failure()
        val requestId = inputData.getString(KEY_AGENT_REQUEST) ?: return Result.failure()
        val conversationId = inputData.getString(KEY_AGENT_CONVERSATION) ?: return Result.failure()
        val ids = inputData.getStringArray(KEY_AGENT_TOOLS)?.toList().orEmpty()
        val fa = inputData.getBoolean(KEY_AGENT_FA, true)
        if (!BackgroundAgentPolicy.validIds(ids)) return Result.failure()
        val db = app.database
        val responseId = "a-bg-$requestId"
        val runId = "bg-$requestId"
        val started = System.currentTimeMillis()
        return try {
            if (!db.messageDao().belongsToConversation(requestId, conversationId) ||
                db.messageDao().belongsToConversation(responseId, conversationId)) return Result.success()
            val outputs = mutableListOf<ToolOutput>()
            for (id in ids) {
                coroutineContext.ensureActive()
                if (!db.messageDao().belongsToConversation(requestId, conversationId)) return Result.success()
                val enabled = app.preferencesStore.settingsFlow.first().backgroundTasksEnabled &&
                    "sys" in app.preferencesStore.enabledToolsFlow.first()
                val tool = app.toolRegistry.get(id)
                val result = if (!enabled || tool == null || tool.riskLevel != RiskLevel.LOW ||
                    app.securityGuard.evaluateAction(id, requireApprovalForRisky = true) != GuardDecision.ALLOW) {
                    ToolOutput(id, false, "عملیات پس‌زمینه مجاز نیست یا غیرفعال شده است.",
                        "Background operation is disabled or not authorized.", errorCode = "BACKGROUND_DENIED")
                } else try {
                    val raw = withTimeoutOrNull(tool.timeoutMs.coerceAtMost(15_000L)) { tool.execute(ToolInput()) }
                        ?: ToolOutput(id, false, "مهلت بررسی پایان یافت.", "Diagnostic timed out.", errorCode = "TIMEOUT")
                    VerifiedToolRecovery.recover(tool, ToolInput(), raw, stillAuthorized = {
                        db.messageDao().belongsToConversation(requestId, conversationId) &&
                            app.preferencesStore.settingsFlow.first().backgroundTasksEnabled &&
                            "sys" in app.preferencesStore.enabledToolsFlow.first() &&
                            app.securityGuard.evaluateAction(id, requireApprovalForRisky = true) == GuardDecision.ALLOW
                    })
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    ToolOutput(id, false, "بررسی دستگاه ناموفق بود.", "Device check failed.", errorCode = "TOOL_FAILED")
                }
                outputs += result
            }
            coroutineContext.ensureActive()
            val success = outputs.isNotEmpty() && outputs.all { it.success }
            val lifecycle = if (success) AgentLifecycleState.COMPLETED else AgentLifecycleState.FAILED
            val summary = outputs.joinToString("\n\n") { if (fa) it.summaryFa else it.summaryEn }
            val now = System.currentTimeMillis()
            val stored = db.withTransaction {
                if (!db.messageDao().belongsToConversation(requestId, conversationId) ||
                    db.messageDao().belongsToConversation(responseId, conversationId)) false
                else {
                    db.agentDao().upsertRun(AgentRunEntity(runId, "NOVA Background Diagnostics", "Read-only diagnostics",
                        lifecycle.name, started, (now - started) / 1000))
                    db.agentDao().upsertSteps(outputs.mapIndexed { index, output ->
                        AgentStepEntity("$runId-$index", runId, index + 1, output.toolId, output.toolId,
                            output.toolId, RiskLevel.LOW.name,
                            if (output.success) AgentLifecycleState.COMPLETED.name else AgentLifecycleState.FAILED.name,
                            if (fa) output.summaryFa else output.summaryEn)
                    })
                    db.messageDao().upsert(MessageEntity(responseId, conversationId, false, summary,
                        SimpleDateFormat("HH:mm", Locale.US).format(Date(now)), createdAtMillis = now))
                    true
                }
            }
            // Notify only after the result is actually saved; never put private measurements in the notification.
            if (stored && app.preferencesStore.settingsFlow.first().notificationsEnabled) {
                runCatching { notifyCompletion(if (fa) "گزارش بررسی دستگاه آماده است" else "Device diagnostics report is ready", false, agentReport = true) }
            }
            if (success) Result.success() else Result.failure()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Result.failure()
        }
    }

    private fun notifyCompletion(taskLabel: String, isReminder: Boolean, agentReport: Boolean = false) {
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
            .setContentText(if (isReminder || agentReport) taskLabel else "$taskLabel completed")
            .setStyle(NotificationCompat.BigTextStyle().bigText(taskLabel))
            .setAutoCancel(true)
            .build()
        val notificationId = inputData.getString(KEY_SCHEDULED_TASK_ID)?.hashCode()
            ?: taskLabel.hashCode()
        NotificationManagerCompat.from(applicationContext).notify(notificationId, notification)
    }

    companion object {
        const val KEY_TASK_LABEL = "task_label"
        const val KEY_AGENT_REQUEST = "agent_request"
        const val KEY_AGENT_CONVERSATION = "agent_conversation"
        const val KEY_AGENT_TOOLS = "agent_tools"
        const val KEY_AGENT_FA = "agent_fa"
        const val KEY_SCHEDULED_TASK_ID = "scheduled_task_id"
        const val KEY_RUN_AT_MILLIS = "run_at_millis"
        const val KEY_IS_REMINDER = "is_reminder"
        private const val CHANNEL_ID = "nova_bg_channel"
    }
}
