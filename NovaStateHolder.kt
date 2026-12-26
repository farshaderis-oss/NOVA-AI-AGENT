package com.example.novaaiagent.data

import android.Manifest
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.novaaiagent.agent.AgentOrchestrator
import com.example.novaaiagent.agent.ToolRegistry
import com.example.novaaiagent.core.ai.AiMessage
import com.example.novaaiagent.core.ai.AiRequest
import com.example.novaaiagent.core.ai.AiResult
import com.example.novaaiagent.core.ai.ProviderRegistry
import com.example.novaaiagent.core.security.SecureStorageManager
import com.example.novaaiagent.data.local.AgentRunEntity
import com.example.novaaiagent.data.local.AgentStepEntity
import com.example.novaaiagent.data.local.ConversationEntity
import com.example.novaaiagent.data.local.MemoryEntity as DbMemoryEntity
import com.example.novaaiagent.data.local.MessageEntity
import com.example.novaaiagent.data.local.NovaDatabase
import com.example.novaaiagent.data.preferences.PreferencesStore
import com.example.novaaiagent.domain.model.AgentLifecycleState
import com.example.novaaiagent.domain.model.AgentStep
import com.example.novaaiagent.domain.model.AgentTaskState
import com.example.novaaiagent.domain.model.AppLanguage
import com.example.novaaiagent.domain.model.ChatMessage
import com.example.novaaiagent.domain.model.ConnectionStatus
import com.example.novaaiagent.domain.model.ConversationSummary
import com.example.novaaiagent.domain.model.HistoryLoadState
import com.example.novaaiagent.domain.model.HistoryRecord
import com.example.novaaiagent.domain.model.HistoryType
import com.example.novaaiagent.domain.model.MemoryEntry
import com.example.novaaiagent.domain.model.MemoryScope
import com.example.novaaiagent.domain.model.NovaSettingsState
import com.example.novaaiagent.domain.model.NovaToolItem
import com.example.novaaiagent.domain.model.RiskLevel
import com.example.novaaiagent.domain.model.ToolCategory
import com.example.novaaiagent.domain.model.VoiceSessionState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class NovaStateHolder(
    private val database: NovaDatabase? = null,
    private val secureStorage: SecureStorageManager? = null,
    private val preferencesStore: PreferencesStore? = null,
    private val providerRegistry: ProviderRegistry? = null,
    private val toolRegistry: ToolRegistry? = null
) : ViewModel() {
    private val orchestrator: AgentOrchestrator? = toolRegistry?.let {
        AgentOrchestrator(
            scope = viewModelScope,
            toolRegistry = it,
            agentDao = database?.agentDao(),
            providerRegistry = providerRegistry,
            secureStorage = secureStorage
        )
    }

    private var activeConversationId: String = DEFAULT_CONVERSATION_ID

    private val _settings = MutableStateFlow(NovaSettingsState(aiProvider = "gemini"))
    val settings: StateFlow<NovaSettingsState> = _settings.asStateFlow()

    private val _connectionStatus = MutableStateFlow(ConnectionStatus.OFFLINE)
    val connectionStatus: StateFlow<ConnectionStatus> = _connectionStatus.asStateFlow()

    private val _connectionMessage = MutableStateFlow("")
    val connectionMessage: StateFlow<String> = _connectionMessage.asStateFlow()

    private val _totalTokensUsed = MutableStateFlow(0)
    val totalTokensUsed: StateFlow<Int> = _totalTokensUsed.asStateFlow()

    private val _isSendingMessage = MutableStateFlow(false)
    val isSendingMessage: StateFlow<Boolean> = _isSendingMessage.asStateFlow()

    private val _messages = MutableStateFlow(
        listOf(
            ChatMessage(
                id = "msg-welcome",
                isUser = false,
                text = "سلام! من NOVA هستم. ذخیره‌سازی Room، کلید امن Keystore و اتصال Gemini API آماده است.",
                timestampLabel = currentTimeLabel()
            )
        )
    )
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _conversations = MutableStateFlow<List<ConversationSummary>>(emptyList())
    val conversations: StateFlow<List<ConversationSummary>> = _conversations.asStateFlow()

    private val _agentState = MutableStateFlow(AgentTaskState())
    val agentState: StateFlow<AgentTaskState> = _agentState.asStateFlow()

    private val _voiceState = MutableStateFlow(VoiceSessionState())
    val voiceState: StateFlow<VoiceSessionState> = _voiceState.asStateFlow()

    private val _tools = MutableStateFlow(defaultTools())
    val tools: StateFlow<List<NovaToolItem>> = _tools.asStateFlow()

    private val _memories = MutableStateFlow<List<MemoryEntry>>(emptyList())
    val memories: StateFlow<List<MemoryEntry>> = _memories.asStateFlow()

    private val _history = MutableStateFlow<List<HistoryRecord>>(emptyList())
    val history: StateFlow<List<HistoryRecord>> = _history.asStateFlow()

    private val _historyLoadState = MutableStateFlow(HistoryLoadState.EMPTY)
    val historyLoadState: StateFlow<HistoryLoadState> = _historyLoadState.asStateFlow()

    private var agentJob: Job? = null
    private var timerJob: Job? = null
    private var messageObserverJob: Job? = null

    init {
        if (secureStorage?.hasApiKey() == true) {
            _settings.update { it.copy(apiConfigured = true) }
            _connectionStatus.value = ConnectionStatus.CONNECTED
        }
        observePersistentData()
        orchestrator?.let { engine ->
            viewModelScope.launch {
                engine.state.collect { _agentState.value = it }
            }
        }
    }

    private fun observePersistentData() {
        val db = database
        val prefs = preferencesStore

        if (prefs != null) {
            viewModelScope.launch {
                prefs.settingsFlow.collect { saved ->
                    val hasKey = secureStorage?.hasApiKey() == true
                    _settings.value = saved.copy(apiConfigured = hasKey)
                    _voiceState.update { it.copy(selectedLanguage = saved.language) }
                }
            }
            viewModelScope.launch {
                prefs.enabledToolsFlow.collect { enabledIds ->
                    _tools.update { list ->
                        list.map { it.copy(isEnabled = enabledIds.contains(it.id)) }
                    }
                }
            }
        }

        if (db != null) {
            viewModelScope.launch {
                db.conversationDao().upsert(
                    ConversationEntity(
                        id = DEFAULT_CONVERSATION_ID,
                        title = "گفتگوی اصلی NOVA",
                        preview = "آماده پاسخ‌گویی",
                        updatedAtMillis = System.currentTimeMillis()
                    )
                )
            }
            viewModelScope.launch {
                db.conversationDao().observeAll().collect { rows ->
                    _conversations.value = rows.map {
                        ConversationSummary(
                            id = it.id,
                            title = it.title,
                            preview = it.preview,
                            updatedAt = formatMillis(it.updatedAtMillis)
                        )
                    }
                    syncHistoryFromSources()
                }
            }
            viewModelScope.launch {
                db.memoryDao().observeAll().collect { rows ->
                    _memories.value = rows.map {
                        MemoryEntry(
                            id = it.id,
                            scope = if (it.scope == MemoryScope.SHORT_TERM.name) MemoryScope.SHORT_TERM else MemoryScope.LONG_TERM,
                            title = it.title,
                            content = it.content,
                            updatedAt = formatMillis(it.updatedAtMillis)
                        )
                    }
                }
            }
            viewModelScope.launch {
                db.agentDao().observeRuns().collect {
                    syncHistoryFromSources(it)
                }
            }
            viewModelScope.launch {
                db.messageDao().observeTotalTokens().collect { sum ->
                    _totalTokensUsed.value = sum ?: 0
                }
            }
            observeMessages(activeConversationId)
        }
    }

    private fun observeMessages(conversationId: String) {
        val db = database ?: return
        messageObserverJob?.cancel()
        messageObserverJob = viewModelScope.launch {
            db.messageDao().observeByConversation(conversationId).collect { rows ->
                if (rows.isEmpty()) {
                    _messages.value = listOf(
                        ChatMessage(
                            id = "msg-welcome",
                            isUser = false,
                            text = if (_settings.value.language == AppLanguage.FA) {
                                "سلام! من NOVA هستم. پیام‌های شما در Room ذخیره می‌شوند و با ذخیره کلید API می‌توانید به Gemini متصل شوید."
                            } else {
                                "Hi! I am NOVA. Messages persist in Room, and saving an API key enables live Gemini responses."
                            },
                            timestampLabel = currentTimeLabel()
                        )
                    )
                } else {
                    _messages.value = rows.map {
                        ChatMessage(
                            id = it.id,
                            isUser = it.isUser,
                            text = it.text,
                            timestampLabel = it.timestampLabel,
                            attachmentLabel = it.attachmentLabel
                        )
                    }
                }
            }
        }
    }

    private var latestAgentRuns: List<AgentRunEntity> = emptyList()

    private fun syncHistoryFromSources(agentRuns: List<AgentRunEntity>? = null) {
        if (agentRuns != null) latestAgentRuns = agentRuns
        val chatItems = _conversations.value.map {
            HistoryRecord(
                id = it.id,
                type = HistoryType.CHAT,
                title = it.title,
                summary = it.preview,
                status = AgentLifecycleState.COMPLETED,
                timestamp = it.updatedAt
            )
        }
        val agentItems = latestAgentRuns.map { run ->
            val state = runCatching { AgentLifecycleState.valueOf(run.lifecycle) }
                .getOrDefault(AgentLifecycleState.COMPLETED)
            HistoryRecord(
                id = run.id,
                type = HistoryType.AGENT,
                title = run.title,
                summary = run.userRequest,
                status = state,
                timestamp = formatMillis(run.startedAtMillis)
            )
        }
        val merged = (agentItems + chatItems)
        _history.value = merged
        _historyLoadState.value = if (merged.isEmpty()) HistoryLoadState.EMPTY else HistoryLoadState.SUCCESS
    }

    private fun persistSettings() {
        val prefs = preferencesStore ?: return
        val snapshot = _settings.value
        viewModelScope.launch { prefs.saveSettings(snapshot) }
    }

    fun toggleTheme() {
        _settings.update { it.copy(isDarkTheme = !it.isDarkTheme) }
        persistSettings()
    }

    fun setLanguage(language: AppLanguage) {
        _settings.update { it.copy(language = language) }
        _voiceState.update { it.copy(selectedLanguage = language) }
        persistSettings()
    }

    fun updateProvider(providerId: String) {
        _settings.update { it.copy(aiProvider = providerId) }
        persistSettings()
    }

    fun updateModel(model: String) {
        _settings.update { it.copy(selectedModel = model) }
        persistSettings()
    }

    fun saveApiKey(rawKey: String) {
        val clean = rawKey.trim()
        secureStorage?.saveApiKey(clean)
        val hasKey = clean.isNotEmpty()
        _settings.update { it.copy(apiConfigured = hasKey) }
        _connectionStatus.value = if (hasKey) ConnectionStatus.OFFLINE else ConnectionStatus.OFFLINE
        _connectionMessage.value = if (hasKey) {
            if (_settings.value.language == AppLanguage.FA) "کلید با AES-256-GCM در Keystore ذخیره شد." else "Key encrypted in Android Keystore (AES-256-GCM)."
        } else {
            if (_settings.value.language == AppLanguage.FA) "کلید حذف شد." else "API key cleared."
        }
        persistSettings()
    }

    fun clearApiKey() {
        secureStorage?.clearApiKey()
        _settings.update { it.copy(apiConfigured = false) }
        _connectionStatus.value = ConnectionStatus.OFFLINE
        _connectionMessage.value = if (_settings.value.language == AppLanguage.FA) "کلید از Keystore پاک شد." else "API key removed from Keystore."
        persistSettings()
    }

    fun testApiConnection() {
        val provider = providerRegistry?.get(_settings.value.aiProvider) ?: providerRegistry?.defaultProvider()
        val key = secureStorage?.getApiKey().orEmpty()
        val isFa = _settings.value.language == AppLanguage.FA
        if (provider == null) {
            _connectionStatus.value = ConnectionStatus.ERROR
            _connectionMessage.value = if (isFa) "هیچ Provider فعالی ثبت نشده است." else "No AI provider registered."
            return
        }
        if (key.isBlank()) {
            _connectionStatus.value = ConnectionStatus.ERROR
            _connectionMessage.value = if (isFa) "ابتدا کلید API را ذخیره کنید." else "Save an API key first."
            return
        }
        _connectionStatus.value = ConnectionStatus.TESTING
        _connectionMessage.value = if (isFa) "در حال ارسال درخواست تست…" else "Testing connection…"
        viewModelScope.launch {
            when (val res = provider.testConnection(key, _settings.value.selectedModel)) {
                is AiResult.Success -> {
                    _connectionStatus.value = ConnectionStatus.CONNECTED
                    _connectionMessage.value = if (isFa) {
                        "اتصال موفق! مصرف تست: ${res.data.totalTokens} توکن."
                    } else {
                        "Connected! Ping used ${res.data.totalTokens} tokens."
                    }
                }
                is AiResult.Failure -> {
                    _connectionStatus.value = ConnectionStatus.ERROR
                    _connectionMessage.value = if (isFa) res.messageFa else res.messageEn
                }
            }
        }
    }

    fun toggleVoiceAutoSpeak() {
        _settings.update { it.copy(voiceAutoSpeak = !it.voiceAutoSpeak) }
        persistSettings()
    }

    fun toggleMemoryEnabled() {
        _settings.update { it.copy(memoryEnabled = !it.memoryEnabled) }
        persistSettings()
    }

    fun toggleNotificationsEnabled() {
        _settings.update { it.copy(notificationsEnabled = !it.notificationsEnabled) }
        persistSettings()
    }

    fun toggleBackgroundTasks() {
        _settings.update { it.copy(backgroundTasksEnabled = !it.backgroundTasksEnabled) }
        persistSettings()
    }

    fun toggleAutomationApproval() {
        _settings.update { it.copy(automationRequireApproval = !it.automationRequireApproval) }
        persistSettings()
    }

    fun togglePrivacyRedaction() {
        _settings.update { it.copy(privacyRedactionEnabled = !it.privacyRedactionEnabled) }
        persistSettings()
    }

    fun sendUserMessage(text: String, attachmentLabel: String? = null) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() && attachmentLabel == null) return
        val content = if (trimmed.isEmpty()) "پیوست ارسال شد" else trimmed
        val now = System.currentTimeMillis()
        val timeLabel = currentTimeLabel()
        val isFa = _settings.value.language == AppLanguage.FA

        val userEntity = MessageEntity(
            id = "u-${UUID.randomUUID()}",
            conversationId = activeConversationId,
            isUser = true,
            text = content,
            timestampLabel = timeLabel,
            attachmentLabel = attachmentLabel,
            tokenCount = 0,
            createdAtMillis = now
        )

        val historySnapshot = _messages.value
            .filterNot { it.id == "msg-welcome" }
            .map { AiMessage(isUser = it.isUser, text = it.text) }

        if (database == null) {
            _messages.update {
                it + ChatMessage(userEntity.id, true, content, timeLabel, attachmentLabel)
            }
            return
        }

        _isSendingMessage.value = true
        viewModelScope.launch {
            database.conversationDao().upsert(
                ConversationEntity(
                    id = activeConversationId,
                    title = content.take(32),
                    preview = content.take(64),
                    updatedAtMillis = now
                )
            )
            database.messageDao().upsert(userEntity)

            val apiKey = secureStorage?.getApiKey().orEmpty()
            val provider = providerRegistry?.get(_settings.value.aiProvider) ?: providerRegistry?.defaultProvider()
            val replyText: String
            val usedTokens: Int

            if (provider != null && apiKey.isNotBlank()) {
                val sysPrompt = if (isFa) {
                    "تو NOVA، دستیار هوشمند اندروید هستی. دقیق، فنی و به زبان فارسی پاسخ بده."
                } else {
                    "You are NOVA, an Android AI assistant. Respond accurately and concisely in English."
                }
                when (val result = provider.sendMessage(
                    apiKey = apiKey,
                    request = AiRequest(
                        model = _settings.value.selectedModel,
                        systemInstruction = sysPrompt,
                        history = historySnapshot,
                        userPrompt = content
                    )
                )) {
                    is AiResult.Success -> {
                        replyText = result.data.text
                        usedTokens = result.data.usage.totalTokens
                        _connectionStatus.value = ConnectionStatus.CONNECTED
                        _connectionMessage.value = ""
                    }
                    is AiResult.Failure -> {
                        replyText = if (isFa) result.messageFa else result.messageEn
                        usedTokens = 0
                        _connectionStatus.value = ConnectionStatus.ERROR
                        _connectionMessage.value = replyText
                    }
                }
            } else {
                replyText = if (isFa) {
                    "پیام شما در Room ذخیره شد. برای دریافت پاسخ واقعی Gemini، کلید API را در تنظیمات > پیکربندی API وارد کنید."
                } else {
                    "Message saved to Room. Add a Gemini API key in Settings > API Configuration for live replies."
                }
                usedTokens = 0
            }

            database.messageDao().upsert(
                MessageEntity(
                    id = "a-${UUID.randomUUID()}",
                    conversationId = activeConversationId,
                    isUser = false,
                    text = replyText,
                    timestampLabel = currentTimeLabel(),
                    tokenCount = usedTokens,
                    createdAtMillis = System.currentTimeMillis()
                )
            )
            _isSendingMessage.value = false
        }
    }

    fun selectConversation(conversationId: String) {
        activeConversationId = conversationId
        observeMessages(conversationId)
    }

    fun startNewConversation() {
        val id = "conv-${UUID.randomUUID()}"
        activeConversationId = id
        val isFa = _settings.value.language == AppLanguage.FA
        viewModelScope.launch {
            database?.conversationDao()?.upsert(
                ConversationEntity(
                    id = id,
                    title = if (isFa) "مکالمه جدید" else "New Chat",
                    preview = if (isFa) "آماده گفتگو" else "Ready to chat",
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        }
        observeMessages(id)
    }

    fun startAgentTask(requestText: String) {
        orchestrator?.let {
            it.startTask(
                userRequest = requestText,
                language = _settings.value.language,
                model = _settings.value.selectedModel,
                requireApprovalForRisky = _settings.value.automationRequireApproval
            )
            return
        }
        agentJob?.cancel()
        timerJob?.cancel()
        val isFa = _settings.value.language == AppLanguage.FA
        val cleanRequest = requestText.trim().ifEmpty {
            if (isFa) "بررسی وضعیت دستگاه و آماده‌سازی خلاصه وظایف" else "Check device readiness and summarize tasks"
        }
        val runId = "run-${UUID.randomUUID()}"
        val initialSteps = listOf(
            AgentStep(1, "درک هدف کاربر", "Parse user intent", "intent_parser", RiskLevel.LOW, AgentLifecycleState.PLANNING),
            AgentStep(2, "گردآوری وضعیت و حافظه", "Collect context & memory", "memory_reader", RiskLevel.LOW, AgentLifecycleState.IDLE),
            AgentStep(3, "ارسال خلاصه بیرونی (نیازمند تأیید)", "Send external summary (approval)", "messaging_dispatch", RiskLevel.HIGH, AgentLifecycleState.IDLE),
            AgentStep(4, "راستی‌آزمایی و ثبت گزارش", "Verify output & log report", "verifier", RiskLevel.LOW, AgentLifecycleState.IDLE)
        )
        val startMillis = System.currentTimeMillis()
        _agentState.value = AgentTaskState(
            taskTitleFa = "وظیفه فعال Agent",
            taskTitleEn = "Active Agent Task",
            userRequest = cleanRequest,
            lifecycle = AgentLifecycleState.PLANNING,
            startedAtMillis = startMillis,
            elapsedSeconds = 0L,
            steps = initialSteps,
            statusNoteFa = "در حال تولید برنامه عملیاتی…",
            statusNoteEn = "Building execution plan…"
        )
        persistAgentRun(runId, cleanRequest, AgentLifecycleState.PLANNING, startMillis, 0L, initialSteps)
        startTimer(startMillis)

        agentJob = viewModelScope.launch {
            delay(800)
            val s2 = initialSteps.map {
                when (it.index) {
                    1 -> it.copy(status = AgentLifecycleState.COMPLETED, output = "Intent parsed safely.")
                    2 -> it.copy(status = AgentLifecycleState.RUNNING)
                    else -> it
                }
            }
            _agentState.update {
                it.copy(
                    lifecycle = AgentLifecycleState.RUNNING,
                    steps = s2,
                    lastToolOutput = "intent_parser -> OK",
                    statusNoteFa = "در حال اجرای گام ۲ از ۴…",
                    statusNoteEn = "Executing step 2 of 4…"
                )
            }
            delay(900)
            val s3 = s2.map {
                when (it.index) {
                    2 -> it.copy(status = AgentLifecycleState.COMPLETED, output = "Loaded ${_memories.value.size} memory items.")
                    3 -> it.copy(status = AgentLifecycleState.WAITING_APPROVAL)
                    else -> it
                }
            }
            _agentState.update {
                it.copy(
                    lifecycle = AgentLifecycleState.WAITING_APPROVAL,
                    pendingApprovalReasonFa = "گام ۳ سطح ریسک HIGH دارد و نیازمند تأیید صریح شماست.",
                    pendingApprovalReasonEn = "Step 3 is HIGH risk and requires your explicit approval.",
                    steps = s3,
                    lastToolOutput = "memory_reader -> ${_memories.value.size} entries",
                    statusNoteFa = "متوقف‌شده برای تأیید امنیتی کاربر.",
                    statusNoteEn = "Paused awaiting user security approval."
                )
            }
            persistAgentRun(runId, cleanRequest, AgentLifecycleState.WAITING_APPROVAL, startMillis, _agentState.value.elapsedSeconds, s3)
        }
    }

    private fun persistAgentRun(
        runId: String,
        userRequest: String,
        lifecycle: AgentLifecycleState,
        startedAtMillis: Long,
        elapsedSeconds: Long,
        steps: List<AgentStep>
    ) {
        val db = database ?: return
        viewModelScope.launch {
            db.agentDao().upsertRun(
                AgentRunEntity(
                    id = runId,
                    title = userRequest.take(30),
                    userRequest = userRequest,
                    lifecycle = lifecycle.name,
                    startedAtMillis = startedAtMillis,
                    elapsedSeconds = elapsedSeconds
                )
            )
            db.agentDao().upsertSteps(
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

    fun approveAgentAction() {
        orchestrator?.let { it.approvePending(); return }
        val current = _agentState.value
        if (current.lifecycle != AgentLifecycleState.WAITING_APPROVAL &&
            current.lifecycle != AgentLifecycleState.WAITING_USER
        ) return
        agentJob?.cancel()
        agentJob = viewModelScope.launch {
            _agentState.update {
                it.copy(
                    lifecycle = AgentLifecycleState.RUNNING,
                    pendingApprovalReasonFa = null,
                    pendingApprovalReasonEn = null,
                    steps = it.steps.map { s -> if (s.index == 3) s.copy(status = AgentLifecycleState.RUNNING) else s },
                    statusNoteFa = "تأیید دریافت شد؛ در حال اجرای گام ۳…",
                    statusNoteEn = "Approval granted; executing step 3…"
                )
            }
            delay(800)
            _agentState.update {
                it.copy(
                    lifecycle = AgentLifecycleState.RETRYING,
                    steps = it.steps.map { s ->
                        when (s.index) {
                            3 -> s.copy(status = AgentLifecycleState.COMPLETED, output = "Approved step completed.")
                            4 -> s.copy(status = AgentLifecycleState.RUNNING)
                            else -> s
                        }
                    },
                    lastToolOutput = "messaging_dispatch -> OK",
                    statusNoteFa = "در حال راستی‌آزمایی نهایی…",
                    statusNoteEn = "Running final verification…"
                )
            }
            delay(600)
            timerJob?.cancel()
            val finalSteps = _agentState.value.steps.map { s ->
                if (s.index == 4) s.copy(status = AgentLifecycleState.COMPLETED, output = "All steps verified.") else s
            }
            _agentState.update {
                it.copy(
                    lifecycle = AgentLifecycleState.COMPLETED,
                    steps = finalSteps,
                    lastToolOutput = "verifier -> PASSED",
                    statusNoteFa = "وظیفه با موفقیت تکمیل شد.",
                    statusNoteEn = "Task completed successfully."
                )
            }
            persistAgentRun(
                "run-${UUID.randomUUID()}",
                _agentState.value.userRequest,
                AgentLifecycleState.COMPLETED,
                _agentState.value.startedAtMillis ?: System.currentTimeMillis(),
                _agentState.value.elapsedSeconds,
                finalSteps
            )
        }
    }

    fun pauseAgent() {
        orchestrator?.let { it.pause(); return }
        if (_agentState.value.lifecycle == AgentLifecycleState.RUNNING ||
            _agentState.value.lifecycle == AgentLifecycleState.PLANNING
        ) {
            agentJob?.cancel()
            _agentState.update {
                it.copy(
                    lifecycle = AgentLifecycleState.PAUSED,
                    statusNoteFa = "اجرا موقتاً متوقف شد.",
                    statusNoteEn = "Execution paused."
                )
            }
        }
    }

    fun resumeAgent() {
        orchestrator?.let { it.resume(); return }
        if (_agentState.value.lifecycle == AgentLifecycleState.PAUSED) {
            _agentState.update {
                it.copy(
                    lifecycle = AgentLifecycleState.WAITING_APPROVAL,
                    pendingApprovalReasonFa = "ادامه اجرا نیازمند تأیید گام ۳ است.",
                    pendingApprovalReasonEn = "Resuming requires approval for step 3.",
                    statusNoteFa = "آماده تأیید برای ادامه.",
                    statusNoteEn = "Ready for approval to resume."
                )
            }
        }
    }

    fun cancelAgent() {
        orchestrator?.let { it.cancelAll(); return }
        agentJob?.cancel()
        timerJob?.cancel()
        _agentState.update {
            it.copy(
                lifecycle = AgentLifecycleState.CANCELLED,
                pendingApprovalReasonFa = null,
                pendingApprovalReasonEn = null,
                steps = it.steps.map { step ->
                    if (step.status == AgentLifecycleState.RUNNING ||
                        step.status == AgentLifecycleState.WAITING_APPROVAL ||
                        step.status == AgentLifecycleState.PLANNING
                    ) step.copy(status = AgentLifecycleState.CANCELLED) else step
                },
                statusNoteFa = "عملیات با Kill Switch لغو شد.",
                statusNoteEn = "Operation cancelled via Kill Switch."
            )
        }
    }

    private fun startTimer(startMillis: Long) {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000)
                val elapsed = (System.currentTimeMillis() - startMillis) / 1000L
                _agentState.update { it.copy(elapsedSeconds = elapsed) }
            }
        }
    }

    fun setVoicePermission(granted: Boolean) {
        _voiceState.update { it.copy(permissionGranted = granted) }
    }

    fun toggleVoiceListening() {
        val next = !_voiceState.value.isListening
        val isFa = _voiceState.value.selectedLanguage == AppLanguage.FA
        _voiceState.update {
            it.copy(
                isListening = next,
                transcript = if (next) {
                    if (isFa) "در حال شنیدن… (آماده اتصال SpeechRecognizer در مرحله ۴–۵)" else "Listening… (Ready for SpeechRecognizer)"
                } else {
                    if (isFa) "شنیدن متوقف شد." else "Listening stopped."
                },
                statusFa = if (next) "میکروفون فعال است" else "آماده شنیدن فرمان صوتی",
                statusEn = if (next) "Microphone active" else "Ready to listen"
            )
        }
    }

    fun toggleTool(toolId: String) {
        val updated = _tools.value.map {
            if (it.id == toolId) it.copy(isEnabled = !it.isEnabled) else it
        }
        _tools.value = updated
        val prefs = preferencesStore ?: return
        viewModelScope.launch {
            prefs.saveEnabledTools(updated.filter { it.isEnabled }.map { it.id }.toSet())
        }
    }

    fun addMemory(scope: MemoryScope, title: String, content: String) {
        val t = title.trim()
        val c = content.trim()
        if (t.isEmpty() || c.isEmpty()) return
        val id = "mem-${UUID.randomUUID()}"
        val now = System.currentTimeMillis()
        if (database == null) {
            _memories.update {
                listOf(MemoryEntry(id, scope, t, c, formatMillis(now))) + it
            }
            return
        }
        viewModelScope.launch {
            database.memoryDao().upsert(DbMemoryEntity(id, scope.name, t, c, now))
        }
    }

    fun updateMemory(id: String, title: String, content: String) {
        val t = title.trim()
        val c = content.trim()
        val existing = _memories.value.find { it.id == id } ?: return
        val now = System.currentTimeMillis()
        if (database == null) {
            _memories.update { list ->
                list.map { if (it.id == id) it.copy(title = t, content = c, updatedAt = formatMillis(now)) else it }
            }
            return
        }
        viewModelScope.launch {
            database.memoryDao().upsert(DbMemoryEntity(id, existing.scope.name, t, c, now))
        }
    }

    fun deleteMemory(id: String) {
        if (database == null) {
            _memories.update { list -> list.filterNot { it.id == id } }
            return
        }
        viewModelScope.launch {
            database.memoryDao().deleteById(id)
        }
    }

    fun deleteHistoryItem(id: String) {
        if (database == null) {
            _history.update { list -> list.filterNot { it.id == id } }
            if (_history.value.isEmpty()) _historyLoadState.value = HistoryLoadState.EMPTY
            return
        }
        viewModelScope.launch {
            database.agentDao().deleteRun(id)
            database.conversationDao().deleteById(id)
        }
    }

    fun clearAllHistory() {
        if (database == null) {
            _history.value = emptyList()
            _historyLoadState.value = HistoryLoadState.EMPTY
            return
        }
        viewModelScope.launch {
            database.agentDao().clearAllRuns()
            database.messageDao().clearAll()
            database.conversationDao().clearAll()
        }
    }

    fun clearAllMemories() {
        if (database == null) {
            _memories.value = emptyList()
            return
        }
        viewModelScope.launch {
            database.memoryDao().clearAll()
        }
    }

    fun simulateHistoryState(state: HistoryLoadState) {
        _historyLoadState.value = state
    }

    private fun defaultTools(): List<NovaToolItem> {
        val notifPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.POST_NOTIFICATIONS
        } else null
        return listOf(
            NovaToolItem("sys", ToolCategory.SYSTEM, "کنترل سیستم و تنظیمات", "System Controls", "باز کردن تنظیمات و نمایش وضعیت دستگاه", "Open settings and inspect device status", RiskLevel.LOW, "None", null, true),
            NovaToolItem("web", ToolCategory.WEB, "جستجو و مرور وب", "Web Search & Browse", "استخراج اطلاعات به‌روز از وب", "Retrieve live information from the web", RiskLevel.MEDIUM, "INTERNET", Manifest.permission.INTERNET, true),
            NovaToolItem("cam", ToolCategory.CAMERA, "تحلیل دوربین و تصویر", "Camera Vision", "اسکن تصویر با CameraX و تحلیل", "Capture and analyze frames with CameraX", RiskLevel.MEDIUM, "CAMERA", Manifest.permission.CAMERA, false),
            NovaToolItem("voice", ToolCategory.VOICE, "تشخیص و تولید صدا", "Voice STT/TTS", "گفتگوی صوتی دوزبانه", "Bilingual voice interaction", RiskLevel.MEDIUM, "RECORD_AUDIO", Manifest.permission.RECORD_AUDIO, false),
            NovaToolItem("file", ToolCategory.FILE, "مدیریت فایل‌ها", "File Access", "انتخاب و خلاصه‌سازی اسناد", "Pick and summarize documents", RiskLevel.MEDIUM, "Storage Access Framework", null, true),
            NovaToolItem("notif", ToolCategory.NOTIFICATION, "خواندن اعلان‌ها", "Notification Reader", "مدیریت اعلان‌ها با مجوز دستی", "Read notifications via special access", RiskLevel.HIGH, "NotificationListener / POST_NOTIFICATIONS", notifPerm, false),
            NovaToolItem("cal", ToolCategory.CALENDAR, "تقویم و یادآور", "Calendar & Reminders", "ساخت و بررسی رویدادها با تأیید", "Read and draft calendar events", RiskLevel.MEDIUM, "Calendar Permission", null, false),
            NovaToolItem("msg", ToolCategory.MESSAGING, "پیام‌رسانی و ایمیل", "Messaging & Email", "ارسال فقط با تأیید صریح کاربر", "Send only with explicit approval", RiskLevel.HIGH, "Explicit Approval", null, false),
            NovaToolItem("mem", ToolCategory.MEMORY, "مدیریت حافظه", "Memory Engine", "خواندن/نوشتن حافظه بلندمدت و موقت", "Read/write short and long-term memory", RiskLevel.LOW, "Local Encrypted Store", null, true),
            NovaToolItem("auto", ToolCategory.AUTOMATION, "اتوماسیون و پرداخت", "Automation & Critical", "عملیات حساس نیازمند تأیید بحرانی", "Sensitive actions requiring critical confirmation", RiskLevel.CRITICAL, "Critical Gate + Special Access", null, false)
        )
    }

    override fun onCleared() {
        super.onCleared()
        agentJob?.cancel()
        timerJob?.cancel()
        messageObserverJob?.cancel()
    }

    companion object {
        private const val DEFAULT_CONVERSATION_ID = "conv-main"

        private fun currentTimeLabel(): String =
            SimpleDateFormat("HH:mm", Locale.US).format(Date())

        private fun formatMillis(millis: Long): String =
            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(millis))

        fun factory(
            database: NovaDatabase,
            secureStorage: SecureStorageManager,
            preferencesStore: PreferencesStore,
            providerRegistry: ProviderRegistry,
            toolRegistry: ToolRegistry
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return NovaStateHolder(
                    database = database,
                    secureStorage = secureStorage,
                    preferencesStore = preferencesStore,
                    providerRegistry = providerRegistry,
                    toolRegistry = toolRegistry
                ) as T
            }
        }
    }
}
