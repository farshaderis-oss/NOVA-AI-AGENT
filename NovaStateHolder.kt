package com.example.novaaiagent.data

import android.Manifest
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.room.withTransaction
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.novaaiagent.agent.AgentOrchestrator
import com.example.novaaiagent.agent.AgentEvent
import com.example.novaaiagent.agent.ToolRegistry
import com.example.novaaiagent.agent.ChatToolPlan
import com.example.novaaiagent.agent.ChatToolRouter
import com.example.novaaiagent.agent.AgentTextTarget
import com.example.novaaiagent.agent.IntelligentAgentEngine
import com.example.novaaiagent.agent.IndependentAnswerReview
import com.example.novaaiagent.agent.VerifiedArithmetic
import com.example.novaaiagent.agent.BackgroundAgentPolicy
import com.example.novaaiagent.agent.BackgroundAnalysisPolicy
import com.example.novaaiagent.agent.AgentAccuracyProbe
import com.example.novaaiagent.agent.AgentMissionPlanner
import com.example.novaaiagent.agent.AgentMissionEngine
import com.example.novaaiagent.agent.AgentPerformance
import com.example.novaaiagent.worker.BackgroundTaskScheduler
import kotlinx.coroutines.withTimeoutOrNull
import com.example.novaaiagent.core.ai.AiMessage
import com.example.novaaiagent.core.ai.LanguageBridgeMode
import com.example.novaaiagent.core.ai.BridgePackStatus
import com.example.novaaiagent.core.ai.BridgeProbeEngine
import com.example.novaaiagent.core.ai.BridgeProbeResult
import com.example.novaaiagent.core.ai.BridgeProbeStatus
import kotlinx.coroutines.CancellationException
import com.example.novaaiagent.platform.localai.MlKitLanguageBridge
import com.example.novaaiagent.platform.localai.NovaDownloadCoordinator
import android.net.Uri
import com.example.novaaiagent.core.ai.AiRequest
import com.example.novaaiagent.core.ai.AiResult
import com.example.novaaiagent.core.ai.FallbackModelEntry
import com.example.novaaiagent.core.ai.LocalServerPreset
import com.example.novaaiagent.core.ai.OpenRouterProvider
import com.example.novaaiagent.core.ai.OpenAiCompatibleProvider
import com.example.novaaiagent.core.ai.ProviderCatalog
import com.example.novaaiagent.core.ai.ProviderRegistry
import com.example.novaaiagent.core.ai.ProviderConnectionStatus
import com.example.novaaiagent.core.ai.ProviderErrorClassifier
import com.example.novaaiagent.core.ai.ProviderConnectionProbe
import com.example.novaaiagent.data.local.LocalModelEntity
import com.example.novaaiagent.platform.localai.LocalEngineStatus
import com.example.novaaiagent.platform.localai.LocalInferenceEngine
import com.example.novaaiagent.platform.localai.LocalModelFile
import com.example.novaaiagent.platform.localai.SharedModelCandidate
import com.example.novaaiagent.platform.localai.ModelBackupResult
import com.example.novaaiagent.platform.localai.LocalModelDownloader
import com.example.novaaiagent.platform.localai.DirectModelCatalog
import com.example.novaaiagent.platform.localai.ModelDownloadState
import com.example.novaaiagent.platform.localai.ModelDownloadStatus
import com.example.novaaiagent.platform.voice.VoiceEngine
import com.example.novaaiagent.core.security.SecureStorageManager
import com.example.novaaiagent.core.security.SecurityGuard
import com.example.novaaiagent.core.security.EmergencyCommand
import com.example.novaaiagent.data.local.AgentRunEntity
import com.example.novaaiagent.data.local.AgentStepEntity
import com.example.novaaiagent.data.local.ConversationEntity
import com.example.novaaiagent.data.local.MemoryEntity as DbMemoryEntity
import com.example.novaaiagent.data.local.MessageEntity
import com.example.novaaiagent.data.local.MessageReportEntity
import com.example.novaaiagent.data.local.MessageDao
import com.example.novaaiagent.data.local.NovaDatabase
import com.example.novaaiagent.data.preferences.PreferencesStore
import com.example.novaaiagent.domain.model.AgentLifecycleState
import com.example.novaaiagent.domain.model.AgentStep
import com.example.novaaiagent.domain.model.AgentTaskState
import com.example.novaaiagent.domain.model.AgentRolePreset
import com.example.novaaiagent.domain.model.AppLanguage
import com.example.novaaiagent.domain.model.ChatMessage
import com.example.novaaiagent.domain.model.MessageFeedback
import com.example.novaaiagent.domain.model.MessageReportReason
import com.example.novaaiagent.domain.model.ReplyQuote
import com.example.novaaiagent.feature.chat.MessageActionLogic
import com.example.novaaiagent.domain.model.ConnectionStatus
import com.example.novaaiagent.domain.model.ConversationSummary
import com.example.novaaiagent.domain.model.HistoryLoadState
import com.example.novaaiagent.domain.model.HistoryRecord
import com.example.novaaiagent.domain.model.HistoryType
import com.example.novaaiagent.domain.model.LiveMonitorState
import com.example.novaaiagent.domain.model.AgentActionEvent
import com.example.novaaiagent.domain.model.AgentActionKind
import kotlinx.coroutines.ensureActive
import com.example.novaaiagent.domain.model.MemoryEntry
import com.example.novaaiagent.domain.model.MemoryScope
import com.example.novaaiagent.domain.model.NovaAppearanceStyle
import com.example.novaaiagent.domain.model.NovaSettingsState
import com.example.novaaiagent.domain.model.NovaToolItem
import com.example.novaaiagent.domain.model.RiskLevel
import com.example.novaaiagent.domain.model.ToolCategory
import com.example.novaaiagent.domain.model.VoiceSessionState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.io.IOException
import java.util.UUID

class NovaStateHolder(
    private val database: NovaDatabase? = null,
    private val secureStorage: SecureStorageManager? = null,
    private val preferencesStore: PreferencesStore? = null,
    private val providerRegistry: ProviderRegistry? = null,
    private val toolRegistry: ToolRegistry? = null,
    private val openRouterProvider: OpenRouterProvider? = null,
    private val localInferenceEngine: LocalInferenceEngine? = null,
    private val onLocalServerBaseUrlChanged: ((String) -> Unit)? = null,
    private val onProviderBaseUrlChanged: ((String, String) -> Unit)? = null,
    private val voiceEngine: VoiceEngine? = null,
    private val securityGuard: SecurityGuard? = null,
    private val localModelDownloader: LocalModelDownloader? = null,
    private val languageBridge: MlKitLanguageBridge? = null,
    private val downloadCoordinator: NovaDownloadCoordinator? = null,
    private val backgroundTaskScheduler: BackgroundTaskScheduler? = null
) : ViewModel() {
    private val credentialRepository: ProviderCredentialRepository? = secureStorage?.let(::ProviderCredentialRepository)

    private val orchestrator: AgentOrchestrator? = toolRegistry?.let {
        AgentOrchestrator(
            scope = viewModelScope,
            toolRegistry = it,
            agentDao = database?.agentDao(),
            providerRegistry = providerRegistry,
            secureStorage = secureStorage,
            securityGuard = securityGuard ?: SecurityGuard(it.all().associate { tool -> tool.id to tool.riskLevel }),
            isToolEnabled = { tool -> isAgentToolEnabled(tool.category) }
        )
    }

    private var activeConversationId: String = DEFAULT_CONVERSATION_ID

    private val _providerConfigs = MutableStateFlow<Map<String, com.example.novaaiagent.data.preferences.ProviderConnectionConfig>>(emptyMap())
    val providerConfigs: StateFlow<Map<String, com.example.novaaiagent.data.preferences.ProviderConnectionConfig>> = _providerConfigs.asStateFlow()

    fun getProviderConfig(providerId: String) = _providerConfigs.value[providerId]

    private val _settings = MutableStateFlow(NovaSettingsState(aiProvider = "local_mediapipe", selectedModel = "gemma3-1b-it-mediapipe"))
    val settings: StateFlow<NovaSettingsState> = _settings.asStateFlow()
    private val _settingsReady = MutableStateFlow(preferencesStore == null)
    val settingsReady: StateFlow<Boolean> = _settingsReady.asStateFlow()

    private val _emptyFallback = MutableStateFlow<List<FallbackModelEntry>>(emptyList())
    private val _localModelCatalog = MutableStateFlow<List<LocalModelEntity>>(seedOfflineModelsList())
    val localModelCatalog: StateFlow<List<LocalModelEntity>> = _localModelCatalog.asStateFlow()

    private val _ramKillNotice = MutableStateFlow("")
    val ramKillNotice: StateFlow<String> = _ramKillNotice.asStateFlow()
    val fallbackEntries: StateFlow<List<FallbackModelEntry>>
        get() = openRouterProvider?.fallbackManager?.entries ?: _emptyFallback

    private val _emptyLocalStatus = MutableStateFlow(LocalEngineStatus())
    val localEngineStatus: StateFlow<LocalEngineStatus>
        get() = localInferenceEngine?.status ?: _emptyLocalStatus

    private val _emptyLocalModels = MutableStateFlow<List<LocalModelFile>>(emptyList())
    val localModels: StateFlow<List<LocalModelFile>>
        get() = localInferenceEngine?.models ?: _emptyLocalModels

    private val _sharedModelCandidates = MutableStateFlow<List<SharedModelCandidate>>(emptyList())
    val sharedModelCandidates = _sharedModelCandidates.asStateFlow()
    private val _modelStorageBusy = MutableStateFlow(false)
    val modelStorageBusy = _modelStorageBusy.asStateFlow()
    private val _modelStorageNotice = MutableStateFlow("")
    val modelStorageNotice = _modelStorageNotice.asStateFlow()
    private val emptyBackupFolder = MutableStateFlow<String?>(null)
    val modelBackupFolder: StateFlow<String?> get() = localInferenceEngine?.backupFolder ?: emptyBackupFolder
    private val emptyBackupResult = MutableStateFlow<ModelBackupResult?>(null)
    val modelBackupResult: StateFlow<ModelBackupResult?> get() = localInferenceEngine?.backupResult ?: emptyBackupResult

    private fun storageOperation(block: suspend (LocalInferenceEngine) -> Unit) {
        val engine = localInferenceEngine ?: return
        if (modelDownloadRunning.value || !_modelStorageBusy.compareAndSet(false, true)) return
        _modelStorageNotice.value = ""
        viewModelScope.launch {
            try { block(engine) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { storageNotice("دسترسی به پوشه یا فایل ممکن نبود.", "Could not access folder or file.") }
            finally { _modelStorageBusy.value = false }
        }
    }

    private fun storageNotice(fa: String, en: String) {
        _modelStorageNotice.value = if (_settings.value.language == AppLanguage.FA) fa else en
    }

    fun scanSharedModelFolder(uri: Uri) = storageOperation { engine ->
        _sharedModelCandidates.value = emptyList()
        val result = engine.scanSharedFolder(uri)
        _sharedModelCandidates.value = result.files
        storageNotice(
            "تعداد فایل‌های مدل: ${result.files.size}" + if (result.truncated) " (اسکن محدود؛ پوشه کوچک‌تر انتخاب کن)" else "",
            "Model files found: ${result.files.size}" + if (result.truncated) " (scan bounded; choose a smaller folder)" else ""
        )
    }

    fun reportDefaultStorageDenied() {
        storageNotice("دسترسی فایل‌های نوا داده نشد؛ دانلود آغاز نشد.", "NOVA storage permission denied; download did not start.")
    }

    fun prepareDefaultModelStorage(syncTranslation: Boolean = true, onReady: () -> Unit = {}) {
        val engine = localInferenceEngine ?: return
        if (modelDownloadRunning.value || !_modelStorageBusy.compareAndSet(false, true)) return
        viewModelScope.launch {
            var ready = false
            try {
                ready = engine.configureDefaultBackupFolder(syncTranslation)
                if (ready) {
                    storageNotice("پوشه NOVA AGENT DOWNLOAD آماده است.", "NOVA AGENT DOWNLOAD ready.")
                } else reportDefaultStorageDenied()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { ready = false; storageNotice("خواندن پوشه نوا ممکن نبود؛ دانلود شروع نشد.", "NOVA folder unavailable; download not started.") }
            finally { _modelStorageBusy.value = false }
            if (ready) onReady()
        }
    }

    fun configureModelBackupFolder(uri: Uri) = storageOperation { engine ->
        if (engine.configureBackupFolder(uri)) {
            val result = engine.scanSharedFolder(uri)
            _sharedModelCandidates.value = result.files
            storageNotice("پوشه ماندگار فعال شد؛ ${result.files.size} فایل یافت شد.", "Persistent model folder enabled; ${result.files.size} files found.")
        } else storageNotice("پوشه محلی قابل‌نوشتن انتخاب کن؛ پوشه ابری مجاز نیست.", "Select a writable local folder; cloud folders are not supported.")
    }

    fun forgetModelBackupFolder() = storageOperation { engine ->
        engine.forgetBackupFolder()
        _sharedModelCandidates.value = emptyList()
        storageNotice("اتصال پوشه قطع شد؛ هیچ فایلی حذف نشد.", "Folder disconnected; no files deleted.")
    }

    fun backupLocalModel(path: String) = storageOperation { engine ->
        when (engine.backupLocalModel(path)) {
            ModelBackupResult.SAVED -> storageNotice("نسخه ماندگار با بررسی SHA-256 ذخیره شد.", "Persistent copy verified with SHA-256.")
            ModelBackupResult.NOT_CONFIGURED -> storageNotice("ابتدا دسترسی پوشه NOVA AGENT DOWNLOAD را فعال کن.", "Enable NOVA AGENT DOWNLOAD first.")
            ModelBackupResult.FAILED -> storageNotice("پشتیبان ذخیره نشد؛ فضای آزاد یا فایل هم‌نام را بررسی کن.", "Backup failed; check free space or conflicting file.")
        }
    }

    private val _languageBridgeModes = MutableStateFlow<Map<String, LanguageBridgeMode>>(emptyMap())
    val languageBridgeModes = _languageBridgeModes.asStateFlow()
    private val _emptyBridgeStatus = MutableStateFlow(BridgePackStatus.UNKNOWN)
    val languageBridgeStatus: StateFlow<BridgePackStatus> get() = languageBridge?.status ?: _emptyBridgeStatus
    private val _emptyBridgeErrorCode = MutableStateFlow<Int?>(null)
    val languageBridgeErrorCode: StateFlow<Int?> get() = languageBridge?.errorCode ?: _emptyBridgeErrorCode
    private var bridgeDownloadJob: Job? = null
    private val _bridgeCheckRunning = MutableStateFlow(false)
    val bridgeCheckRunning = _bridgeCheckRunning.asStateFlow()
    private val _bridgeLastCheck = MutableStateFlow<Pair<Long, BridgePackStatus>?>(null)
    val bridgeLastCheck = _bridgeLastCheck.asStateFlow()
    private val _bridgeProbe = MutableStateFlow(BridgeProbeResult())
    val bridgeProbe = _bridgeProbe.asStateFlow()
    private val _emptyBridgeRunning = MutableStateFlow(false)
    val bridgeDownloadRunning: StateFlow<Boolean> get() = downloadCoordinator?.bridgeRunning ?: _emptyBridgeRunning
    private val emptyServiceError = MutableStateFlow<String?>(null)
    val downloadServiceError: StateFlow<String?> get() = downloadCoordinator?.error ?: emptyServiceError

    fun setLanguageBridgeMode(modelName: String, mode: LanguageBridgeMode) {
        if (localEngineStatus.value.loadedModelName != modelName) return
        val prefs = preferencesStore ?: return
        viewModelScope.launch {
            if (mode in setOf(LanguageBridgeMode.AUTO, LanguageBridgeMode.ENHANCED) && languageBridge?.ready() != true) return@launch
            if (localEngineStatus.value.loadedModelName == modelName) prefs.saveLanguageBridgeMode(modelName, mode)
        }
    }

    fun refreshLanguageBridge() {
        if (bridgeDownloadJob?.isActive == true || bridgeDownloadRunning.value) return
        val bridge = languageBridge
        if (bridge == null) {
            _bridgeLastCheck.value = System.currentTimeMillis() to BridgePackStatus.ERROR
            return
        }
        bridgeDownloadJob = viewModelScope.launch {
            _bridgeCheckRunning.value = true
            try {
                bridge.refresh()
            } finally {
                _bridgeLastCheck.value = System.currentTimeMillis() to bridge.status.value
                if (bridge.status.value != BridgePackStatus.READY &&
                    _bridgeProbe.value.engine == BridgeProbeEngine.ML_KIT) _bridgeProbe.value = BridgeProbeResult()
                _bridgeCheckRunning.value = false
            }
        }
    }

    fun testLanguageBridge() {
        if (bridgeDownloadJob?.isActive == true || bridgeDownloadRunning.value) return
        val bridge = languageBridge ?: return
        bridgeDownloadJob = viewModelScope.launch {
            _bridgeProbe.value = BridgeProbeResult(BridgeProbeStatus.RUNNING)
            try {
                _bridgeProbe.value = bridge.probe(_settings.value.language == AppLanguage.FA) { engine ->
                    _bridgeProbe.value = BridgeProbeResult(BridgeProbeStatus.RUNNING, engine = engine)
                }
            } catch (cancelled: CancellationException) {
                _bridgeProbe.value = _bridgeProbe.value.copy(status = BridgeProbeStatus.STOPPED)
                throw cancelled
            } catch (_: Exception) {
                _bridgeProbe.value = _bridgeProbe.value.copy(status = BridgeProbeStatus.ERROR, diagnosticCode = "RUNTIME_ERROR")
            }
        }
    }

    fun downloadLanguageBridge(wifiOnly: Boolean) {
        if (bridgeDownloadJob?.isActive == true || bridgeDownloadRunning.value) return
        _bridgeProbe.value = BridgeProbeResult()
        downloadCoordinator?.startBridge(wifiOnly)
    }

    fun stopWaitingForLanguageBridge() {
        bridgeDownloadJob?.cancel()
        downloadCoordinator?.cancelBridge()
    }

    private val emptyDownloadState = MutableStateFlow(ModelDownloadState())
    val modelDownloadState: StateFlow<ModelDownloadState> get() = localModelDownloader?.state ?: emptyDownloadState
    private val emptyPartialDownloads = MutableStateFlow<Map<String, Long>>(emptyMap())
    val partialModelDownloads: StateFlow<Map<String, Long>>
        get() = localModelDownloader?.partialDownloads ?: emptyPartialDownloads
    private val emptyModelRunning = MutableStateFlow(false)
    val modelDownloadRunning: StateFlow<Boolean> get() = downloadCoordinator?.modelRunning ?: emptyModelRunning

    private var lastAutomaticModelAttempt = -60_000L
    private var automaticModelPaused = false

    val disabledAgentProviders = providerRegistry?.availability?.disabled ?: MutableStateFlow(emptySet<String>())
    fun registeredAgentProviders(): List<Pair<String, String>> = providerRegistry?.listAll().orEmpty().map { it.id to it.displayName }
    private fun agentEnabled(id: String): Boolean = providerRegistry?.availability?.isEnabled(id) != false

    val disabledOpenRouterModels: StateFlow<Set<String>> = openRouterProvider?.fallbackManager?.disabledModelIds ?: MutableStateFlow(emptySet<String>())
    val openRouterModelProfiles = openRouterProvider?.modelProfiles ?: MutableStateFlow(emptyMap<String, com.example.novaaiagent.core.ai.AdaptiveModelProfile>())
    private val _openRouterBackupSlots = MutableStateFlow(secureStorage?.openRouterBackupSlots().orEmpty())
    val openRouterBackupSlots = _openRouterBackupSlots.asStateFlow()
    fun saveOpenRouterBackupKey(slot: Int, key: String): Boolean {
        val vault = secureStorage ?: return false
        val saved = vault.saveOpenRouterBackupKey(slot, key.trim())
        _openRouterBackupSlots.value = vault.openRouterBackupSlots()
        _connectionMessage.value = if (saved) {
            if (_settings.value.language == AppLanguage.FA) "کلید جایگزین رمزنگاری و ذخیره شد." else "Backup key securely saved."
        } else if (_settings.value.language == AppLanguage.FA) "کلید تکراری، نامعتبر یا ذخیره ناموفق است." else "Duplicate or invalid key, or secure save failed."
        return saved
    }
    fun removeOpenRouterBackupKey(slot: Int) {
        val vault = secureStorage ?: return
        val removed = vault.removeOpenRouterBackupKey(slot)
        _openRouterBackupSlots.value = vault.openRouterBackupSlots()
        _connectionMessage.value = if (removed) {
            if (_settings.value.language == AppLanguage.FA) "کلید جایگزین حذف شد." else "Backup key removed."
        } else if (_settings.value.language == AppLanguage.FA) "حذف کلید ناموفق بود." else "Key removal failed."
    }

    fun setOpenRouterModelEnabled(id: String, enabled: Boolean) {
        val manager = openRouterProvider?.fallbackManager ?: return
        if (id !in providerModels.value["openrouter"].orEmpty() && manager.entries.value.none { it.id == id }) return
        if (!manager.setModelEnabled(id, enabled))
            storageNotice("ذخیره وضعیت مدل ناموفق بود.", "Could not save model state.")
        if (!enabled && _settings.value.aiProvider == "openrouter" &&
            (_settings.value.selectedModel == id || !manager.canRouteModel(_settings.value.selectedModel))) stopReply()
    }

    fun setAgentProviderEnabled(id: String, enabled: Boolean) {
        val policy = providerRegistry?.availability ?: return
        if (providerRegistry.get(id) == null) return
        val saved = policy.setEnabled(id, enabled)
        if (!saved) storageNotice("ذخیره وضعیت ایجنت ناموفق بود؛ فعال‌سازی تأیید نشد.", "Could not save agent state; activation was not confirmed.")
        if (!enabled) {
            if (_settings.value.aiProvider == id) stopReply()
            if (id == "local_mediapipe") {
                automaticModelPaused = true
                downloadCoordinator?.cancelModel()
                backgroundTaskScheduler?.cancelAgentDiagnostics()
                viewModelScope.launch { localInferenceEngine?.unloadModel(onlyIfDisabled = true) }
            }
        } else if (saved && id == "local_mediapipe") {
            automaticModelPaused = false
            lastAutomaticModelAttempt = -60_000L
        }
        setProviderConnectionStatus(id, ProviderConnectionStatus.NOT_TESTED)
        if (_settings.value.aiProvider == id) {
            _connectionStatus.value = ConnectionStatus.OFFLINE
            _connectionMessage.value = if (_settings.value.language == AppLanguage.FA) {
                if (agentEnabled(id)) "ایجنت فعال است؛ اتصال هنوز آزمایش نشده است." else "ایجنت غیرفعال است."
            } else if (agentEnabled(id)) "Agent enabled; connection not tested." else "Agent disabled."
            _settings.update { it.copy(apiConfigured = agentEnabled(id) && isProviderConfigured(id)) }
            persistSettings()
        }
    }

    private fun enableLocalAgent(): Boolean {
        setAgentProviderEnabled("local_mediapipe", true)
        return agentEnabled("local_mediapipe")
    }

    /** Triggered by the initial offline session or a new message, not a polling loop. */
    fun ensureOfflineModel() {
        val engine = localInferenceEngine ?: return
        if (_settings.value.aiProvider != "local_mediapipe" || engine.status.value.loadedModelPath != null ||
            engine.status.value.isBusy || modelDownloadRunning.value || modelStorageBusy.value ||
            !engine.status.value.isArm64Supported || !agentEnabled("local_mediapipe") || automaticModelPaused) return
        if (!engine.hasDefaultStorageAccess() && engine.models.value.none { it.isManaged }) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastAutomaticModelAttempt < 60_000L) return
        lastAutomaticModelAttempt = now
        val selected = _settings.value.selectedModel
        val spec = DirectModelCatalog.models.firstOrNull { it.fileName == selected || it.id == selected }
        val imported = engine.models.value.firstOrNull { it.name == selected && it.isManaged && it.isMediaPipeCompatible }
        if (spec == null && imported != null) {
            storageOperation { if (it.loadModel(imported.path) && _settings.value.aiProvider == "local_mediapipe") updateProvider("local_mediapipe") }
        } else startModelPreparation(spec?.id ?: DirectModelCatalog.RECOMMENDED_ID, automatic = true)
    }

    private fun startModelPreparation(modelId: String, automatic: Boolean) {
        val spec = DirectModelCatalog.find(modelId) ?: return
        if (!agentEnabled("local_mediapipe")) return
        val engine = localInferenceEngine ?: return
        if (modelDownloadRunning.value || modelStorageBusy.value || !engine.status.value.isArm64Supported ||
            engine.status.value.isBusy) return
        val coordinator = downloadCoordinator ?: return
        val initialProvider = _settings.value.aiProvider
        coordinator.startModel(spec.id, automatic)
        viewModelScope.launch {
            coordinator.modelRunning.first { !it }
            val loaded = engine.status.value.loadedModelName
            if (agentEnabled("local_mediapipe") && loaded != null && (automatic || loaded == spec.fileName) &&
                _settings.value.aiProvider == initialProvider && (!automatic || initialProvider == "local_mediapipe"))
                updateProvider("local_mediapipe")
        }
    }

    fun downloadDirectModel(modelId: String) {
        if (!enableLocalAgent()) return
        automaticModelPaused = false
        startModelPreparation(modelId, automatic = false)
    }

    fun cancelDirectModelDownload() {
        setAgentProviderEnabled("local_mediapipe", false)
        automaticModelPaused = true
        downloadCoordinator?.cancelModel()
    }

    fun activateDirectModel(modelId: String) {
        if (!enableLocalAgent()) return
        automaticModelPaused = false
        startModelPreparation(modelId, automatic = false)
    }

    private val messageModelMeta = mutableMapOf<String, Pair<String, Int>>()

    private val _connectionStatus = MutableStateFlow(ConnectionStatus.OFFLINE)
    val connectionStatus: StateFlow<ConnectionStatus> = _connectionStatus.asStateFlow()

    private val _connectionMessage = MutableStateFlow("")
    val connectionMessage: StateFlow<String> = _connectionMessage.asStateFlow()

    // A saved credential is configuration, not proof of a live connection.
    private val _providerConnectionStatuses =
        MutableStateFlow<Map<String, ProviderConnectionStatus>>(emptyMap())
    val providerConnectionStatuses: StateFlow<Map<String, ProviderConnectionStatus>> =
        _providerConnectionStatuses.asStateFlow()

    private fun setProviderConnectionStatus(providerId: String, status: ProviderConnectionStatus) {
        _providerConnectionStatuses.update { it + (providerId to status) }
    }

    private val _totalTokensUsed = MutableStateFlow(0)
    val totalTokensUsed: StateFlow<Int> = _totalTokensUsed.asStateFlow()

    private val _lastFailoverPath = MutableStateFlow<String?>(null)
    val lastFailoverPath: StateFlow<String?> = _lastFailoverPath.asStateFlow()

    private var replyJob: Job? = null
    private val _chatActivity = MutableStateFlow<LiveMonitorState?>(null)
    val chatActivity = _chatActivity.asStateFlow()
    private val _chatToolPlan = MutableStateFlow<ChatToolPlan?>(null)
    val chatToolPlan = _chatToolPlan.asStateFlow()
    private val _websiteRequests = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val websiteRequests = _websiteRequests.asSharedFlow()

    fun stopReply() {
        replyJob?.cancel()
        stopVoiceSpeaking()
    }

    private fun recordChatStep(request: MessageEntity, kind: AgentActionKind, fa: String, en: String, detail: String = "") {
        if (request.conversationId != activeConversationId) return
        val event = AgentActionEvent(
            id = "chat-${request.id}-${UUID.randomUUID()}", kind = kind, titleFa = fa, titleEn = en,
            detail = detail.take(320), url = null, timestampLabel = currentTimeLabel()
        )
        _chatActivity.value = LiveMonitorState(
            isVisible = true, statusFa = fa, statusEn = en, activeKind = kind,
            events = _chatActivity.value?.events.orEmpty().takeLast(5) + event
        )
    }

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

    private val _replyTarget = MutableStateFlow<ReplyQuote?>(null)
    val replyTarget: StateFlow<ReplyQuote?> = _replyTarget.asStateFlow()
    private var visibleConversationId: String? = activeConversationId

    private val _conversations = MutableStateFlow<List<ConversationSummary>>(emptyList())
    val conversations: StateFlow<List<ConversationSummary>> = _conversations.asStateFlow()

    fun observeConversationMessageMatches(term: String): kotlinx.coroutines.flow.Flow<List<String>> =
        if (term.isBlank()) kotlinx.coroutines.flow.flowOf(emptyList())
        else database?.conversationDao()?.observeMessageSearchIds(term.trim())
            ?: kotlinx.coroutines.flow.flowOf(emptyList())

    private val _agentState = MutableStateFlow(AgentTaskState())
    val agentState: StateFlow<AgentTaskState> = _agentState.asStateFlow()

    private val _fallbackMonitor = MutableStateFlow(LiveMonitorState())
    val liveMonitor: StateFlow<LiveMonitorState>
        get() = orchestrator?.liveMonitor ?: _fallbackMonitor

    private val emptyVoiceAvailability = MutableStateFlow(com.example.novaaiagent.platform.voice.VoiceAvailability())
    private val _voiceState = MutableStateFlow(VoiceSessionState())
    val voiceState: StateFlow<VoiceSessionState> = _voiceState.asStateFlow()

    private val _tools = MutableStateFlow(defaultTools())
    val tools: StateFlow<List<NovaToolItem>> = _tools.asStateFlow()

    private fun isAgentToolEnabled(category: ToolCategory): Boolean =
        _tools.value.any { it.category == category && it.isEnabled } &&
            (category != ToolCategory.MEMORY || _settings.value.memoryEnabled)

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
        // Never restore CONNECTED from persisted credentials. A live test is required.
        observePersistentData()
        observeVoiceEngine()
        orchestrator?.let { engine ->
            viewModelScope.launch {
                engine.state.collect { _agentState.value = it }
            }
            viewModelScope.launch {
                engine.events.collect { event ->
                    when (event) {
                        is AgentEvent.RunReport -> saveAgentReport(event)
                        is AgentEvent.OpenWebsite -> if (event.conversationId == activeConversationId) {
                            _websiteRequests.emit(event.url)
                        }
                        else -> Unit
                    }
                }
            }
        }
    }

    private fun observePersistentData() {
        val db = database
        val prefs = preferencesStore

        if (prefs != null) {
            viewModelScope.launch { prefs.languageBridgeModesFlow.collect { _languageBridgeModes.value = it } }
            viewModelScope.launch {
                prefs.providerConfigsFlow.collect { configs ->
                    _providerConfigs.value = configs
                    configs.forEach { (id, config) ->
                        if (config.baseUrl.isNotBlank()) onProviderBaseUrlChanged?.invoke(id, config.baseUrl)
                    }
                }
            }
            viewModelScope.launch {
                var initialSettings = true
                prefs.settingsFlow.collect { saved ->
                    onLocalServerBaseUrlChanged?.invoke(saved.localServerBaseUrl)
                    val configured = isProviderConfigured(saved.aiProvider)
                    _settings.value = saved.copy(apiConfigured = configured)
                    _settingsReady.value = true
                    _voiceState.update { it.copy(selectedLanguage = saved.language) }
                    if (initialSettings) {
                        initialSettings = false
                        ensureOfflineModel()
                        refreshLanguageBridge()
                    }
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
                db.conversationDao().insertIfMissing(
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
        _chatActivity.value = null
        val db = database ?: return
        messageObserverJob?.cancel()
        messageObserverJob = viewModelScope.launch {
            db.messageDao().observeByConversation(conversationId).collect { rows ->
                if (activeConversationId != conversationId) return@collect
                visibleConversationId = conversationId
                if (rows.isEmpty()) {
                    _messages.value = listOf(
                        ChatMessage(
                            id = "msg-welcome",
                            isUser = false,
                            text = if (_settings.value.language == AppLanguage.FA) {
                                "سلام! من NOVA هستم. پیام‌های شما در Room ذخیره می‌شوند و با ذخیره کلید API سرویس فعال شما آماده پاسخ‌گویی است."
                            } else {
                                "Hi! I am NOVA. Messages persist in Room, and saving an API key enables live Gemini responses."
                            },
                            timestampLabel = currentTimeLabel()
                        )
                    )
                } else {
                    _messages.value = rows.map {
                        val meta = messageModelMeta[it.id]
                        ChatMessage(
                            id = it.id,
                            isUser = it.isUser,
                            text = it.text,
                            timestampLabel = it.timestampLabel,
                            attachmentLabel = it.attachmentLabel,
                            modelUsed = meta?.first,
                            failoverAttempts = meta?.second ?: 0,
                            reportUrl = it.reportUrl,
                            reportHtml = it.reportHtml,
                            reportImage = it.reportImage,
                            feedback = it.feedback,
                            replyToMessageId = it.replyToMessageId,
                            replyToPreview = it.replyToPreview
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
        _settings.update { it.copy(isDarkTheme = !it.isDarkTheme, followSystemTheme = false) }
        persistSettings()
    }

    fun setThemeMode(mode: String) {
        require(mode in setOf("system", "light", "dark"))
        _settings.update { it.copy(followSystemTheme = mode == "system", isDarkTheme = if (mode == "system") it.isDarkTheme else mode == "dark") }
        persistSettings()
    }

    fun setAppearanceStyle(style: NovaAppearanceStyle) {
        if (_settings.value.appearanceStyle == style) return
        _settings.update { it.copy(appearanceStyle = style) }
        persistSettings()
    }

    fun setOpenAgentOnStart(enabled: Boolean) {
        _settings.update { it.copy(openAgentOnStart = enabled) }
        persistSettings()
    }

    fun setLanguage(language: AppLanguage) {
        _settings.update { it.copy(language = language) }
        _voiceState.update { it.copy(selectedLanguage = language) }
        persistSettings()
    }

    private fun isProviderConfigured(providerId: String): Boolean {
        if (!agentEnabled(providerId)) return false
        return when (providerId) {
            "openrouter" -> secureStorage?.hasOpenRouterKey() == true
            "gemini" -> secureStorage?.hasApiKey() == true
            "local_openai" -> _settings.value.localServerBaseUrl.isNotBlank()
            "local_mediapipe" -> providerRegistry?.get(providerId) != null
            "ollama", "lm_studio", "freellmapi", "custom" ->
                _settings.value.localServerBaseUrl.isNotBlank()
            else -> secureStorage?.hasProviderKey(providerId) == true
        }
    }

    private fun activeKeyForProvider(providerId: String): String {
        return when (providerId) {
            "openrouter" -> secureStorage?.getOpenRouterKey().orEmpty()
            "gemini" -> secureStorage?.getApiKey().orEmpty()
            "local_openai" -> secureStorage?.getLocalServerKey().orEmpty()
            else -> secureStorage?.getProviderKey(providerId).orEmpty()
        }
    }

    private fun agentTextTarget(providerId: String, model: String): AgentTextTarget? {
        if (!agentEnabled(providerId)) return null
        val provider = providerRegistry?.get(providerId) ?: return null
        val key = activeKeyForProvider(providerId)
        val optionalKey = providerId in setOf("local_openai", "ollama", "lm_studio", "freellmapi", "custom", "local_mediapipe")
        if (key.isBlank() && !optionalKey) return null
        val engine = localInferenceEngine
        val reviewer: (suspend (AiRequest) -> AiResult<com.example.novaaiagent.core.ai.AiResponse>)? =
            if (providerId == "local_mediapipe" && engine != null) { req ->
                val result = engine.generateSupplemental(model, req.systemInstruction + "\n" + req.userPrompt)
                result.fold(
                    onSuccess = { text -> AiResult.Success(com.example.novaaiagent.core.ai.AiResponse(text, model,
                        com.example.novaaiagent.core.ai.AiUsage())) },
                    onFailure = { AiResult.Failure(503, "بازبینی محلی فعلاً در دسترس نیست.", "Local review unavailable.") }
                )
            } else null
        return AgentTextTarget(providerId, model, providerId == "local_mediapipe", reviewGenerate = reviewer) { request ->
            provider.sendMessage(key, request)
        }
    }

    private fun readyOnDeviceAgent(): AgentTextTarget? {
        val status = localInferenceEngine?.status?.value ?: return null
        val model = status.loadedModelName ?: return null
        if (status.isBusy) return null
        return agentTextTarget("local_mediapipe", model)
    }

    private fun readyConsentedOnlineAgent(snapshot: NovaSettingsState): AgentTextTarget? {
        if (!agentEnabled("openrouter") || _providerConnectionStatuses.value["openrouter"] != ProviderConnectionStatus.CONNECTED ||
            !voiceAvailability.value.internet) return null
        val model = snapshot.openRouterModel
        if (!OpenRouterProvider.isFreeTextRoute(model)) return null
        val provider = openRouterProvider ?: return null
        if (!provider.fallbackManager.canRouteModel(model)) return null
        val key = activeKeyForProvider("openrouter")
        if (key.isBlank()) return null
        return AgentTextTarget("openrouter", model, false) { request -> provider.sendSingleFreeText(key, request) }
    }

    fun updateProvider(providerId: String) {
        voiceEngine?.stopListening()
        voiceEngine?.stopSpeaking()
        val nextModel = when (providerId) {
            "openrouter" -> _settings.value.openRouterModel
            "gemini" -> if (_settings.value.selectedModel.startsWith("gemini")) _settings.value.selectedModel else "gemini-2.5-flash"
            "local_openai" -> _settings.value.localServerModel
            "local_mediapipe" -> localInferenceEngine?.status?.value?.loadedModelName ?:
                _settings.value.selectedModel.takeIf { _settings.value.aiProvider == "local_mediapipe" } ?: "gemma3-1b-it-mediapipe"
            else -> _settings.value.selectedModel
        }
        _settings.update {
            it.copy(
                aiProvider = providerId,
                selectedModel = nextModel,
                apiConfigured = agentEnabled(providerId) && isProviderConfigured(providerId)
            )
        }
        _connectionStatus.value = ConnectionStatus.OFFLINE
        _connectionMessage.value = if (_settings.value.language == AppLanguage.FA) {
            "اتصال این ارائه‌دهنده هنوز آزمایش نشده است."
        } else {
            "This provider connection has not been tested yet."
        }
        persistSettings()
    }

    fun updateModel(model: String) {
        _settings.update {
            if (it.aiProvider == "openrouter") {
                it.copy(selectedModel = model, openRouterModel = model)
            } else if (it.aiProvider == "local_openai") {
                it.copy(selectedModel = model, localServerModel = model)
            } else {
                it.copy(selectedModel = model)
            }
        }
        persistSettings()
    }

    fun saveApiKey(rawKey: String) {
        val clean = rawKey.trim()
        val saved = credentialRepository?.saveGemini(clean) ?: clean.isBlank()
        _settings.update { it.copy(apiConfigured = isProviderConfigured(it.aiProvider)) }
        setProviderConnectionStatus("gemini", ProviderConnectionStatus.NOT_TESTED)
        _connectionStatus.value = ConnectionStatus.OFFLINE
        _connectionMessage.value = if (!saved) {
            if (_settings.value.language == AppLanguage.FA) "ذخیره کلید Gemini ناموفق بود؛ فضای امن را بررسی کنید." else "Gemini key could not be saved to secure storage."
        } else if (clean.isNotEmpty()) {
            val resetWarning = secureStorage?.lastWriteResult == com.example.novaaiagent.core.security.SecretWriteResult.SAVED_AFTER_KEY_RESET
            if (resetWarning) {
                if (_settings.value.language == AppLanguage.FA) "کلید ذخیره شد؛ کلید Keystore بازنشانی شده و کلیدهای قبلی این vault قابل بازیابی نیستند." else "Key saved after Keystore reset; previous vault secrets are unrecoverable."
            } else if (_settings.value.language == AppLanguage.FA) "کلید Gemini با AES-256-GCM ذخیره شد." else "Gemini key encrypted in Android Keystore."
        } else {
            if (_settings.value.language == AppLanguage.FA) "کلید Gemini حذف شد." else "Gemini key cleared."
        }
        persistSettings()
    }

    fun clearApiKey() {
        secureStorage?.clearApiKey()
        setProviderConnectionStatus("gemini", ProviderConnectionStatus.NOT_CONFIGURED)
        _settings.update { it.copy(apiConfigured = isProviderConfigured(it.aiProvider)) }
        _connectionStatus.value = ConnectionStatus.OFFLINE
        _connectionMessage.value = if (_settings.value.language == AppLanguage.FA) "کلید Gemini پاک شد." else "Gemini key removed."
        persistSettings()
    }

    fun saveOpenRouterKey(rawKey: String) {
        val clean = rawKey.trim()
        val saved = credentialRepository?.saveOpenRouter(clean) ?: clean.isBlank()
        _settings.update { it.copy(apiConfigured = isProviderConfigured(it.aiProvider)) }
        setProviderConnectionStatus("openrouter", ProviderConnectionStatus.NOT_TESTED)
        _connectionStatus.value = ConnectionStatus.OFFLINE
        _connectionMessage.value = if (!saved) {
            if (_settings.value.language == AppLanguage.FA) "ذخیره کلید OpenRouter ناموفق بود؛ فضای امن را بررسی کنید." else "OpenRouter key could not be saved to secure storage."
        } else if (clean.isNotEmpty()) {
            val resetWarning = secureStorage?.lastWriteResult == com.example.novaaiagent.core.security.SecretWriteResult.SAVED_AFTER_KEY_RESET
            if (resetWarning) {
                if (_settings.value.language == AppLanguage.FA) "کلید ذخیره شد؛ Keystore بازنشانی شده و کلیدهای قبلی vault از دسترس خارج شده‌اند." else "Key saved after Keystore reset; previous vault secrets are unrecoverable."
            } else if (_settings.value.language == AppLanguage.FA) "کلید OpenRouter با AES-256-GCM ذخیره شد." else "OpenRouter key encrypted in Keystore."
        } else {
            if (_settings.value.language == AppLanguage.FA) "کلید OpenRouter حذف شد." else "OpenRouter key cleared."
        }
        persistSettings()
    }

    fun clearOpenRouterKey() {
        secureStorage?.clearOpenRouterKey()
        setProviderConnectionStatus("openrouter", ProviderConnectionStatus.NOT_CONFIGURED)
        _settings.update { it.copy(apiConfigured = isProviderConfigured(it.aiProvider)) }
        _connectionStatus.value = ConnectionStatus.OFFLINE
        _connectionMessage.value = if (_settings.value.language == AppLanguage.FA) "کلید OpenRouter پاک شد." else "OpenRouter key removed."
        persistSettings()
    }

    fun updateLocalServerPreset(preset: LocalServerPreset) {
        onLocalServerBaseUrlChanged?.invoke(preset.defaultBaseUrl)
        _settings.update {
            it.copy(
                localServerPreset = preset.id,
                localServerBaseUrl = preset.defaultBaseUrl,
                localServerModel = preset.defaultModel,
                selectedModel = if (it.aiProvider == "local_openai") preset.defaultModel else it.selectedModel
            )
        }
        persistSettings()
    }

    fun updateLocalServerBaseUrl(url: String) {
        val clean = url.trim()
        onLocalServerBaseUrlChanged?.invoke(clean)
        _settings.update { it.copy(localServerBaseUrl = clean, apiConfigured = isProviderConfigured(it.aiProvider)) }
        persistSettings()
    }

    fun updateLocalServerModel(model: String) {
        val clean = model.trim()
        _settings.update {
            it.copy(
                localServerModel = clean,
                selectedModel = if (it.aiProvider == "local_openai") clean else it.selectedModel
            )
        }
        persistSettings()
    }

    fun saveLocalServerKey(rawKey: String) {
        val saved = credentialRepository?.saveLocalServer(rawKey.trim()) ?: rawKey.isBlank()
        _connectionMessage.value = if (saved) {
            if (_settings.value.language == AppLanguage.FA) "کلید سرور محلی ذخیره شد." else "Local server key saved."
        } else {
            if (_settings.value.language == AppLanguage.FA) "ذخیره کلید سرور محلی ناموفق بود." else "Local server key could not be saved."
        }
    }

    fun refreshOpenRouterFreeModels() {
        val provider = openRouterProvider ?: return
        val key = secureStorage?.getOpenRouterKey().orEmpty()
        val isFa = _settings.value.language == AppLanguage.FA
        _connectionStatus.value = ConnectionStatus.TESTING
        _connectionMessage.value = if (isFa) "در حال دریافت لیست مدل‌های رایگان OpenRouter…" else "Fetching free models from OpenRouter…"
        viewModelScope.launch {
            when (val res = provider.fetchFreeModels(key)) {
                is AiResult.Success -> {
                    provider.fallbackManager.replaceWithLiveFreeModels(res.data)
                    _connectionStatus.value = ConnectionStatus.CONNECTED
                    _connectionMessage.value = if (isFa) {
                        "${res.data.size} مدل رایگان به‌روز شد."
                    } else {
                        "Updated ${res.data.size} free models."
                    }
                }
                is AiResult.Failure -> {
                    _connectionStatus.value = ConnectionStatus.ERROR
                    _connectionMessage.value = if (isFa) res.messageFa else res.messageEn
                }
            }
        }
    }

    fun moveFallbackUp(modelId: String) {
        openRouterProvider?.fallbackManager?.moveUp(modelId)
    }

    fun moveFallbackDown(modelId: String) {
        openRouterProvider?.fallbackManager?.moveDown(modelId)
    }

    fun toggleFallbackEnabled(modelId: String) {
        if (openRouterProvider?.fallbackManager?.toggleEnabled(modelId) == false)
            storageNotice("ذخیره وضعیت مدل ناموفق بود.", "Could not save model state.")
    }

    fun resetFallbackCooldowns() {
        openRouterProvider?.fallbackManager?.resetCooldowns()
    }

    fun hasProviderKey(providerId: String): Boolean {
        if (providerId == "ollama" || providerId == "lm_studio" || providerId == "freellmapi" || providerId == "local_openai") {
            return true
        }
        return credentialRepository?.has(providerId) ?: false
    }

    fun getProviderKey(providerId: String): String? = credentialRepository?.read(providerId)

    private val _providerModels = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    val providerModels: StateFlow<Map<String, List<String>>> = _providerModels.asStateFlow()

    private val _modelFetchInProgress = MutableStateFlow<String?>(null)
    val modelFetchInProgress: StateFlow<String?> = _modelFetchInProgress.asStateFlow()

    fun fetchProviderModels(providerId: String, baseUrl: String, apiKey: String) {
        val provider = providerRegistry?.get(providerId)
        val isNative = providerId in setOf("openrouter", "gemini", "anthropic", "local_mediapipe")
        if (provider == null) {
            _connectionStatus.value = ConnectionStatus.ERROR
            _connectionMessage.value = if (_settings.value.language == AppLanguage.FA) "ارائه‌دهنده ثبت نشده است." else "Provider is not registered."
            return
        }
        if (!isNative && !OpenAiCompatibleProvider.isValidBaseUrl(baseUrl)) {
            _connectionStatus.value = ConnectionStatus.ERROR
            _connectionMessage.value = if (_settings.value.language == AppLanguage.FA) "ابتدا یک آدرس HTTP یا HTTPS معتبر وارد کنید." else "Enter a valid HTTP or HTTPS base URL first."
            return
        }
        if (!agentEnabled(providerId)) {
            _connectionStatus.value = ConnectionStatus.ERROR
            _connectionMessage.value = if (_settings.value.language == AppLanguage.FA) "ایجنت غیرفعال است." else "Agent is disabled."
            return
        }
        if (_modelFetchInProgress.value != null) return
        val discovery = if (isNative) provider else OpenAiCompatibleProvider.discoveryPreview(baseUrl.trim())
        val savedOpenRouterKey = providerId == "openrouter" && apiKey.trim().isNotBlank() && apiKey.trim() == activeKeyForProvider(providerId)
        _modelFetchInProgress.value = providerId
        _connectionStatus.value = ConnectionStatus.TESTING
        _connectionMessage.value = if (_settings.value.language == AppLanguage.FA) "در حال دریافت مدل‌های موجود…" else "Fetching available models…"
        viewModelScope.launch {
            try {
                when (val result = discovery.fetchModels(apiKey.trim())) {
                    is AiResult.Success -> {
                        val models = result.data.distinct().filter { it.isNotBlank() }.sorted()
                        if (models.isEmpty()) {
                            _connectionStatus.value = ConnectionStatus.ERROR
                            _connectionMessage.value = if (_settings.value.language == AppLanguage.FA) "این سرویس مدل قابل انتخابی برنگرداند." else "The provider returned no selectable models."
                        } else {
                            if (providerId == "openrouter" && !agentEnabled(providerId)) return@launch
                            _providerModels.update { it + (providerId to models) }
                            if (savedOpenRouterKey && apiKey.trim() == activeKeyForProvider(providerId)) setProviderConnectionStatus(providerId, ProviderConnectionStatus.CONNECTED)
                            _connectionStatus.value = ConnectionStatus.CONNECTED
                            _connectionMessage.value = if (_settings.value.language == AppLanguage.FA) "${models.size} مدل پیدا شد؛ برای انتخاب روی مدل بزنید." else "Found ${models.size} models. Tap one to select it."
                        }
                    }
                    is AiResult.Failure -> {
                        _connectionStatus.value = ConnectionStatus.ERROR
                        _connectionMessage.value = if (_settings.value.language == AppLanguage.FA) result.messageFa else result.messageEn
                        if (savedOpenRouterKey && apiKey.trim() == activeKeyForProvider(providerId) && agentEnabled(providerId))
                            setProviderConnectionStatus(providerId, ProviderErrorClassifier.classify(result.code).status)
                    }
                }
            } finally {
                _modelFetchInProgress.value = null
            }
        }
    }

    fun configureAndSelectProvider(
        providerId: String,
        baseUrl: String,
        modelId: String,
        apiKey: String
    ): Boolean {
        if (providerId == "openrouter" && (!agentEnabled(providerId) || openRouterProvider?.fallbackManager?.canRouteModel(modelId.ifBlank { "openrouter/free" }) != true)) {
            _connectionStatus.value = ConnectionStatus.ERROR
            _connectionMessage.value = if (_settings.value.language == AppLanguage.FA) "ارائه‌دهنده یا مدل انتخابی غیرفعال یا محدود است؛ ابتدا مسیر مجاز را فعال کنید." else "The provider or selected route is disabled or restricted. Enable an eligible route first."
            return false
        }
        val isEndpointProvider = providerId != "openrouter" && providerId != "gemini" && providerId != "anthropic" && providerId != "local_mediapipe"
        if (isEndpointProvider && !OpenAiCompatibleProvider.isValidBaseUrl(baseUrl)) {
            _connectionStatus.value = ConnectionStatus.ERROR
            _connectionMessage.value = if (_settings.value.language == AppLanguage.FA) {
                "آدرس معتبر HTTP یا HTTPS بدون اطلاعات ورود، پارامتر یا fragment وارد کنید."
            } else {
                "Enter an HTTP(S) URL without credentials, query or fragment."
            }
            return false
        }
        val credentialSaved = if (apiKey.isNotBlank()) {
            credentialRepository?.save(providerId, apiKey) == true
        } else {
            true
        }
        if (!credentialSaved) {
            _connectionStatus.value = ConnectionStatus.ERROR
            _connectionMessage.value = if (_settings.value.language == AppLanguage.FA) {
                "کلید ${ProviderCatalog.findById(providerId)?.displayName ?: providerId} در فضای امن ذخیره نشد؛ ارائه‌دهنده فعال نشد."
            } else {
                "Could not securely persist the ${ProviderCatalog.findById(providerId)?.displayName ?: providerId} key; provider was not activated."
            }
            return false
        }
        val isLocalServer = providerId in setOf("ollama", "lm_studio", "freellmapi", "local_openai", "custom")
        if (isEndpointProvider && baseUrl.isNotBlank()) {
            onProviderBaseUrlChanged?.invoke(providerId, baseUrl)
            if (isLocalServer) {
                onLocalServerBaseUrlChanged?.invoke(baseUrl)
            }
        }
        val normalizedModel = modelId.ifBlank { ProviderCatalog.findById(providerId)?.defaultModel ?: "default" }
        if (isEndpointProvider && baseUrl.isNotBlank()) {
            val config = com.example.novaaiagent.data.preferences.ProviderConnectionConfig(baseUrl.trim(), normalizedModel)
            _providerConfigs.update { it + (providerId to config) }
            viewModelScope.launch { preferencesStore?.saveProviderConfig(providerId, config) }
        }
        val effectiveConfigured = when (providerId) {
            "ollama", "lm_studio", "freellmapi", "local_openai", "custom" -> true
            "local_mediapipe" -> providerRegistry?.get(providerId) != null
            else -> credentialRepository?.has(providerId) == true
        }
        setProviderConnectionStatus(providerId, ProviderConnectionStatus.NOT_TESTED)
        _connectionStatus.value = ConnectionStatus.OFFLINE
        _settings.update {
            it.copy(
                aiProvider = providerId,
                selectedModel = normalizedModel,
                openRouterModel = if (providerId == "openrouter") normalizedModel else it.openRouterModel,
                localServerBaseUrl = if (isLocalServer) baseUrl.trim() else it.localServerBaseUrl,
                localServerModel = if (isLocalServer) normalizedModel else it.localServerModel,
                apiConfigured = effectiveConfigured
            )
        }
        persistSettings()
        val isFa = _settings.value.language == AppLanguage.FA
        _connectionMessage.value = if (isFa) {
            "تنظیمات ${ProviderCatalog.findById(providerId)?.displayName ?: providerId} ذخیره و فعال شد."
        } else {
            "Saved and activated ${ProviderCatalog.findById(providerId)?.displayName ?: providerId}."
        }
        return true
    }

    fun scanDeviceForLocalModels() {
        val engine = localInferenceEngine ?: return
        viewModelScope.launch {
            val found = engine.scanDeviceForModels()
            val dao = database?.localModelDao()
            if (dao != null && dao.count() == 0) {
                dao.insertAllIgnore(seedOfflineModelsList())
            }
            val isFa = _settings.value.language == AppLanguage.FA
            _ramKillNotice.value = if (isFa) {
                "اسکن انجام شد: ${found.size} فایل مدل روی گوشی یافت شد."
            } else {
                "Scan complete: ${found.size} model file(s) found."
            }
        }
    }

    fun performGlobalRamKill() {
        setAgentProviderEnabled("local_mediapipe", false)
        cancelAgent()
        voiceEngine?.stopListening()
        voiceEngine?.stopSpeaking()
        viewModelScope.launch {
            val freedMb = localInferenceEngine?.killAndUnload() ?: 0L
            _settings.update { it.copy(apiConfigured = isProviderConfigured(it.aiProvider)) }
            val isFa = _settings.value.language == AppLanguage.FA
            _ramKillNotice.value = if (isFa) {
                if (freedMb > 0L) "فعالیت‌های NOVA متوقف شد؛ حدود ${freedMb}MB تغییر در RAM مشاهده شد."
                else "فعالیت‌های NOVA متوقف و منابع مدل آفلاین آزاد شد."
            } else {
                if (freedMb > 0L) "NOVA tasks stopped; ~${freedMb}MB RAM delta observed."
                else "NOVA tasks stopped and offline model resources released."
            }
        }
    }

    fun refreshLocalModels() {
        localInferenceEngine?.refresh()
        ensureOfflineModel()
    }

    fun importLocalModel(uri: Uri, displayName: String) = storageOperation { engine ->
        if (!com.example.novaaiagent.platform.localai.SharedModelPolicy.isMediaPipeCandidate(displayName)) {
            val policy = com.example.novaaiagent.platform.localai.SharedModelPolicy
            storageNotice(policy.formatLabel(displayName, true), policy.formatLabel(displayName, false))
            return@storageOperation
        }
        val path = engine.importModel(uri, displayName)
        if (path != null) storageNotice("مدل وارد شد؛ برای آزمایش بارگذاری را بزن.", "Imported. Tap Load to test runtime compatibility.")
        else storageNotice("وارد کردن ناموفق؛ فرمت، سلامت، فضای خالی یا نام تکراری را بررسی کن.", "Import failed; check format, integrity, storage or duplicate name.")
    }

    fun loadLocalModel(modelPath: String) {
        val engine = localInferenceEngine ?: return
        if (!enableLocalAgent()) return
        viewModelScope.launch {
            val ok = engine.loadModel(modelPath)
            if (ok && agentEnabled("local_mediapipe")) updateProvider("local_mediapipe")
        }
    }

    fun unloadLocalModel() {
        setAgentProviderEnabled("local_mediapipe", false)
    }

    fun deleteLocalModel(modelPath: String) {
        viewModelScope.launch {
            localInferenceEngine?.deleteModel(modelPath)
        }
    }

    fun testApiConnection() {
        val snapshot = _settings.value
        val providerId = snapshot.aiProvider
        val provider = providerRegistry?.get(providerId)
        val key = activeKeyForProvider(providerId)
        val isFa = snapshot.language == AppLanguage.FA
        if (provider == null) {
            setProviderConnectionStatus(providerId, ProviderConnectionStatus.CONFIGURATION_ERROR)
            _connectionStatus.value = ConnectionStatus.ERROR
            _connectionMessage.value = if (isFa) "ارائه‌دهنده انتخاب‌شده در فهرست اتصال ثبت نشده است." else "The selected provider is not registered."
            return
        }
        val isLocalWithoutCredential = providerId in setOf("local_openai", "ollama", "lm_studio", "freellmapi", "custom", "local_mediapipe")
        if (!isLocalWithoutCredential && key.isBlank()) {
            setProviderConnectionStatus(providerId, ProviderConnectionStatus.NOT_CONFIGURED)
            _connectionStatus.value = ConnectionStatus.ERROR
            _connectionMessage.value = if (isFa) "کلید API این ارائه‌دهنده ذخیره نشده است." else "No API key is configured for this provider."
            return
        }
        setProviderConnectionStatus(providerId, ProviderConnectionStatus.CONNECTING)
        _connectionStatus.value = ConnectionStatus.TESTING
        _connectionMessage.value = if (isFa) "در حال آزمایش اتصال واقعی به سرویس…" else "Testing the live provider connection…"
        viewModelScope.launch {
            try {
                when (val res = ProviderConnectionProbe.check(provider, key, snapshot.selectedModel)) {
                    is AiResult.Success -> {
                        setProviderConnectionStatus(providerId, ProviderConnectionStatus.CONNECTED)
                        _connectionStatus.value = ConnectionStatus.CONNECTED
                        _connectionMessage.value = if (isFa) {
                            if (providerId == "local_mediapipe") {
                                "مدل آفلاین در حافظه بارگذاری شده و آماده استفاده است."
                            } else {
                                "اتصال واقعی موفق بود؛ سرویس " + res.data.size + " مدل قابل دسترس گزارش کرد. هیچ درخواست تولید متنی ارسال نشد."
                            }
                        } else {
                            if (providerId == "local_mediapipe") {
                                "The on-device model is loaded and ready."
                            } else {
                                "Live connection succeeded; the provider returned " + res.data.size + " available models. No text-generation request was sent."
                            }
                        }
                    }
                    is AiResult.Failure -> {
                        val classification = ProviderErrorClassifier.classify(res.code)
                        setProviderConnectionStatus(providerId, classification.status)
                        _connectionStatus.value = ConnectionStatus.ERROR
                        val providerMessage = if (isFa) res.messageFa else res.messageEn
                        _connectionMessage.value = if (res.code != null) {
                            classification.messageFa.takeIf { isFa } ?: classification.messageEn
                        } else {
                            providerMessage
                        }
                    }
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                val classification = ProviderErrorClassifier.classify(
                    networkUnavailable = error is IOException
                )
                setProviderConnectionStatus(providerId, classification.status)
                _connectionStatus.value = ConnectionStatus.ERROR
                _connectionMessage.value = if (isFa) classification.messageFa else classification.messageEn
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
        if (!_settings.value.backgroundTasksEnabled) backgroundTaskScheduler?.cancelAgentDiagnostics()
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

    private fun showEmergencyStatus(stopped: Boolean) {
        _chatActivity.value = LiveMonitorState(isVisible = true,
            statusFa = if (stopped) "توقف اضطراری فعال است؛ برای رفع آن بنویسید: لغو توقف اضطراری نوا" else "توقف اضطراری لغو شد. وظایف قبلی خودکار آغاز نمی‌شوند.",
            statusEn = if (stopped) "Emergency stop active. Enter: resume nova after emergency stop" else "Emergency stop cleared. Previous tasks will not restart automatically.",
            activeKind = AgentActionKind.THINKING)
    }

    fun sendUserMessage(text: String, attachmentLabel: String? = null, speakReplyOverride: Boolean = false) {
        if (attachmentLabel == null) {
            val guard = securityGuard
            when (EmergencyCommand.parse(text)) {
                EmergencyCommand.STOP -> {
                    guard?.triggerEmergencyStop()
                    stopReply()
                    cancelAgent()
                    showEmergencyStatus(true)
                    return
                }
                EmergencyCommand.RESET -> {
                    guard?.resetEmergencyStop()
                    showEmergencyStatus(guard?.isEmergencyStopped() != false)
                    return
                }
                null -> Unit
            }
        }
        if (securityGuard?.isEmergencyStopped() == true) {
            showEmergencyStatus(true)
            return
        }
        if (attachmentLabel == null && com.example.novaaiagent.core.ai.NovaCoreEngine.isStop(text)) {
            stopReply()
            backgroundTaskScheduler?.cancelAgentDiagnostics()
            if (_chatToolPlan.value != null || AgentOrchestrator.parseExplicitWebCommand(_agentState.value.userRequest) != null) cancelAgent()
            return
        }
        if (_isSendingMessage.value || attachmentLabel != null) return
        val requestSettings = _settings.value
        val trimmed = text.trim()
        if (trimmed.isEmpty() && attachmentLabel == null) return
        ensureOfflineModel()
        val content = if (trimmed.isEmpty()) "پیوست ارسال شد" else trimmed
        val now = System.currentTimeMillis()
        val timeLabel = currentTimeLabel()
        val isFa = _settings.value.language == AppLanguage.FA

        val replyQuote = _replyTarget.value.takeIf { visibleConversationId == activeConversationId }
        val providerPrompt = MessageActionLogic.formatPromptWithReply(content, replyQuote)

        val userEntity = MessageEntity(
            id = "u-${UUID.randomUUID()}",
            conversationId = activeConversationId,
            isUser = true,
            text = content,
            timestampLabel = timeLabel,
            attachmentLabel = attachmentLabel,
            tokenCount = 0,
            createdAtMillis = now,
            replyToMessageId = replyQuote?.messageId,
            replyToPreview = replyQuote?.preview
        )
        _replyTarget.value = null

        if (database == null) {
            _messages.update {
                it + ChatMessage(userEntity.id, true, content, timeLabel, attachmentLabel,
                    replyToMessageId = replyQuote?.messageId, replyToPreview = replyQuote?.preview)
            }
            return
        }

        _isSendingMessage.value = true
        recordChatStep(userEntity, AgentActionKind.THINKING, "در حال پردازش پیام…", "Processing message…")
        replyJob = viewModelScope.launch {
            try {
                // Read only the initiating conversation from Room. The visible message list
                // can still belong to the previous conversation while its Flow switches.
                val historySnapshot = database.messageDao().historyForRequest(userEntity)
                database.conversationDao().upsert(
                    ConversationEntity(
                        id = userEntity.conversationId,
                        title = content.take(32),
                        preview = content.take(64),
                        updatedAtMillis = now
                    )
                )
                database.messageDao().upsert(userEntity)

                if (BackgroundAnalysisPolicy.isExplicit(content)) {
                    val scheduler = backgroundTaskScheduler
                    val localStatus = localInferenceEngine?.status?.value
                    val modelName = localStatus?.loadedModelName
                    val modelPath = localStatus?.loadedModelPath
                    val permitted = BackgroundAnalysisPolicy.prompt(content) != null &&
                        replyQuote == null && attachmentLabel == null &&
                        requestSettings.backgroundTasksEnabled && securityGuard?.isEmergencyStopped() != true &&
                        scheduler != null && !modelName.isNullOrBlank() && !modelPath.isNullOrBlank()
                    val queuedId = "a-bg-queued-${userEntity.id}"
                    val queuedAt = System.currentTimeMillis()
                    val status = if (permitted) {
                        try {
                            requireNotNull(scheduler).enqueueOfflineAnalysis(userEntity.id, userEntity.conversationId,
                                requireNotNull(modelName), requireNotNull(modelPath), isFa)
                            if (isFa) "تحلیل آفلاین در صف پس‌زمینه قرار گرفت؛ نتیجه در همین گفتگو ذخیره می‌شود."
                            else "Offline analysis queued; its result will appear in this conversation."
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            if (isFa) "ثبت تحلیل ناموفق بود؛ کاری اجرا نشده است." else "Analysis could not be queued; no work was performed."
                        }
                    } else {
                        if (isFa) "برای تحلیل پس‌زمینه، مدل آفلاین را بارگذاری و وظایف پس‌زمینه را فعال کنید. درخواست باید متن مستقل و حداکثر ۱۲۰۰ نویسه باشد."
                        else "Load an offline model and enable background tasks. The request must be self-contained text of at most 1,200 characters."
                    }
                    database.messageDao().upsert(replyForRequest(userEntity, queuedId, status, currentTimeLabel(), 0, queuedAt))
                    _chatActivity.value = null
                    return@launch
                }

                val backgroundIds = BackgroundAgentPolicy.plan(content)
                val backgroundExplicit = BackgroundAgentPolicy.isExplicit(content)
                val scheduler = backgroundTaskScheduler
                val backgroundAllowed = scheduler != null && requestSettings.backgroundTasksEnabled &&
                    BackgroundAgentPolicy.validIds(backgroundIds) && backgroundIds.all { id ->
                        toolRegistry?.get(id)?.let { isAgentToolEnabled(it.category) && it.riskLevel == RiskLevel.LOW } == true
                    }
                if (backgroundAllowed && scheduler != null) {
                    val queuedId = "a-bg-queued-${userEntity.id}"
                    val queued = if (isFa) "درخواست بررسی فقط‌خواندنی دستگاه ثبت شد؛ نتیجه پس از اجرا در همین گفتگو می‌آید."
                        else "Read-only device diagnostics requested; the result will appear in this conversation."
                    database.messageDao().upsert(replyForRequest(userEntity, queuedId, queued, currentTimeLabel(), 0, System.currentTimeMillis()))
                    try {
                        scheduler.enqueueAgentDiagnostics(userEntity.id, userEntity.conversationId, backgroundIds, isFa)
                        _chatActivity.value = null
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        val error = if (isFa) "ثبت وظیفه پس‌زمینه ناموفق بود؛ عملیات انجام نشده است."
                            else "Background task could not be scheduled; no operation was completed."
                        database.messageDao().upsert(replyForRequest(userEntity, queuedId, error, currentTimeLabel(), 0, System.currentTimeMillis()))
                    }
                    return@launch
                }
                if (backgroundExplicit) {
                    val error = if (isFa) "در این نسخه فقط بررسی مجاز باتری و اطلاعات دستگاه در پس‌زمینه قابل ثبت است. تنظیمات وظایف و مجوز ابزار را بررسی کنید."
                        else "Only enabled read-only battery and device diagnostics can be scheduled in the background in this version."
                    database.messageDao().upsert(replyForRequest(userEntity, "a-bg-denied-${userEntity.id}", error,
                        currentTimeLabel(), 0, System.currentTimeMillis()))
                    _chatActivity.value = null
                    return@launch
                }

                val webCommand = AgentOrchestrator.parseExplicitWebCommand(content)
                val unsupportedWebAction = ChatToolRouter.requiresUnsupportedWebAction(content)
                val candidates = ChatToolRouter.candidates(content)
                val eligible = candidates.filter { candidate ->
                    toolRegistry?.get(candidate.toolId)?.let { isAgentToolEnabled(it.category) } == true
                }
                val busyAgent = _agentState.value.lifecycle in setOf(AgentLifecycleState.PLANNING,
                    AgentLifecycleState.RUNNING, AgentLifecycleState.RETRYING,
                    AgentLifecycleState.WAITING_APPROVAL, AgentLifecycleState.WAITING_USER, AgentLifecycleState.PAUSED)
                val engine = localInferenceEngine?.takeIf {
                    requestSettings.aiProvider == "local_mediapipe" && it.status.value.loadedModelName != null
                }
                val specialText = replyQuote == null && (AgentAccuracyProbe.isRequested(content) || AgentMissionPlanner.isExplicit(content) || VerifiedArithmetic.answer(content) != null)
                val selectedPlan = when {
                    specialText -> null
                    eligible.size == 1 && candidates.size == 1 -> eligible.single()
                    // Ambiguous requests must be clarified, never guessed into a side effect.
                    else -> null
                }
                ensureActive()
                if (selectedPlan != null && orchestrator != null && !busyAgent) {
                    _chatActivity.value = null
                    _chatToolPlan.value = selectedPlan
                    orchestrator.startTask(
                        userRequest = content, language = requestSettings.language,
                        model = requestSettings.selectedModel,
                        requireApprovalForRisky = requestSettings.automationRequireApproval,
                        providerId = requestSettings.aiProvider, conversationId = userEntity.conversationId,
                        chatPlan = selectedPlan,
                        localReportFormat = if (engine != null) { result ->
                            // Only select the format of the verified data; no generated facts or further tool calls.
                            engine.generate(ChatToolRouter.reportPrompt(content, result)).getOrNull()
                        } else null
                    )
                    return@launch
                }

                val onlineConsent = replyQuote == null && IntelligentAgentEngine.permitsOnlineHandoff(content)
                val cleanPrompt = if (onlineConsent) IntelligentAgentEngine.handoffPrompt(content) else providerPrompt
                val coreIntent = com.example.novaaiagent.core.ai.NovaCoreEngine.classify(content).intent
                val localDiagnostic = coreIntent in setOf(
                    com.example.novaaiagent.core.ai.NovaCoreEngine.OfflineIntent.BATTERY,
                    com.example.novaaiagent.core.ai.NovaCoreEngine.OfflineIntent.DEVICE,
                    com.example.novaaiagent.core.ai.NovaCoreEngine.OfflineIntent.NETWORK,
                    com.example.novaaiagent.core.ai.NovaCoreEngine.OfflineIntent.MEMORY
                )
                val activeProviderId = if (localDiagnostic) "local_mediapipe" else requestSettings.aiProvider
                val provider = providerRegistry?.get(activeProviderId)
                val primaryTarget = agentTextTarget(activeProviderId, requestSettings.selectedModel)
                val alternateTarget = if (busyAgent || localDiagnostic) null else if (activeProviderId == "local_mediapipe") {
                    if (onlineConsent) readyConsentedOnlineAgent(requestSettings) else null
                } else readyOnDeviceAgent()
                // A missing local endpoint must not silently become an external request.
                val firstTarget = primaryTarget ?: alternateTarget?.takeIf { it.onDevice }
                val backupTarget = alternateTarget?.takeIf { primaryTarget != null }
                val rememberStyle = activeProviderId == "local_mediapipe" && isAgentToolEnabled(ToolCategory.MEMORY)
                val style = if (rememberStyle) com.example.novaaiagent.core.ai.NovaCoreEngine.confirmedStyle(historySnapshot) else null
                val replyText: String
                val usedTokens: Int
                var answeredModel: String? = null
                var failoverCount = 0

                val verifiedMath = if (replyQuote == null) VerifiedArithmetic.answer(content) else null
                if (replyQuote == null && AgentMissionPlanner.isExplicit(content)) {
                    val parts = AgentMissionPlanner.plan(content)
                    val local = if (busyAgent) null else readyOnDeviceAgent()
                    if (parts == null || local == null || securityGuard?.isEmergencyStopped() == true) {
                        replyText = if (isFa) "برای تحلیل چندمرحله‌ای، مدل آفلاین آماده و ۲ تا ۳ زیرکار مستقل شماره‌دار لازم است؛ کار وابسته یا عملیاتی اجرا نمی‌شود."
                            else "Multi-step analysis requires a ready offline model and two or three independent numbered subtasks. Dependent or operational tasks are not executed."
                        usedTokens = 0
                    } else {
                        val learn = requestSettings.memoryEnabled && isAgentToolEnabled(ToolCategory.MEMORY)
                        val performance = if (learn) {
                            try { preferencesStore?.readAgentPerformance().orEmpty() } catch (_: IOException) { emptyMap() }
                        } else emptyMap()
                        val observations = mutableListOf<Pair<String, Long>>()
                        val report = AgentMissionEngine.execute(parts, local,
                            if (onlineConsent) readyConsentedOnlineAgent(requestSettings) else null,
                            allowOnline = onlineConsent, performance = performance,
                            stillAuthorized = { securityGuard?.isEmergencyStopped() != true },
                            onStep = { index, model ->
                                recordChatStep(userEntity, AgentActionKind.THINKING,
                                    "زیرکار ${index + 1} از ${parts.size}", "Subtask ${index + 1} of ${parts.size}", model)
                            },
                            onObservation = { key, sample -> if (learn) observations.add(key to sample) })
                        if (learn && _settings.value.memoryEnabled && isAgentToolEnabled(ToolCategory.MEMORY)) {
                            try { preferencesStore?.recordAgentPerformance(observations) } catch (_: IOException) { }
                        }
                        replyText = report.format(isFa)
                        usedTokens = report.tokens
                    }
                    answeredModel = "nova-core-basic"
                } else if (replyQuote == null && AgentAccuracyProbe.isRequested(content)) {
                    val targets = if (busyAgent || securityGuard?.isEmergencyStopped() == true) emptyList() else listOfNotNull(readyOnDeviceAgent(),
                        if (onlineConsent) readyConsentedOnlineAgent(requestSettings) else null)
                    val reports = mutableListOf<String>()
                    val samples = mutableMapOf<String, List<Long>>()
                    var probeTokens = 0
                    for (target in targets) {
                        recordChatStep(userEntity, AgentActionKind.THINKING, "در حال آزمون دقت پایه…", "Running basic accuracy checks…", target.model)
                        val report = AgentAccuracyProbe.run(target, allowOnline = onlineConsent)
                        probeTokens = (probeTokens.toLong() + report.totalTokens).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                        if (report.completed) {
                            reports += "${target.model}: ${report.passed}/3"
                            if (requestSettings.memoryEnabled && isAgentToolEnabled(ToolCategory.MEMORY)) {
                                val key = AgentPerformance.key(target, "probe")
                                samples[key] = report.samples
                            }
                        } else reports += "${target.model}: " + if (isFa) "آزمون کامل نشد" else "test incomplete"
                    }
                    if (_settings.value.memoryEnabled && isAgentToolEnabled(ToolCategory.MEMORY)) {
                        try { preferencesStore?.replaceAgentProbeSamples(samples) } catch (_: IOException) { }
                    }
                    replyText = if (reports.isEmpty()) {
                        if (isFa) "ایجنت آماده برای آزمون پیدا نشد. مدل آفلاین را بارگذاری کنید؛ آزمون آنلاین فقط با اجازه صریح و سرویس رایگان آماده انجام می‌شود."
                        else "No ready agent found. Load an offline model; online testing requires explicit permission and a ready free service."
                    } else reports.joinToString("\n") + if (isFa) "\nاین سه سؤال ثابت تنها دقت پایه را می‌سنجند؛ معیار جامع هوش یا صحت اطلاعات نیستند."
                        else "\nThese three fixed questions measure only basic exact-match accuracy, not general intelligence or factual accuracy."
                    usedTokens = probeTokens
                    answeredModel = "nova-core-basic"
                } else if (verifiedMath != null && webCommand == null && candidates.isEmpty() && !unsupportedWebAction) {
                    replyText = verifiedMath
                    answeredModel = "nova-core-verified-math"
                    usedTokens = 0
                } else if (webCommand != null || candidates.isNotEmpty() || unsupportedWebAction) {
                    replyText = when {
                        unsupportedWebAction -> if (isFa) "کنترل خودکار کلیک و فرم هنوز به ابزارهای نوا متصل نیست؛ هیچ کاری اجرا نشد. در مرورگر داخلی می‌توانی دستی ادامه بدهی." else "Automatic clicks and form actions are not connected yet; no action executed. Continue manually in the internal browser."
                        webCommand != null && webCommand.url == null -> if (isFa) "نام یا نشانی سایت روشن نیست. آدرس دقیق را مثل example.com وارد کن؛ هیچ سایتی باز نشد." else "Enter a valid HTTPS address; no site was opened."
                        orchestrator == null || eligible.isEmpty() -> if (isFa) "ابزار در دسترس نیست یا در تنظیمات غیرفعال است؛ کاری اجرا نشد." else "Tool unavailable or disabled; no action executed."
                        busyAgent -> if (isFa) "یک مأموریت دیگر در حال اجراست؛ ابتدا آن را متوقف کن یا صبر کن." else "Another task is running; stop it or wait for completion."
                        else -> if (isFa) "بین چند ابزار تردید دارم؛ لطفاً مشخص کن کدام کار را انجام بدهم: " +
                            candidates.joinToString("، ") { it.titleFa } else "Multiple possible tools; please choose: " +
                            candidates.joinToString(", ") { it.titleEn }
                    }
                    usedTokens = 0
                } else if (com.example.novaaiagent.core.ai.NovaCoreEngine.isModelFolderQuery(content)) {
                    replyText = localInferenceEngine?.describeBackupFolder(isFa)
                        ?: if (isFa) "مدیریت مدل‌های محلی در دسترس نیست." else "Local model storage is unavailable."
                    answeredModel = "nova-core-basic"
                    usedTokens = 0
                } else if (activeProviderId == "local_mediapipe" &&
                    com.example.novaaiagent.core.ai.NovaCoreEngine.isTranslatePrevious(content)) {
                    val previous = historySnapshot.lastOrNull { !it.isUser }?.text
                    val bridge = languageBridge
                    replyText = when {
                        previous == null -> if (isFa) "پیام قبلی برای ترجمه پیدا نشد." else "No earlier reply to translate."
                        bridge == null || !bridge.ready() -> if (isFa) "مترجم آفلاین آماده نیست؛ وضعیت بسته را در مدل‌های آفلاین بررسی کن." else "Offline translation pack is not ready."
                        else -> com.example.novaaiagent.core.ai.NovaLanguageBridge(
                            { LanguageBridgeMode.ENHANCED }, { true }, bridge::translate
                        ).complete(com.example.novaaiagent.core.ai.BridgePrepared(
                            AiRequest(model = requestSettings.selectedModel, systemInstruction = "", history = emptyList(), userPrompt = content),
                            translated = true
                        ), com.example.novaaiagent.core.ai.LanguageBridgePolicy.stripAttribution(previous)
                            .removeSuffix("\n\nبخش‌های فنی بدون ترجمه حفظ شده‌اند."))
                    }
                    answeredModel = "nova-core-basic"
                    usedTokens = 0
                } else if (activeProviderId == "local_mediapipe" && content.trimEnd('!', '.', '؟') in setOf("درست بود", "همین خوبه", "همینطوری جواب بده")) {
                    val previous = historySnapshot.lastOrNull()
                    replyText = if (rememberStyle && previous != null && !previous.isUser &&
                        com.example.novaaiagent.core.ai.NovaCoreEngine.canLearn(previous.text)) {
                        "باشه، در این گفتگو سبک همین پاسخ را در نظر می‌گیرم."
                    } else "ممنون از بازخوردت."
                    answeredModel = "nova-core-basic"
                    usedTokens = 0
                } else if (firstTarget != null) {
                    val role = requestSettings.activeRole
                    val sysPrompt = if (isFa) "${role.systemPromptFa} پاسخ باید صددرصد به زبان فارسی معیار و روان باشد." else role.systemPromptEn
                    val codeRequest = Regex("اسکریپت|کدنویسی|کد بنویس|script|write code", RegexOption.IGNORE_CASE).containsMatchIn(content)
                    recordChatStep(userEntity, AgentActionKind.THINKING,
                        if (codeRequest) "در حال بررسی درخواست کدنویسی…" else "در حال آماده‌سازی پاسخ…",
                        if (codeRequest) "Processing coding request…" else "Preparing response…",
                        requestSettings.selectedModel)
                    val learnPerformance = !busyAgent && !localDiagnostic && requestSettings.memoryEnabled &&
                        isAgentToolEnabled(ToolCategory.MEMORY)
                    val performance = if (learnPerformance) {
                        try { preferencesStore?.readAgentPerformance().orEmpty() }
                        catch (_: IOException) { emptyMap() }
                    } else emptyMap()
                    val observations = mutableListOf<Pair<String, Long>>()
                    val execution = IntelligentAgentEngine.execute(
                        primary = firstTarget, fallback = backupTarget,
                        performance = performance,
                        onObservation = { key, sample -> if (learnPerformance) observations.add(key to sample) },
                        allowOnlineHandoff = onlineConsent,
                        reviewComplexAnswers = !busyAgent && !localDiagnostic,
                        onReview = { model ->
                            recordChatStep(userEntity, AgentActionKind.THINKING,
                                "در حال بازبینی مستقل آفلاین…", "Independent offline review…", model)
                        },
                        onAttempt = { id, model ->
                            recordChatStep(userEntity, AgentActionKind.THINKING,
                                "در حال بررسی پاسخ ایجنت…", "Checking agent response…", "$id / $model")
                        },
                        request = AiRequest(
                            model = requestSettings.selectedModel,
                            systemInstruction = sysPrompt + (style?.first ?: ""),
                            history = historySnapshot,
                            userPrompt = if (localDiagnostic) content else cleanPrompt,
                            bridgeSystemInstructionEn = role.systemPromptEn + (style?.second ?: "")
                        )
                    )
                    if (learnPerformance && _settings.value.memoryEnabled && isAgentToolEnabled(ToolCategory.MEMORY)) {
                        try { preferencesStore?.recordAgentPerformance(observations) }
                        catch (_: IOException) { /* Statistics must not block a completed response. */ }
                    }
                    when (val result = execution.result) {
                        is AiResult.Success -> {
                            ensureActive()
                            replyText = IndependentAnswerReview.qualify(result.data.text, execution.review, isFa, execution.reviewNote)
                            usedTokens = result.data.usage.totalTokens
                            answeredModel = result.data.model
                            failoverCount = result.data.failoverAttempts + if (primaryTarget == null) 1 else 0
                            _connectionStatus.value = ConnectionStatus.CONNECTED
                            _connectionMessage.value = ""
                            if (failoverCount > 0 || execution.attemptedProviders.size > 1) {
                                _lastFailoverPath.value = "${requestSettings.selectedModel} -> ${execution.providerId}/$answeredModel"
                            }
                            _voiceState.update { it.copy(lastReply = replyText.take(280)) }
                            if (speakReplyOverride || _settings.value.voiceAutoSpeak) {
                                if (speakReplyOverride) {
                                    if (activeConversationId == userEntity.conversationId && _settings.value.aiProvider == execution.providerId && chatCapabilities().liveVoice) voiceEngine?.speak(replyText, _voiceState.value.selectedLanguage)
                                }
                            }
                        }
                        is AiResult.Failure -> {
                            replyText = if (isFa) result.messageFa else result.messageEn
                            usedTokens = 0
                            _connectionStatus.value = ConnectionStatus.ERROR
                            _connectionMessage.value = replyText
                        }
                    }
                } else {
                    replyText = if (!agentEnabled(activeProviderId)) {
                        if (isFa) "این ایجنت غیرفعال است. آن را از تنظیمات فعال کنید." else "This agent is disabled. Enable it in settings."
                    } else if (provider == null) {
                        if (isFa) {
                            "پیام شما ذخیره شد، اما ارائه‌دهنده «${ProviderCatalog.findById(activeProviderId)?.displayName ?: activeProviderId}» در حال حاضر در موتور اتصال NOVA ثبت نشده است. لطفاً یک ارائه‌دهندهٔ پشتیبانی‌شده انتخاب کنید."
                        } else {
                            "Your message was saved, but provider '${ProviderCatalog.findById(activeProviderId)?.displayName ?: activeProviderId}' is not currently registered in NOVA. Please select a supported provider."
                        }
                    } else if (isFa) {
                        "پیام شما در Room ذخیره شد. کلید API ارائه‌دهندهٔ انتخاب‌شده را وارد کنید یا یک مدل آفلاین/سرور محلی فعال کنید."
                    } else {
                        "Message saved to Room. Add the selected provider's API key or activate an offline/local server model."
                    }
                    usedTokens = 0
                }

                ensureActive()
                // A conversation deleted while the provider was working must not be recreated.
                if (!database.conversationDao().exists(userEntity.conversationId)) return@launch
                val assistantMsgId = "a-${UUID.randomUUID()}"
                if (answeredModel != null) {
                    messageModelMeta[assistantMsgId] = answeredModel to failoverCount
                }
                database.messageDao().upsert(
                    replyForRequest(userEntity, assistantMsgId, replyText, currentTimeLabel(), usedTokens, System.currentTimeMillis())
                )
                val code = replyText.substringAfter("```", "").substringBefore("```").trim()
                when {
                    answeredModel == null -> recordChatStep(userEntity, AgentActionKind.ERROR, "پاسخ دریافت نشد", "No response", replyText)
                    code.isNotBlank() -> recordChatStep(userEntity, AgentActionKind.COMPLETED, "پیش‌نمایش کد", "Code preview", code)
                    else -> recordChatStep(userEntity, AgentActionKind.COMPLETED, "پاسخ دریافت شد", "Response received", replyText)
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                recordChatStep(userEntity, AgentActionKind.ERROR, "پاسخ متوقف شد", "Reply stopped")
                throw cancelled
            } catch (_: Exception) {
                recordChatStep(userEntity, AgentActionKind.ERROR, "خطا در ارسال یا ذخیره", "Could not send or save")
                _connectionStatus.value = ConnectionStatus.ERROR
                _connectionMessage.value = if (isFa) "ارسال یا ذخیره پاسخ انجام نشد. دوباره تلاش کنید." else "Sending or saving the response failed. Try again."
            } finally {
                _isSendingMessage.value = false
            }
        }
    }

    fun setMessageFeedback(messageId: String, tapped: MessageFeedback) {
        if (visibleConversationId != activeConversationId) return
        val current = _messages.value.firstOrNull { it.id == messageId } ?: return
        val nextFeedback = MessageActionLogic.toggleFeedback(current.feedback, tapped.storageValue)
        _messages.update { list -> list.map { if (it.id == messageId) it.copy(feedback = nextFeedback) else it } }
        val db = database ?: return
        if (messageId == "msg-welcome") return
        viewModelScope.launch {
            try {
                db.messageDao().updateFeedback(messageId, nextFeedback)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _messages.update { list -> list.map {
                    if (it.id == messageId && it.feedback == nextFeedback) it.copy(feedback = current.feedback) else it
                } }
            }
        }
    }

    fun startReplyToMessage(message: ChatMessage) {
        if (visibleConversationId != activeConversationId || _messages.value.none { it.id == message.id }) return
        _replyTarget.value = ReplyQuote(
            messageId = message.id,
            preview = MessageActionLogic.buildReplyPreview(message.text),
            fullText = message.text,
            isUser = message.isUser
        )
    }

    fun clearReplyTarget() {
        _replyTarget.value = null
    }

    fun submitMessageReport(message: ChatMessage, reason: MessageReportReason, note: String, onResult: (Boolean) -> Unit) {
        val db = database
        if (db == null || visibleConversationId != activeConversationId ||
            !MessageActionLogic.isValidReport(reason.id, note) || _messages.value.none { it.id == message.id }) {
            onResult(false)
            return
        }
        val entity = MessageReportEntity(
            id = "rpt-${UUID.randomUUID()}",
            messageId = message.id,
            conversationId = activeConversationId,
            reason = reason.id,
            note = MessageActionLogic.sanitizeReportNote(note).takeIf { it.isNotBlank() },
            messageSnippet = MessageActionLogic.buildReplyPreview(message.text, maxChars = 240),
            createdAtMillis = System.currentTimeMillis()
        )
        viewModelScope.launch {
            try {
                if (!db.messageDao().belongsToConversation(entity.messageId, entity.conversationId)) {
                    onResult(false)
                    return@launch
                }
                db.messageReportDao().insert(entity)
                onResult(true)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                onResult(false)
            }
        }
    }

    fun selectConversation(conversationId: String) {
        clearReplyTarget()
        visibleConversationId = if (database == null) conversationId else null
        activeConversationId = conversationId
        observeMessages(conversationId)
    }

    fun startNewConversation() {
        val id = "conv-${UUID.randomUUID()}"
        clearReplyTarget()
        visibleConversationId = if (database == null) id else null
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

    private suspend fun saveAgentReport(report: AgentEvent.RunReport) {
        val conversationId = report.conversationId ?: return
        val now = System.currentTimeMillis()
        val message = MessageEntity(
            id = "agent-report-" + report.runId,
            conversationId = conversationId,
            isUser = false,
            text = report.summary,
            timestampLabel = currentTimeLabel(),
            createdAtMillis = now,
            reportUrl = report.url,
            reportHtml = report.html?.take(128 * 1024),
            reportImage = report.image?.takeIf { it.size <= 512 * 1024 }
        )
        val db = database
        if (db == null) {
            if (conversationId == activeConversationId) {
                _messages.update { it + ChatMessage(message.id, false, message.text, message.timestampLabel, reportUrl = message.reportUrl, reportHtml = message.reportHtml, reportImage = message.reportImage) }
            }
        } else {
            // If history was deleted during the run, do not resurrect that conversation.
            runCatching {
                if (db.conversationDao().exists(conversationId)) db.messageDao().upsert(message)
            }.onFailure {
                _connectionMessage.value = if (_settings.value.language == AppLanguage.FA) "ذخیره گزارش Agent انجام نشد." else "Could not save Agent report."
            }
        }
    }

    fun startAgentTask(requestText: String) {
        if (securityGuard?.isEmergencyStopped() == true) { showEmergencyStatus(true); return }
        _chatToolPlan.value = null
        _chatActivity.value = null
        orchestrator?.let {
            val (providerLabel, _, modelLabel) = activeConnectionSummary()
            it.startTask(
                userRequest = requestText,
                language = _settings.value.language,
                model = _settings.value.selectedModel,
                requireApprovalForRisky = _settings.value.automationRequireApproval,
                providerId = _settings.value.aiProvider,
                conversationId = activeConversationId
            )
            it.updateConnectionMeta(
                providerLabel = providerLabel,
                activeModelLabel = modelLabel,
                failoverPath = _lastFailoverPath.value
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
        if (securityGuard?.isEmergencyStopped() == true) { showEmergencyStatus(true); return }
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
        if (securityGuard?.isEmergencyStopped() == true) { showEmergencyStatus(true); return }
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

    fun toggleLiveMonitorExpanded() {
        orchestrator?.toggleMonitorExpanded()
            ?: _fallbackMonitor.update { it.copy(isExpanded = !it.isExpanded) }
    }

    fun collapseLiveMonitor() {
        orchestrator?.setMonitorExpanded(false)
            ?: _fallbackMonitor.update { it.copy(isExpanded = false) }
    }

    fun openLiveMonitor() {
        orchestrator?.openMonitor()
            ?: _fallbackMonitor.update { it.copy(isVisible = true) }
    }

    fun dismissLiveMonitor() {
        orchestrator?.dismissMonitor()
            ?: _fallbackMonitor.update { it.copy(isVisible = false, isExpanded = false) }
    }

    fun cancelAgent() {
        backgroundTaskScheduler?.cancelAgentDiagnostics()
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

    private fun observeVoiceEngine() {
        val engine = voiceEngine ?: return
        viewModelScope.launch {
            engine.isListening.collect { listening ->
                _voiceState.update {
                    it.copy(
                        isListening = listening,
                        statusFa = if (listening) "در حال شنیدن…" else "آماده شنیدن فرمان صوتی",
                        statusEn = if (listening) "Listening…" else "Ready to listen"
                    )
                }
            }
        }
        viewModelScope.launch {
            engine.isSpeaking.collect { speaking ->
                _voiceState.update { it.copy(isSpeaking = speaking) }
            }
        }
        viewModelScope.launch {
            engine.transcript.collect { text ->
                if (text.isNotBlank()) {
                    _voiceState.update { it.copy(transcript = text) }
                }
            }
        }
        viewModelScope.launch {
            engine.rmsLevel.collect { level ->
                _voiceState.update { it.copy(rmsLevel = level) }
            }
        }
        viewModelScope.launch {
            engine.statusMessage.collect { msg ->
                if (msg.isNotBlank()) {
                    _voiceState.update { it.copy(statusFa = msg, statusEn = msg) }
                }
            }
        }
        viewModelScope.launch {
            engine.diagnosticFa.collect { diag ->
                _voiceState.update { it.copy(diagnosticMessageFa = diag) }
            }
        }
        viewModelScope.launch {
            engine.diagnosticEn.collect { diag ->
                _voiceState.update { it.copy(diagnosticMessageEn = diag) }
            }
        }
        viewModelScope.launch {
            engine.finalTranscript.collect { finalText ->
                if (!finalText.isNullOrBlank()) {
                    engine.consumeFinalTranscript()
                    if (chatCapabilities().liveVoice) sendUserMessage(text = finalText, speakReplyOverride = true)
                }
            }
        }
    }

    fun setAgentRole(role: AgentRolePreset) {
        _settings.update { it.copy(activeRole = role) }
        persistSettings()
    }

    val voiceAvailability: StateFlow<com.example.novaaiagent.platform.voice.VoiceAvailability>
        get() = voiceEngine?.availability ?: emptyVoiceAvailability

    fun chatCapabilities(
        snapshot: NovaSettingsState = _settings.value,
        loaded: Boolean = localEngineStatus.value.loadedModelName != null,
        availability: com.example.novaaiagent.platform.voice.VoiceAvailability = voiceAvailability.value
    ): com.example.novaaiagent.core.ai.ChatCapabilities =
        com.example.novaaiagent.core.ai.ChatCapabilities.resolve(
            providerId = snapshot.aiProvider,
            configured = agentEnabled(snapshot.aiProvider) && providerRegistry?.get(snapshot.aiProvider) != null &&
                (snapshot.aiProvider == "local_mediapipe" || snapshot.apiConfigured),
            localModelLoaded = loaded,
            networkAvailable = availability.network,
            internetAvailable = availability.internet,
            speechAvailable = availability.speech,
            ttsAvailable = availability.tts
        )

    fun effectiveCapabilities(
        snapshot: NovaSettingsState = _settings.value,
        availability: com.example.novaaiagent.platform.voice.VoiceAvailability = voiceAvailability.value
    ): com.example.novaaiagent.core.ai.EffectiveCapabilities =
        com.example.novaaiagent.core.ai.DynamicCapabilitiesResolver.resolve(
            providerId = snapshot.aiProvider,
            modelId = snapshot.selectedModel,
            configured = agentEnabled(snapshot.aiProvider) && providerRegistry?.get(snapshot.aiProvider) != null &&
                (snapshot.aiProvider == "local_mediapipe" || snapshot.apiConfigured),
            hasVerifiedInternet = availability.internet,
            hasSpeechRecognizer = availability.speech,
            hasTts = availability.tts
        )

    fun routeAgentCandidate(
        candidates: List<com.example.novaaiagent.agent.AgentCandidate>,
        requiredCapability: String,
        preferredId: String? = null,
        containsPrivateData: Boolean = false
    ): com.example.novaaiagent.agent.RouteResult =
        com.example.novaaiagent.agent.MultiAgentRouter.select(
            candidates = candidates,
            requiredCapability = requiredCapability,
            preferredId = preferredId,
            containsPrivateData = containsPrivateData
        )

    fun refreshVoiceDiagnostics() {
        voiceEngine?.refreshDiagnostics(_voiceState.value.selectedLanguage)
    }

    fun stopVoiceSession() {
        voiceEngine?.stopListening()
        voiceEngine?.stopSpeaking()
    }

    fun stopVoiceSpeaking() {
        voiceEngine?.stopSpeaking()
    }

    private fun seedOfflineModelsList(): List<LocalModelEntity> = DirectModelCatalog.models.map { spec ->
        LocalModelEntity(
            id = spec.id, name = spec.name, parametersLabel = spec.parameters + " parameters",
            sizeLabel = spec.sizeLabel, contextLabel = "1,280 token KV cache",
            formatBadge = "MediaPipe .task", isMediaPipeDirect = true, downloadUrl = spec.downloadUrl,
            notesFa = "دانلود مستقیم عمومی، بررسی SHA-256", notesEn = "Public direct download, SHA-256 verified"
        )
    } + listOf(
        LocalModelEntity(
            id = "gemma3-1b-it-mediapipe",
            name = "Gemma 3 1B IT",
            parametersLabel = "1B parameters",
            sizeLabel = "555 MB",
            contextLabel = "2,048 token context",
            formatBadge = "MediaPipe .task",
            isMediaPipeDirect = true,
            downloadUrl = "https://huggingface.co/litert-community/Gemma3-1B-IT/blob/main/gemma3-1b-it-int4.task",
            notesFa = "بستهٔ MediaPipe برای اجرای آفلاین",
            notesEn = "MediaPipe bundle for offline use"
        ),
        LocalModelEntity(
            id = "qwen3-4b-litert",
            name = "Qwen3 4B (LiteRT-LM)",
            parametersLabel = "4B parameters",
            sizeLabel = "2.2 GB",
            contextLabel = "4,096 token context",
            formatBadge = ".litertlm",
            isMediaPipeDirect = false,
            downloadUrl = "https://huggingface.co/litert-community/Qwen3-4B",
            notesFa = "بهینه برای موبایل (فرمت LiteRT-LM)",
            notesEn = "Mobile-optimized LiteRT-LM build"
        ),
        LocalModelEntity(
            id = "gemma-2b-it-mediapipe",
            name = "Gemma 2B IT (MediaPipe)",
            parametersLabel = "2B parameters",
            sizeLabel = "1.35 GB",
            contextLabel = "2,048 token context",
            formatBadge = "MediaPipe .bin",
            isMediaPipeDirect = true,
            downloadUrl = "https://huggingface.co/google/gemma-2b-it-tflite/blob/main/gemma-2b-it-cpu-int4.bin",
            notesFa = "نسخهٔ گوگل برای پردازندهٔ اصلی (INT4)",
            notesEn = "Google CPU build (INT4)"
        ),
        LocalModelEntity(
            id = "gemma-2b-it-official",
            name = "Google Gemma 2B IT",
            parametersLabel = "2B parameters",
            sizeLabel = "1.6 GB",
            contextLabel = "8,192 token context",
            formatBadge = "Official Repo",
            isMediaPipeDirect = false,
            downloadUrl = "https://huggingface.co/google/gemma-2b-it",
            notesFa = "مخزن رسمی گوگل (نیازمند تأیید مجوز)",
            notesEn = "Official Google repository"
        ),
        LocalModelEntity(
            id = "qwen3-4b-gguf",
            name = "Qwen3 4B (GGUF)",
            parametersLabel = "4B parameters",
            sizeLabel = "2.5 GB",
            contextLabel = "32,768 token context",
            formatBadge = "GGUF / Ollama",
            isMediaPipeDirect = false,
            downloadUrl = "https://huggingface.co/Qwen/Qwen3-4B-GGUF",
            notesFa = "مناسب Ollama / LM Studio / llama.cpp",
            notesEn = "For Ollama / LM Studio / llama.cpp"
        ),
        LocalModelEntity(
            id = "qwen25-15b-gguf",
            name = "Qwen 2.5 1.5B Instruct",
            parametersLabel = "1.5B parameters",
            sizeLabel = "1.0 GB",
            contextLabel = "32,768 token context",
            formatBadge = "GGUF / Ollama",
            isMediaPipeDirect = false,
            downloadUrl = "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF",
            notesFa = "سبک، سریع و چندزبانه",
            notesEn = "Fast multilingual GGUF model"
        ),
        LocalModelEntity(
            id = "llama-32-1b-gguf",
            name = "Llama 3.2 1B Instruct",
            parametersLabel = "1B parameters",
            sizeLabel = "0.8 GB",
            contextLabel = "8,192 token context",
            formatBadge = "GGUF / Ollama",
            isMediaPipeDirect = false,
            downloadUrl = "https://huggingface.co/bartowski/Llama-3.2-1B-Instruct-GGUF",
            notesFa = "خیلی سبک برای سرور محلی یا llama.cpp",
            notesEn = "Ultra-light GGUF model"
        ),
        LocalModelEntity(
            id = "deepseek-r1-15b-unsloth",
            name = "DeepSeek R1 Distill Qwen 1.5B (Unsloth)",
            parametersLabel = "1.5B parameters",
            sizeLabel = "1.1 GB",
            contextLabel = "4,096 token context",
            formatBadge = "GGUF Reasoning",
            isMediaPipeDirect = false,
            downloadUrl = "https://huggingface.co/unsloth/DeepSeek-R1-Distill-Qwen-1.5B-GGUF",
            notesFa = "مدل استدلالی سبک (Q4_K_XL)",
            notesEn = "Lightweight reasoning GGUF"
        ),
        LocalModelEntity(
            id = "deepseek-r1-15b-bartowski",
            name = "DeepSeek R1 Distill Qwen 1.5B (Q4_K_M)",
            parametersLabel = "1.5B parameters",
            sizeLabel = "1.12 GB",
            contextLabel = "4,096 token context",
            formatBadge = "GGUF Reasoning",
            isMediaPipeDirect = false,
            downloadUrl = "https://huggingface.co/bartowski/DeepSeek-R1-Distill-Qwen-1.5B-GGUF",
            notesFa = "نسخه کوانتیزه‌شده imatrix Q4_K_M",
            notesEn = "imatrix quantized Q4_K_M GGUF"
        ),
        LocalModelEntity(
            id = "smollm2-17b-gguf",
            name = "SmolLM2 1.7B Instruct",
            parametersLabel = "1.7B parameters",
            sizeLabel = "1.05 GB",
            contextLabel = "8,192 token context",
            formatBadge = "GGUF / Fast",
            isMediaPipeDirect = false,
            downloadUrl = "https://huggingface.co/HuggingFaceTB/SmolLM2-1.7B-Instruct-GGUF",
            notesFa = "سرعت بسیار بالا روی سخت‌افزار سبک",
            notesEn = "Very fast compact GGUF"
        )
    )

    fun activeConnectionSummary(): Triple<String, String, String> {
        val s = _settings.value
        val providerLabel = ProviderCatalog.findById(s.aiProvider)?.displayName ?: s.aiProvider
        val maskedKey = when (s.aiProvider) {
            "openrouter" -> maskApiKey(secureStorage?.getOpenRouterKey())
            "gemini" -> maskApiKey(secureStorage?.getApiKey())
            "local_openai", "ollama", "lm_studio", "freellmapi", "custom" -> s.localServerBaseUrl.ifBlank { "LAN Server" }
            "local_mediapipe" -> localInferenceEngine?.status?.value?.loadedModelName ?: "gemma3-1b-it-mediapipe"
            else -> maskApiKey(secureStorage?.getProviderKey(s.aiProvider))
        }
        return Triple(providerLabel, maskedKey, s.selectedModel)
    }

    private fun maskApiKey(raw: String?): String {
        val k = raw?.trim().orEmpty()
        if (k.isEmpty()) return "Not set"
        if (k.length <= 10) return "***"
        return "${k.take(6)}***${k.takeLast(3)}"
    }

    fun toggleVoiceListening() {
        val engine = voiceEngine
        val lang = _voiceState.value.selectedLanguage
        if (engine == null) {
            _voiceState.update {
                it.copy(
                    statusFa = "موتور صوتی روی این نمونه در دسترس نیست.",
                    statusEn = "Voice engine is unavailable."
                )
            }
            return
        }
        if (_voiceState.value.isListening) {
            engine.stopListening()
        } else if (chatCapabilities().liveVoice) {
            engine.startListening(lang)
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

    /** Import validated backup entries in one transaction; never overwrite existing memory. */
    suspend fun importMemoryBackup(entries: List<Triple<MemoryScope, String, String>>): Int {
        require(entries.size <= 500 && entries.all { (_, title, body) ->
            title.isNotBlank() && title.length <= 160 && body.isNotBlank() && body.length <= 10000
        })
        val db = requireNotNull(database) { "Memory database unavailable" }
        return db.withTransaction {
            val dao = db.memoryDao()
            val existing = dao.observeAll().first().map { Triple(it.scope, it.title, it.content) }.toMutableSet()
            var imported = 0
            for ((scope, title, body) in entries) {
                if (existing.add(Triple(scope.name, title, body))) {
                    dao.upsert(DbMemoryEntity("mem-${UUID.randomUUID()}", scope.name, title, body, System.currentTimeMillis()))
                    imported++
                }
            }
            imported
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
        if (id == activeConversationId) clearReplyTarget()
        if (database == null) {
            _history.update { list -> list.filterNot { it.id == id } }
            if (_history.value.isEmpty()) _historyLoadState.value = HistoryLoadState.EMPTY
            return
        }
        viewModelScope.launch {
            database.agentDao().deleteRun(id)
            database.messageReportDao().clearForConversation(id)
            database.conversationDao().deleteById(id)
        }
    }

    fun clearAllHistory() {
        backgroundTaskScheduler?.cancelAgentDiagnostics()
        clearReplyTarget()
        if (database == null) {
            _history.value = emptyList()
            _historyLoadState.value = HistoryLoadState.EMPTY
            return
        }
        viewModelScope.launch {
            database.agentDao().clearAllRuns()
            database.messageReportDao().clearAll()
            database.messageDao().clearAll()
            database.conversationDao().clearAll()
        }
    }

    fun clearAllMemories() {
        viewModelScope.launch {
            try { preferencesStore?.clearAgentPerformance() }
            catch (_: IOException) { /* Existing memory deletion still proceeds. */ }
        }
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
        voiceEngine?.release()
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
            toolRegistry: ToolRegistry,
            openRouterProvider: OpenRouterProvider? = null,
            localInferenceEngine: LocalInferenceEngine? = null,
            onLocalServerBaseUrlChanged: ((String) -> Unit)? = null,
            onProviderBaseUrlChanged: ((String, String) -> Unit)? = null,
            voiceEngine: VoiceEngine? = null,
            securityGuard: SecurityGuard? = null,
            localModelDownloader: LocalModelDownloader? = null,
            languageBridge: MlKitLanguageBridge? = null,
            downloadCoordinator: NovaDownloadCoordinator? = null,
            backgroundTaskScheduler: BackgroundTaskScheduler? = null
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return NovaStateHolder(
                    database = database,
                    secureStorage = secureStorage,
                    preferencesStore = preferencesStore,
                    providerRegistry = providerRegistry,
                    toolRegistry = toolRegistry,
                    openRouterProvider = openRouterProvider,
                    localInferenceEngine = localInferenceEngine,
                    onLocalServerBaseUrlChanged = onLocalServerBaseUrlChanged,
                    onProviderBaseUrlChanged = onProviderBaseUrlChanged,
                    voiceEngine = voiceEngine,
                    securityGuard = securityGuard,
                    localModelDownloader = localModelDownloader,
                    languageBridge = languageBridge,
                    downloadCoordinator = downloadCoordinator,
                    backgroundTaskScheduler = backgroundTaskScheduler
                ) as T
            }
        }
    }
}


/** Keep provider history tied to the original request, not the current screen selection. */
internal suspend fun MessageDao.historyForRequest(request: MessageEntity): List<AiMessage> =
    observeByConversation(request.conversationId).first()
        .map { AiMessage(isUser = it.isUser, text = it.text) }

/** Replies always inherit the initiating conversation ID, even after navigation. */
internal fun replyForRequest(
    request: MessageEntity,
    id: String,
    text: String,
    timestampLabel: String,
    tokenCount: Int,
    createdAtMillis: Long
): MessageEntity = MessageEntity(
    id = id,
    conversationId = request.conversationId,
    isUser = false,
    text = text,
    timestampLabel = timestampLabel,
    tokenCount = tokenCount,
    createdAtMillis = createdAtMillis
)
