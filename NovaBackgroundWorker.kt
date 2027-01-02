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
import com.example.novaaiagent.agent.BackgroundAnalysisPolicy
import com.example.novaaiagent.agent.AgentMissionPlanner
import com.example.novaaiagent.agent.VerifiedArithmetic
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
        if (inputData.getBoolean(KEY_AGENT_ANALYSIS, false)) return executeOfflineAnalysis()
        if (inputData.getString(KEY_AGENT_REQUEST) != null) return executeAgentDiagnostics()
        val isReminder = inputData.getBoolean(KEY_IS_REMINDER, false)
        val label = if (isReminder) inputData.getString(KEY_TASK_LABEL).orEmpty()
            else "NOVA • آزمایش اعلان / Notification test"
        val outcome = try {
            if (label.isBlank() || !notifyCompletion(label, isReminder)) Result.failure()
            else Result.success()
        } catch (_: SecurityException) {
            Result.failure()
        } catch (_: Exception) {
            if (runAttemptCount < 2) return Result.retry()
            Result.failure()
        }
        inputData.getString(KEY_SCHEDULED_TASK_ID)?.let {
            BackgroundTaskScheduler(applicationContext).forgetReminder(it)
        }
        return outcome
    }

    private suspend fun executeOfflineAnalysis(): Result {
        val app = applicationContext as? NovaApp ?: return Result.failure()
        val requestId = inputData.getString(KEY_AGENT_REQUEST) ?: return Result.failure()
        val conversationId = inputData.getString(KEY_AGENT_CONVERSATION) ?: return Result.failure()
        val modelName = inputData.getString(KEY_AGENT_MODEL_NAME) ?: return Result.failure()
        val modelPath = inputData.getString(KEY_AGENT_MODEL_PATH) ?: return Result.failure()
        val fa = inputData.getBoolean(KEY_AGENT_FA, true)
        val db = app.database
        val responseId = "a-bg-$requestId"
        val runId = "bg-$requestId"
        val started = System.currentTimeMillis()

        suspend fun authorized(): Boolean =
            app.preferencesStore.settingsFlow.first().backgroundTasksEnabled &&
                !app.securityGuard.isEmergencyStopped() &&
                db.messageDao().belongsToConversation(requestId, conversationId)

        suspend fun finish(text: String, success: Boolean): Result {
            coroutineContext.ensureActive()
            if (!authorized()) return Result.failure()
            val now = System.currentTimeMillis()
            val lifecycle = if (success) AgentLifecycleState.COMPLETED else AgentLifecycleState.FAILED
            val stored = db.withTransaction {
                if (app.securityGuard.isEmergencyStopped() || !db.messageDao().belongsToConversation(requestId, conversationId) ||
                    db.messageDao().belongsToConversation(responseId, conversationId)) false
                else {
                    db.agentDao().upsertRun(AgentRunEntity(runId, "NOVA Offline Analysis", "Text-only offline analysis",
                        lifecycle.name, started, (now - started) / 1000))
                    db.agentDao().upsertSteps(listOf(AgentStepEntity("$runId-0", runId, 1,
                        "تحلیل آفلاین", "Offline analysis", "local_mediapipe", RiskLevel.LOW.name,
                        lifecycle.name, if (success) "Text response saved." else "Analysis not completed.")))
                    db.messageDao().upsert(MessageEntity(responseId, conversationId, false, text,
                        SimpleDateFormat("HH:mm", Locale.US).format(Date(now)), createdAtMillis = now))
                    true
                }
            }
            if (stored && app.preferencesStore.settingsFlow.first().notificationsEnabled) {
                runCatching { notifyCompletion(
                    if (fa) "وضعیت تحلیل آفلاین آماده است" else "Offline analysis status is ready", false) }
            }
            return if (success) Result.success() else Result.failure()
        }

        val unavailable = if (fa) "تحلیل آفلاین تکمیل نشد؛ مدل یا منابع دستگاه در دسترس نبودند. هیچ عملیات خارجی انجام نشده است."
            else "Offline analysis was not completed; the model or device resources were unavailable. No external operation was performed."

        return try {
            if (!authorized()) return Result.failure()
            if (db.messageDao().belongsToConversation(responseId, conversationId)) return Result.success()
            val initiator = db.messageDao().findInitiatingMessage(requestId, conversationId) ?: return Result.failure()
            val prompt = BackgroundAnalysisPolicy.prompt(initiator.text)
            if (prompt == null || initiator.attachmentLabel != null || initiator.replyToMessageId != null) return Result.failure()
            val engine = app.localInferenceEngine
            suspend fun generateAnswer(task: String): String? {
                if (!authorized()) return null
                VerifiedArithmetic.answer(task)?.let { return it }
                if (!engine.resumeBackgroundModel(modelName, modelPath) || !authorized()) return null
                val instruction = if (fa) "به فارسی تحلیل کن؛ تنها متن پاسخ تولید کن. ادعای بازدید از وب، خواندن فایل یا اجرای عملیات نکن. اگر داده کافی نیست آن را صریح بیان کن."
                    else "Analyze using only the supplied text. Do not claim to have accessed the web, files or tools. Explicitly state any missing evidence."
                val answer = withTimeoutOrNull(120_000L) {
                    engine.generateSupplemental(modelName, instruction + "\nREQUEST DATA:\n" + task, expectedPath = modelPath).getOrNull()
                }
                coroutineContext.ensureActive()
                if (!authorized() || answer == null || !BackgroundAnalysisPolicy.usable(answer)) return null
                val qualifier = if (fa) "\n\nتحلیل آفلاین متنی؛ اطلاعات بیرونی مستقلاً تأیید نشده و هیچ ابزار یا عملیات خارجی اجرا نشده است."
                    else "\n\nOffline text analysis; external facts were not independently verified, and no external tools or actions were executed."
                return answer + qualifier
            }

            if (AgentMissionPlanner.isExplicit(prompt)) {
                val parts = AgentMissionPlanner.plan(prompt) ?: return finish(
                    if (fa) "تحلیل چندمرحله‌ای نیازمند ۲ تا ۳ زیرکار مستقل شماره‌دار است."
                    else "Multi-step analysis requires two or three independent numbered subtasks.", false)
                var completed = 0
                for ((index, task) in parts.withIndex()) {
                    coroutineContext.ensureActive()
                    if (!authorized()) return Result.failure()
                    val partId = BackgroundAnalysisPolicy.partResponseId(requestId, index)
                    if (db.messageDao().belongsToConversation(partId, conversationId)) {
                        completed++
                        continue
                    }
                    val answer = generateAnswer(task)
                    if (!authorized()) return Result.failure()
                    if (answer == null) {
                        if (BackgroundAnalysisPolicy.retryAllowed(runAttemptCount)) return Result.retry()
                        val partial = if (fa) "فقط $completed از ${parts.size} زیرکار پایان یافت. " else
                            "Only $completed of ${parts.size} subtasks finished. "
                        return finish(partial + unavailable, false)
                    }
                    val timestamp = System.currentTimeMillis()
                    // Each completed subtask is a checkpoint in the original chat; the next
                    // WorkManager attempt reads it and never repeats that completed subtask.
                    val saved = db.withTransaction {
                        if (app.securityGuard.isEmergencyStopped() ||
                            !db.messageDao().belongsToConversation(requestId, conversationId)) false
                        else {
                            if (!db.messageDao().belongsToConversation(partId, conversationId)) {
                                val label = if (fa) "زیرکار ${index + 1} از ${parts.size}" else "Subtask ${index + 1} of ${parts.size}"
                                db.messageDao().upsert(MessageEntity(partId, conversationId, false, label + "\n" + answer,
                                    SimpleDateFormat("HH:mm", Locale.US).format(Date(timestamp)), createdAtMillis = timestamp))
                            }
                            true
                        }
                    }
                    if (!saved) return Result.failure()
                    completed++
                }
                return finish(if (fa) "پاسخ متنی هر $completed زیرکار در همین گفتگو ذخیره شد."
                    else "Text responses for all $completed subtasks were saved in this conversation.", true)
            }

            val answer = generateAnswer(prompt)
            if (!authorized()) return Result.failure()
            if (answer == null) return if (BackgroundAnalysisPolicy.retryAllowed(runAttemptCount)) Result.retry()
                else finish(unavailable, false)
            finish(answer, true)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (BackgroundAnalysisPolicy.retryAllowed(runAttemptCount)) Result.retry()
            else try { finish(unavailable, false) } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { Result.failure() }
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
                runCatching { notifyCompletion(if (fa) "گزارش بررسی دستگاه آماده است" else "Device diagnostics report is ready", false) }
            }
            if (success) Result.success() else Result.failure()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Result.failure()
        }
    }

    private fun notifyCompletion(taskLabel: String, isReminder: Boolean): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "NOVA Background Tasks", NotificationManager.IMPORTANCE_DEFAULT)
        )
        if (!nm.areNotificationsEnabled() ||
            nm.getNotificationChannel(CHANNEL_ID)?.importance == NotificationManager.IMPORTANCE_NONE) return false
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(if (isReminder) "یادآور NOVA" else "NOVA AI Agent")
            .setContentText(taskLabel)
            .setStyle(NotificationCompat.BigTextStyle().bigText(taskLabel))
            .setAutoCancel(true)
            .build()
        val notificationId = inputData.getString(KEY_SCHEDULED_TASK_ID)?.hashCode()
            ?: taskLabel.hashCode()
        NotificationManagerCompat.from(applicationContext).notify(notificationId, notification)
        return true
    }

    companion object {
        const val KEY_TASK_LABEL = "task_label"
        const val KEY_AGENT_REQUEST = "agent_request"
        const val KEY_AGENT_CONVERSATION = "agent_conversation"
        const val KEY_AGENT_TOOLS = "agent_tools"
        const val KEY_AGENT_FA = "agent_fa"
        const val KEY_AGENT_ANALYSIS = "agent_analysis"
        const val KEY_AGENT_MODEL_NAME = "agent_model_name"
        const val KEY_AGENT_MODEL_PATH = "agent_model_path"
        const val KEY_SCHEDULED_TASK_ID = "scheduled_task_id"
        const val KEY_RUN_AT_MILLIS = "run_at_millis"
        const val KEY_IS_REMINDER = "is_reminder"
        private const val CHANNEL_ID = "nova_bg_channel"
    }
}
