package com.example.novaaiagent.agent

import com.example.novaaiagent.core.ai.ProviderRegistry
import com.example.novaaiagent.core.security.SecureStorageManager
import com.example.novaaiagent.core.security.GuardDecision
import com.example.novaaiagent.core.security.SecurityGuard
import com.example.novaaiagent.data.local.AgentDao
import com.example.novaaiagent.data.local.AgentRunEntity
import com.example.novaaiagent.data.local.AgentStepEntity
import com.example.novaaiagent.domain.model.AgentLifecycleState
import com.example.novaaiagent.domain.model.AgentStep
import com.example.novaaiagent.domain.model.AgentTaskState
import com.example.novaaiagent.domain.model.AgentActionEvent
import com.example.novaaiagent.domain.model.AgentActionKind
import com.example.novaaiagent.domain.model.AppLanguage
import com.example.novaaiagent.domain.model.LiveMonitorState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

sealed class AgentEvent {
    data class StateChanged(val state: AgentLifecycleState, val note: String) : AgentEvent()
    data class ToolCompleted(val toolId: String, val output: ToolOutput) : AgentEvent()
    // One-shot request from an explicit user command, only after the security gate.
    data class OpenWebsite(val conversationId: String?, val url: String) : AgentEvent()
    data class RunReport(val runId: String, val conversationId: String?, val summary: String, val url: String?, val html: String?, val image: ByteArray?) : AgentEvent()
}

class AgentOrchestrator(
    private val scope: CoroutineScope,
    private val toolRegistry: ToolRegistry,
    private val agentDao: AgentDao? = null,
    private val providerRegistry: ProviderRegistry? = null,
    private val secureStorage: SecureStorageManager? = null,
    private val securityGuard: SecurityGuard = SecurityGuard(toolRegistry.all().associate { it.id to it.riskLevel }),
    private val isToolEnabled: (ToolContract) -> Boolean = { true }
) {
    private val _state = MutableStateFlow(AgentTaskState())
    val state: StateFlow<AgentTaskState> = _state.asStateFlow()

    private val _liveMonitor = MutableStateFlow(LiveMonitorState())
    val liveMonitor: StateFlow<LiveMonitorState> = _liveMonitor.asStateFlow()

    private val _events = MutableSharedFlow<AgentEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<AgentEvent> = _events.asSharedFlow()

    private var runJob: Job? = null
    private var timerJob: Job? = null
    private var approvalDeferred: CompletableDeferred<Boolean>? = null
    private var pauseGate: CompletableDeferred<Unit>? = null
    private var lastRequest: String = ""
    private var lastLanguage: AppLanguage = AppLanguage.FA
    private var lastProviderId: String? = null
    private var lastModel: String = "gemini-2.5-flash"
    private var lastConversationId: String? = null
    private var lastChatPlan: ChatToolPlan? = null
    private var lastRequireApproval: Boolean = true
    private var lastReadOnlyRun: Boolean = false
    private val toolCircuitBreakers = mutableMapOf<String, CircuitBreaker>()

    fun startTask(
        userRequest: String,
        language: AppLanguage,
        model: String,
        requireApprovalForRisky: Boolean = true,
        providerId: String? = null,
        conversationId: String? = null,
        chatPlan: ChatToolPlan? = null,
        localReportFormat: (suspend (ToolOutput) -> String?)? = null
    ) {
        cancelAll()
        lastRequest = userRequest.trim().ifEmpty {
            if (language == AppLanguage.FA) "بررسی وضعیت باتری و اطلاعات دستگاه" else "Check battery and device info"
        }
        lastLanguage = language
        lastModel = model
        lastProviderId = providerId
        lastConversationId = conversationId
        lastChatPlan = chatPlan
        lastRequireApproval = requireApprovalForRisky
        val runId = "run-${UUID.randomUUID()}"
        val startMillis = System.currentTimeMillis()
        val verifiedPlan = chatPlan?.takeIf { it in ChatToolRouter.candidates(lastRequest) }
        val plannedTools = if (chatPlan != null) listOfNotNull(verifiedPlan?.let { toolRegistry.get(it.toolId) })
            else selectToolsForIntent(lastRequest)
        lastReadOnlyRun = plannedTools.isNotEmpty() && plannedTools.all { it.id in setOf("sys_battery_status", "sys_device_info", "memory_search", "platform_role_notif_status") }

        val steps = plannedTools.mapIndexed { idx, tool ->
            AgentStep(
                index = idx + 1,
                titleFa = tool.name,
                titleEn = tool.name,
                toolName = tool.id,
                riskLevel = tool.riskLevel,
                status = AgentLifecycleState.IDLE
            )
        }

        _state.value = AgentTaskState(
            taskTitleFa = "اجرای ۱۰‌مرحله‌ای Agent",
            taskTitleEn = "10-Stage Agent Run",
            userRequest = lastRequest,
            lifecycle = AgentLifecycleState.PLANNING,
            startedAtMillis = startMillis,
            elapsedSeconds = 0L,
            steps = steps,
            statusNoteFa = "مرحله ۱–۳: درک هدف، بازیابی حافظه و برنامه‌ریزی…",
            statusNoteEn = "Stages 1–3: Intent, Context, and Planning…"
        )
        val explicitWeb = parseExplicitWebCommand(lastRequest)
        val detectedUrl = verifiedPlan?.input?.params?.get("url") ?: explicitWeb?.url ?: extractHttpsUrl(lastRequest)
        _liveMonitor.value = LiveMonitorState(
            isVisible = true,
            isExpanded = false,
            activeKind = if (detectedUrl != null) AgentActionKind.BROWSING else AgentActionKind.THINKING,
            statusFa = if (detectedUrl != null) "در حال بررسی وب…" else "در حال فکر کردن…",
            statusEn = if (detectedUrl != null) "Browsing the web" else "Thinking…",
            thinkingSummaryFa = "در حال تحلیل درخواست و انتخاب ابزارهای مناسب…",
            thinkingSummaryEn = "Analyzing request and selecting tools…",
            activeUrl = null,
            activeToolName = plannedTools.firstOrNull()?.id,
            pointerXFraction = 0.4f,
            pointerYFraction = 0.42f,
            isTyping = true,
            events = listOf(
                AgentActionEvent(
                    id = "ev-${UUID.randomUUID()}",
                    kind = AgentActionKind.THINKING,
                    titleFa = "درک هدف و برنامه‌ریزی",
                    titleEn = "Intent & planning",
                    detail = lastRequest.take(90),
                    url = detectedUrl,
                    timestampLabel = nowTimeLabel()
                )
            )
        )
        startTimer(startMillis)

        runJob = scope.launch {
            persistRun(runId, lastRequest, AgentLifecycleState.PLANNING, startMillis, steps)
            val collectedOutputs = mutableListOf<ToolOutput>()
            if (plannedTools.isEmpty()) collectedOutputs += ToolOutput(
                chatPlan?.toolId ?: "mission", false, "ابزار یا فرمان معتبر در دسترس نیست؛ هیچ کاری اجرا نشد.",
                "Tool or valid command unavailable; no action executed.", errorCode = "TOOL_UNAVAILABLE")
            var reportUrl: String? = null
            var reportHtml: String? = null
            var reportImage: ByteArray? = null
            var currentSteps = steps

            for (i in plannedTools.indices) {
                waitIfPaused()
                val tool = plannedTools[i]
                val stepNum = i + 1

                // Stage 4 & 5: Policy & User Approval Gate
                val policy = RiskPolicyEngine.evaluate(tool.riskLevel, requireApprovalForRisky, promptContext = lastRequest)
                val enabledBeforeApproval = isToolEnabled(tool)
                val initialGuardDecision = securityGuard.evaluateAction(tool.id, requireApprovalForRisky = requireApprovalForRisky)
                var stepApproved = false
                if (enabledBeforeApproval && initialGuardDecision != GuardDecision.DENY &&
                    (policy != PolicyDecision.ALLOW || initialGuardDecision == GuardDecision.REQUIRE_APPROVAL)) {
                    val deferred = CompletableDeferred<Boolean>()
                    approvalDeferred = deferred
                    currentSteps = updateStep(currentSteps, stepNum, AgentLifecycleState.WAITING_APPROVAL, null)
                    _state.update {
                        it.copy(
                            lifecycle = AgentLifecycleState.WAITING_APPROVAL,
                            steps = currentSteps,
                            pendingApprovalReasonFa = "ابزار «${tool.name}» سطح ریسک ${tool.riskLevel.labelFa} دارد و نیازمند تأیید صریح شماست.",
                            pendingApprovalReasonEn = "Tool \"${tool.name}\" has risk ${tool.riskLevel.labelEn} and requires approval.",
                            statusNoteFa = "متوقف‌شده برای تأیید امنیتی…",
                            statusNoteEn = "Waiting for user approval…"
                        )
                    }
                    pushMonitorEvent(
                        kind = AgentActionKind.WAITING_APPROVAL,
                        statusFa = "در انتظار تأیید کاربر",
                        statusEn = "Waiting for approval",
                        titleFa = "توقف برای تأیید امنیتی",
                        titleEn = "Paused for security approval",
                        detail = tool.name,
                        toolName = tool.id,
                        isTyping = false
                    )
                    persistRun(runId, lastRequest, AgentLifecycleState.WAITING_APPROVAL, startMillis, currentSteps)
                    val approved = deferred.await()
                    approvalDeferred = null
                    if (!approved) {
                        cancelAll()
                        return@launch
                    }
                    stepApproved = true
                }

                // Stage 6–8: Isolated Execution + Timeout + ResultValidator
                currentSteps = updateStep(currentSteps, stepNum, AgentLifecycleState.RUNNING, null)
                _state.update {
                    it.copy(
                        lifecycle = AgentLifecycleState.RUNNING,
                        steps = currentSteps,
                        pendingApprovalReasonFa = null,
                        pendingApprovalReasonEn = null,
                        statusNoteFa = "در حال اجرای ${tool.id}…",
                        statusNoteEn = "Executing ${tool.id}…"
                    )
                }

                val toolInput = verifiedPlan?.input ?: ChatToolRouter.candidates(lastRequest).singleOrNull { it.toolId == tool.id }?.input ?: buildToolInput(tool, lastRequest)
                val stepUrl = toolInput.params["url"]?.takeIf { it.startsWith("https://") } ?: extractHttpsUrl(lastRequest)
                val isWebTool = tool.id.contains("web", ignoreCase = true) || stepUrl != null
                pushMonitorEvent(
                    kind = if (isWebTool) AgentActionKind.BROWSING else AgentActionKind.TOOL_CALL,
                    statusFa = if (isWebTool) "در حال بررسی وب…" else "در حال اجرای ${tool.id}…",
                    statusEn = if (isWebTool) "Browsing the web" else "Running ${tool.id}…",
                    titleFa = "اجرای ابزار: ${tool.name}",
                    titleEn = "Executing: ${tool.name}",
                    detail = lastRequest.take(80),
                    url = stepUrl,
                    toolName = tool.id,
                    pointerX = (0.28f + (i * 0.18f)).coerceAtMost(0.78f),
                    pointerY = if (i % 2 == 0) 0.36f else 0.58f,
                    isTyping = true
                )
                val stepStartMs = System.currentTimeMillis()
                val guardDecision = securityGuard.evaluateAction(
                    actionId = tool.id,
                    requireApprovalForRisky = requireApprovalForRisky
                )
                val breaker = toolCircuitBreakers.getOrPut(tool.id) { CircuitBreaker() }
                val denied = initialGuardDecision == GuardDecision.DENY ||
                    guardDecision == GuardDecision.DENY ||
                    (guardDecision == GuardDecision.REQUIRE_APPROVAL && !stepApproved)
                val disabled = !enabledBeforeApproval || !isToolEnabled(tool)
                val circuitOpen = !disabled && !denied && !breaker.allowRequest()
                val rawOutput = if (disabled) {
                    ToolOutput(tool.id, false, "این ابزار در تنظیمات غیرفعال است.", "This tool is disabled in settings.", errorCode = "TOOL_DISABLED")
                } else if (denied) {
                    ToolOutput(
                        toolId = tool.id,
                        success = false,
                        summaryFa = "اجرای ابزار توسط لایه امنیتی NOVA متوقف شد.",
                        summaryEn = "Tool execution blocked by NOVA SecurityGuard.",
                        errorCode = "SECURITY_GUARD_DENIED"
                    )
                } else if (circuitOpen) {
                    ToolOutput(tool.id, false, "ابزار پس از خطاهای متوالی موقتاً متوقف است.", "Tool temporarily blocked after repeated failures.", errorCode = "CIRCUIT_OPEN")
                } else try {
                    // The internal browser must not depend on an OkHttp preview succeeding.
                    // Never navigate to a URL produced by an AI or returned by a website.
                    val requestedUrl = explicitWeb?.url
                    if (tool.id == "web_fetch_preview" && requestedUrl != null &&
                        requestedUrl == toolInput.params["url"] &&
                        (verifiedPlan == null || verifiedPlan.choiceId == "OPEN_WEB")) {
                        _events.emit(AgentEvent.OpenWebsite(conversationId, requestedUrl))
                    }
                    withTimeoutOrNull(tool.timeoutMs) {
                        tool.execute(toolInput)
                    } ?: ToolOutput(
                        toolId = tool.id,
                        success = false,
                        summaryFa = "اجرای ابزار به دلیل تایم‌اوت (${tool.timeoutMs}ms) متوقف شد.",
                        summaryEn = "Tool timed out after ${tool.timeoutMs}ms.",
                        errorCode = "TIMEOUT"
                    )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    ToolOutput(tool.id, false, "اجرای ابزار با خطا مواجه شد.", "Tool execution failed.", errorCode = "TOOL_EXECUTION_FAILED")
                }

                val validated = if (disabled || denied || circuitOpen) ResultValidator.validate(tool, rawOutput)
                else VerifiedToolRecovery.recover(tool, toolInput, rawOutput, stillAuthorized = {
                    waitIfPaused()
                    isToolEnabled(tool) && !securityGuard.isEmergencyStopped() &&
                        securityGuard.evaluateAction(tool.id, requireApprovalForRisky = true) == GuardDecision.ALLOW
                }, onRetry = {
                    _state.update { it.copy(statusNoteFa = "در حال بررسی مجدد نتیجه نامعتبر…",
                        statusNoteEn = "Rechecking invalid diagnostic evidence…") }
                    pushMonitorEvent(kind = AgentActionKind.TOOL_CALL,
                        statusFa = "بازخوانی ایمن ابزار", statusEn = "Safe diagnostic retry",
                        titleFa = "بررسی مجدد نتیجه", titleEn = "Recheck diagnostic evidence",
                        toolName = tool.id, isTyping = true)
                })
                val stepDurationMs = (System.currentTimeMillis() - stepStartMs).coerceAtLeast(1L)
                if (!disabled && !denied && !circuitOpen) {
                    if (validated.success) breaker.recordSuccess() else breaker.recordFailure()
                }
                // The monitor retains a bounded visual result locally; do not pass it into history or provider summaries.
                if (tool.id == "web_fetch_preview") {
                    reportUrl = null
                    reportImage = null
                    reportHtml = null
                    if (validated.success) {
                        reportUrl = validated.data["url"]?.takeIf { it.startsWith("https://", ignoreCase = true) }
                        reportHtml = validated.previewHtml
                        reportImage = validated.previewImage
                    }
                    _liveMonitor.update { it.copy(activeUrl = reportUrl, previewImage = reportImage, previewHtml = reportHtml) }
                }
                collectedOutputs.add(validated.copy(previewImage = null, previewHtml = null))
                _events.tryEmit(AgentEvent.ToolCompleted(tool.id, validated.copy(previewImage = null, previewHtml = null)))

                val stepFinalState = if (validated.success) AgentLifecycleState.COMPLETED else AgentLifecycleState.FAILED
                currentSteps = updateStep(
                    currentSteps,
                    stepNum,
                    stepFinalState,
                    if (language == AppLanguage.FA) validated.summaryFa else validated.summaryEn,
                    stepDurationMs
                )
                _state.update {
                    it.copy(
                        steps = currentSteps,
                        lastToolOutput = if (language == AppLanguage.FA) validated.summaryFa else validated.summaryEn
                    )
                }
                pushMonitorEvent(
                    kind = if (validated.success) AgentActionKind.CLICKING else AgentActionKind.ERROR,
                    statusFa = if (validated.success) "نتیجه ابزار ثبت شد" else "خطا در اجرای ابزار",
                    statusEn = if (validated.success) "Tool result captured" else "Tool error",
                    titleFa = if (validated.success) "تکمیل ${tool.id} (${stepDurationMs}ms)" else "خطای ${tool.id}",
                    titleEn = if (validated.success) "Completed ${tool.id} (${stepDurationMs}ms)" else "Failed ${tool.id}",
                    detail = if (language == AppLanguage.FA) validated.summaryFa.take(140) else validated.summaryEn.take(140),
                    toolName = tool.id,
                    isTyping = false,
                    newMetrics = validated.data + mapOf(tool.id to "${stepDurationMs}ms")
                )
            }

            // Stage 9–10: Final Response (Gemini if key set, else deterministic summary)
            // Explicit browsing reports the verified tool result, never a model's invented success.
            val finalNote = if (chatPlan != null && collectedOutputs.size == 1) {
                val result = collectedOutputs.single()
                if (result.success && localReportFormat != null) pushMonitorEvent(
                    kind = AgentActionKind.THINKING, statusFa = "در حال تنظیم گزارش واقعی…", statusEn = "Formatting verified report…",
                    titleFa = "تنظیم گزارش از نتیجه ابزار", titleEn = "Formatting tool result", isTyping = true
                )
                val format = if (result.success && localReportFormat != null) try {
                    withTimeoutOrNull(10_000L) { localReportFormat(result) }
                } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { null } else null
                ChatToolRouter.verifiedReport(result, format)
            } else if (explicitWeb != null) {
                collectedOutputs.joinToString(" • ") { it.summaryFa } to collectedOutputs.joinToString(" • ") { it.summaryEn }
            } else buildFinalSummary(collectedOutputs)
            val finalLifecycle = if (collectedOutputs.isNotEmpty() && collectedOutputs.all { it.success }) {
                AgentLifecycleState.COMPLETED
            } else {
                AgentLifecycleState.FAILED
            }
            timerJob?.cancel()
            _state.update {
                it.copy(
                    lifecycle = finalLifecycle,
                    steps = currentSteps,
                    statusNoteFa = finalNote.first,
                    statusNoteEn = finalNote.second
                )
            }
            pushMonitorEvent(
                kind = if (finalLifecycle == AgentLifecycleState.COMPLETED) AgentActionKind.COMPLETED else AgentActionKind.ERROR,
                statusFa = if (finalLifecycle == AgentLifecycleState.COMPLETED) "کار تکمیل شد" else "پایان با خطا",
                statusEn = if (finalLifecycle == AgentLifecycleState.COMPLETED) "Completed" else "Finished with error",
                titleFa = if (finalLifecycle == AgentLifecycleState.COMPLETED) "خلاصه نهایی آماده است" else "پایان عملیات",
                titleEn = if (finalLifecycle == AgentLifecycleState.COMPLETED) "Final summary ready" else "Run ended",
                detail = if (language == AppLanguage.FA) finalNote.first.take(110) else finalNote.second.take(110),
                isTyping = false
            )
            persistRun(runId, lastRequest, finalLifecycle, startMillis, currentSteps)
            val reportSummary = if (language == AppLanguage.FA) finalNote.first else finalNote.second
            _events.emit(AgentEvent.RunReport(runId, conversationId, reportSummary, reportUrl, reportHtml, reportImage))
            _events.tryEmit(AgentEvent.StateChanged(finalLifecycle, reportSummary))
        }
    }

    fun approvePending() {
        approvalDeferred?.complete(true)
    }

    fun rejectPending() {
        approvalDeferred?.complete(false)
    }

    fun pause() {
        if (_state.value.lifecycle == AgentLifecycleState.RUNNING ||
            _state.value.lifecycle == AgentLifecycleState.PLANNING
        ) {
            pauseGate = CompletableDeferred()
            _state.update {
                it.copy(
                    lifecycle = AgentLifecycleState.PAUSED,
                    statusNoteFa = "اجرا موقتاً مکث شد.",
                    statusNoteEn = "Execution paused."
                )
            }
        }
    }

    fun resume() {
        if (_state.value.lifecycle == AgentLifecycleState.PAUSED) {
            pauseGate?.complete(Unit)
            pauseGate = null
            _state.update {
                it.copy(
                    lifecycle = AgentLifecycleState.RUNNING,
                    statusNoteFa = "ادامه اجرا…",
                    statusNoteEn = "Resuming…"
                )
            }
        }
    }

    fun retryLast() {
        if (lastRequest.isNotBlank() && lastReadOnlyRun && _state.value.lifecycle == AgentLifecycleState.FAILED) {
            startTask(lastRequest, lastLanguage, lastModel, requireApprovalForRisky = lastRequireApproval,
                providerId = lastProviderId, conversationId = lastConversationId, chatPlan = lastChatPlan)
        }
    }

    fun cancelAll() {
        approvalDeferred?.cancel()
        approvalDeferred = null
        pauseGate?.cancel()
        pauseGate = null
        runJob?.cancel()
        timerJob?.cancel()
        if (_state.value.lifecycle != AgentLifecycleState.IDLE &&
            _state.value.lifecycle != AgentLifecycleState.COMPLETED
        ) {
            _state.update {
                it.copy(
                    lifecycle = AgentLifecycleState.CANCELLED,
                    pendingApprovalReasonFa = null,
                    pendingApprovalReasonEn = null,
                    statusNoteFa = "همه کارهای فعال با Kill Switch لغو شدند.",
                    statusNoteEn = "All active jobs cancelled via Kill Switch."
                )
            }
            pushMonitorEvent(
                kind = AgentActionKind.ERROR,
                statusFa = "عملیات لغو شد",
                statusEn = "Cancelled",
                titleFa = "لغو با Kill Switch",
                titleEn = "Cancelled via Kill Switch",
                isTyping = false
            )
        }
    }

    fun toggleMonitorExpanded() {
        _liveMonitor.update { it.copy(isExpanded = !it.isExpanded) }
    }

    fun setMonitorExpanded(expanded: Boolean) {
        _liveMonitor.update { it.copy(isExpanded = expanded) }
    }

    fun openMonitor() {
        _liveMonitor.update { it.copy(isVisible = true) }
    }

    fun dismissMonitor() {
        _liveMonitor.update { it.copy(isVisible = false, isExpanded = false) }
    }

    fun updateConnectionMeta(providerLabel: String, activeModelLabel: String, failoverPath: String? = null) {
        _liveMonitor.update {
            it.copy(
                providerLabel = providerLabel,
                activeModelLabel = activeModelLabel,
                failoverPath = failoverPath ?: it.failoverPath
            )
        }
    }

    private fun pushMonitorEvent(
        kind: AgentActionKind,
        statusFa: String,
        statusEn: String,
        titleFa: String,
        titleEn: String,
        detail: String = "",
        url: String? = null,
        toolName: String? = null,
        pointerX: Float? = null,
        pointerY: Float? = null,
        isTyping: Boolean = false,
        newMetrics: Map<String, String> = emptyMap()
    ) {
        val event = AgentActionEvent(
            id = "ev-${UUID.randomUUID()}",
            kind = kind,
            titleFa = titleFa,
            titleEn = titleEn,
            detail = detail,
            url = url,
            timestampLabel = nowTimeLabel()
        )
        _liveMonitor.update { current ->
            current.copy(
                isVisible = true,
                activeKind = kind,
                statusFa = statusFa,
                statusEn = statusEn,
                thinkingSummaryFa = if (detail.isNotBlank()) detail else titleFa,
                thinkingSummaryEn = if (detail.isNotBlank()) detail else titleEn,
                // Only a successful preview may supply a navigable address.
                activeToolName = toolName ?: current.activeToolName,
                pointerXFraction = pointerX ?: current.pointerXFraction,
                pointerYFraction = pointerY ?: current.pointerYFraction,
                isTyping = isTyping,
                events = (current.events + event).takeLast(40),
                metrics = if (newMetrics.isEmpty()) current.metrics else current.metrics + newMetrics
            )
        }
    }

    companion object {
        data class ExplicitWebCommand(val url: String?)

        // Deterministic pronunciations, not a model-generated address or a lookup on guessed names.
        private val spokenLabels = mapOf(
            "گوگل" to "google", "یوتیوب" to "youtube", "یو تیوب" to "youtube",
            "گیت هاب" to "github", "گیتهاب" to "github", "چت جی پی تی" to "chatgpt",
            "ویکی پدیا" to "wikipedia", "ویکیپدیا" to "wikipedia",
            "کام" to "com", "کوم" to "com", "نت" to "net", "اورگ" to "org", "ارگ" to "org",
            "آی آر" to "ir", "ای آر" to "ir", "آی او" to "io", "ای او" to "io",
            "آی انفو" to "info", "اینفو" to "info", "دِو" to "dev", "دیو" to "dev",
            "دبلیو دبلیو دبلیو" to "www"
        )
        private val namedSites = mapOf(
            "گوگل" to "google.com", "google" to "google.com",
            "یوتیوب" to "youtube.com", "یو تیوب" to "youtube.com", "youtube" to "youtube.com",
            "گیت هاب" to "github.com", "گیتهاب" to "github.com", "github" to "github.com",
            "چت جی پی تی" to "chatgpt.com", "chatgpt" to "chatgpt.com",
            "ویکی پدیا" to "wikipedia.org", "ویکیپدیا" to "wikipedia.org", "wikipedia" to "wikipedia.org"
        )

        private fun normalizeSpokenText(text: String) = text.trim()
            .replace('\u200c', ' ')
            .replace(Regex("""\s+"""), " ")

        private fun validateHttpsTarget(raw: String): String? {
            if (raw.any { it.isWhitespace() || it == '\\' || it.isISOControl() }) return null
            val candidate = if (raw.contains("://")) raw else "https://$raw"
            val uri = runCatching { java.net.URI(candidate) }.getOrNull() ?: return null
            if (!uri.scheme.equals("https", ignoreCase = true) || uri.host?.contains('.') != true ||
                uri.rawUserInfo != null || uri.port !in -1..65535) return null
            return uri.toASCIIString()
        }

        /** Accept arbitrary written ASCII HTTPS domains and spoken separators. Known Persian names
         * are normalized locally. Unknown phonetic labels remain unresolved instead of guessing. */
        private fun normalizeWebTarget(target: String): String? {
            validateHttpsTarget(target)?.let { return it }
            if (target.contains("://") || target.contains('@') || target.contains('/') ||
                target.contains('\\') || target.contains(':') || target.any { it.isISOControl() }) return null
            val normalized = normalizeSpokenText(target).replace('ي', 'ی').replace('ك', 'ک').lowercase(Locale.ROOT)
            namedSites[normalized]?.let { return validateHttpsTarget(it) }
            val host = normalized.replace(Regex("""\s+(?:دات|نقطه|dot)\s+""", RegexOption.IGNORE_CASE), ".")
                .replace(Regex("""\s*\.\s*"""), ".")
            val labels = host.split('.')
            if (labels.size < 2) return null
            val asciiLabels = labels.map { label ->
                val translated = spokenLabels[label.trim()] ?: label.trim()
                if (!Regex("""[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?""").matches(translated)) return null
                translated
            }
            return validateHttpsTarget(asciiLabels.joinToString("."))
        }

        /** Narrow direct commands from user input only. Never execute URLs found in model output. */
        fun parseExplicitWebCommand(text: String): ExplicitWebCommand? {
            val command = normalizeSpokenText(text).trimEnd('!', '؟', '?', '،', '؛')
            val patterns = listOf(
                Regex("""^(?:لطفا[ً]? )?(?:سایت |سايت |وب سایت |وبسایت |صفحه وب |آدرس )?(.+?)(?: (?:رو|را))? باز (?:کن|بکن)$""", RegexOption.IGNORE_CASE),
                Regex("""^(?:لطفا[ً]? )?باز (?:کن|بکن) (?:سایت |وب سایت |وبسایت |صفحه وب )?(.+)$""", RegexOption.IGNORE_CASE),
                Regex("""^(?:لطفا[ً]? )?(?:برو به|برو توی|برو تو|برو داخل) (?:سایت |وب سایت |وبسایت )?(.+)$""", RegexOption.IGNORE_CASE),
                Regex("""^(?:لطفا[ً]? )?وارد (?:سایت |وب سایت |وبسایت )?(.+?) شو$""", RegexOption.IGNORE_CASE),
                Regex("""^(?:please )?(?:open|visit|go to) (?:the )?(?:website )?(.+)$""", RegexOption.IGNORE_CASE)
            )
            val target = patterns.firstNotNullOfOrNull { it.matchEntire(command)?.groupValues?.get(1) }?.trim() ?: return null
            val normalized = normalizeWebTarget(target)
            val siteCue = Regex("""(?:^| )(?:سایت|سايت|وبسایت|وب سایت|صفحه وب|website)(?: |$)""", RegexOption.IGNORE_CASE).containsMatchIn(command)
            val addressCue = target.contains('.') || target.contains("://") ||
                Regex("""(?:^| )(?:دات|نقطه|dot)(?: |$)""", RegexOption.IGNORE_CASE).containsMatchIn(target)
            // Do not turn unrelated commands, educational examples or unknown guessed URLs into browser actions.
            return if (normalized != null || siteCue || addressCue) ExplicitWebCommand(normalized) else null
        }

        fun extractHttpsUrl(text: String): String? {
            return Regex("https://\\S+").find(text)?.value
        }

        private fun nowTimeLabel(): String =
            SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
    }

    private suspend fun waitIfPaused() {
        pauseGate?.await()
    }

    private fun startTimer(startMillis: Long) {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (true) {
                delay(1000)
                val elapsed = (System.currentTimeMillis() - startMillis) / 1000L
                _state.update { it.copy(elapsedSeconds = elapsed) }
            }
        }
    }

    fun selectToolsForIntent(request: String): List<ToolContract> {
        if (RiskPolicyEngine.containsPolicyOverrideAttempt(request) || ChatToolRouter.requiresUnsupportedWebAction(request)) return emptyList()
        val explicitWeb = parseExplicitWebCommand(request)
        if (explicitWeb != null) return if (explicitWeb.url != null)
            listOfNotNull(toolRegistry.get("web_fetch_preview")) else emptyList()
        val plans = ChatToolRouter.candidates(request)
        if (plans.isNotEmpty()) {
            if (plans.size > 1 && plans.any { it.toolId !in setOf("sys_battery_status", "sys_device_info") }) return emptyList()
            return plans.mapNotNull { toolRegistry.get(it.toolId) }.takeIf { it.size == plans.size }.orEmpty()
        }
        val q = request.lowercase().replace('\u200c', ' ')
        if (Regex("""چطور|چگونه|نحوه|مثال|ترجمه|نکن|how to|do not|don't""").containsMatchIn(q)) return emptyList()
        val chosen = mutableListOf<ToolContract>()
        fun addIfPresent(id: String) {
            toolRegistry.get(id)?.let { if (it !in chosen) chosen.add(it) }
        }
        if ("باتری" in q || "battery" in q) addIfPresent("sys_battery_status")
        if ("دستگاه" in q || Regex("""(?:^|\s)رم(?:\s|$)""").containsMatchIn(q) || "حافظه" in q && "گوشی" in q || Regex("""\b(?:device|ram|storage)\b""").containsMatchIn(q)) {
            addIfPresent("sys_device_info")
        }
        // Settings can be opened only through an explicit validated plan.
        if ("اعلان" in q || "notif" in q || "دستیار" in q || "role" in q) {
            addIfPresent("platform_role_notif_status")
        }
        if (Regex("""باز کن|باز بکن|open|launch""").containsMatchIn(q) &&
            Regex("""پیامک|sms|تماس|dial|زنگ|آلارم|alarm|دوربین|camera""").containsMatchIn(q)) {
            addIfPresent("sys_launch_intent")
        }
        if ("حافظه" in q || "یادت" in q || "memory" in q) {
            addIfPresent("memory_search")
        }
        if (chosen.isEmpty() && q in setOf("بررسی وضعیت و اجرای چرخه جدید", "run a new verified workflow")) {
            addIfPresent("sys_battery_status")
            addIfPresent("sys_device_info")
        }
        return chosen
    }

    private fun buildToolInput(tool: ToolContract, request: String): ToolInput {
        val q = request.lowercase()
        return when (tool.id) {
            "web_fetch_preview" -> {
                val url = parseExplicitWebCommand(request)?.url ?: extractHttpsUrl(request).orEmpty()
                ToolInput(query = request, params = mapOf("url" to url))
            }
            "sys_launch_intent" -> {
                val action = when {
                    "پیامک" in q || "sms" in q -> "sms"
                    "آلارم" in q || "زنگ" in q || "alarm" in q -> "alarm"
                    "دوربین" in q || "camera" in q -> "camera"
                    else -> "dial"
                }
                ToolInput(query = request, params = mapOf("action" to action))
            }
            else -> ToolInput(query = request)
        }
    }

    /** No model can invent or rephrase the outcome; private tool evidence stays local. */
    private fun buildFinalSummary(outputs: List<ToolOutput>): Pair<String, String> {
        val joinedFa = outputs.joinToString(" • ") { it.summaryFa }
        val joinedEn = outputs.joinToString(" • ") { it.summaryEn }
        return "جمع‌بندی اجرا: $joinedFa" to "Summary: $joinedEn"
    }

    private fun updateStep(
        steps: List<AgentStep>,
        index: Int,
        state: AgentLifecycleState,
        output: String?,
        durationMs: Long? = null
    ): List<AgentStep> {
        return steps.map {
            if (it.index == index) {
                it.copy(
                    status = state,
                    output = output ?: it.output,
                    durationMs = durationMs ?: it.durationMs
                )
            } else it
        }
    }

    private suspend fun persistRun(
        runId: String,
        userRequest: String,
        lifecycle: AgentLifecycleState,
        startedAtMillis: Long,
        steps: List<AgentStep>
    ) {
        val dao = agentDao ?: return
        dao.upsertRun(
            AgentRunEntity(
                id = runId,
                title = userRequest.take(30),
                userRequest = userRequest,
                lifecycle = lifecycle.name,
                startedAtMillis = startedAtMillis,
                elapsedSeconds = _state.value.elapsedSeconds
            )
        )
        dao.upsertSteps(
            steps.map {
                AgentStepEntity(
                    id = "$runId-${it.index}",
                    runId = runId,
                    stepIndex = it.index,
                    titleFa = it.titleFa,
                    titleEn = it.titleEn,
                    toolName = it.toolName,
                    riskLevel = it.riskLevel.name,
                    status = it.status.name,
                    output = it.output
                )
            }
        )
    }
}
