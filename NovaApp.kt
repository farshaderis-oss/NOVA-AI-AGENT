package com.example.novaaiagent

import android.app.Application
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.first
import com.example.novaaiagent.agent.ToolRegistry
import com.example.novaaiagent.core.ai.GeminiApiProvider
import com.example.novaaiagent.core.ai.AnthropicApiProvider
import com.example.novaaiagent.core.ai.CatalogOpenAiCompatibleProvider
import com.example.novaaiagent.core.ai.ProviderCatalog
import com.example.novaaiagent.core.ai.LocalInferenceProvider
import com.example.novaaiagent.core.ai.NovaLanguageBridge
import com.example.novaaiagent.core.ai.LanguageBridgeMode
import com.example.novaaiagent.platform.localai.MlKitLanguageBridge
import com.example.novaaiagent.core.ai.NovaCoreEngine
import com.example.novaaiagent.core.ai.ProcessingPowerPolicy
import com.example.novaaiagent.core.security.SafeUpdateVerifier
import com.example.novaaiagent.core.security.SecurityGuard
import com.example.novaaiagent.core.security.UpdatePackage
import com.example.novaaiagent.core.security.UpdateVerificationResult
import com.example.novaaiagent.data.local.DatabaseMigrationGuard
import com.example.novaaiagent.data.local.MigrationAuditResult
import com.example.novaaiagent.data.local.MigrationStep
import com.example.novaaiagent.core.ai.OpenAiCompatibleProvider
import com.example.novaaiagent.core.ai.OpenRouterProvider
import com.example.novaaiagent.core.ai.ProviderRegistry
import com.example.novaaiagent.core.ai.AgentAvailabilityPolicy
import com.example.novaaiagent.core.ai.FallbackChainManager
import com.example.novaaiagent.core.security.SecureStorageManager
import com.example.novaaiagent.data.local.NovaDatabase
import com.example.novaaiagent.data.preferences.PreferencesStore
import com.example.novaaiagent.platform.localai.LocalInferenceEngine
import com.example.novaaiagent.platform.localai.LocalModelDownloader
import com.example.novaaiagent.platform.localai.NovaDownloadCoordinator
import com.example.novaaiagent.platform.voice.VoiceEngine
import com.example.novaaiagent.platform.tools.BatteryStatusTool
import com.example.novaaiagent.platform.tools.DeviceInfoTool
import com.example.novaaiagent.platform.tools.LaunchIntentActionTool
import com.example.novaaiagent.platform.tools.MemorySaveTool
import com.example.novaaiagent.platform.tools.MemorySearchTool
import com.example.novaaiagent.platform.tools.NotificationRoleStatusTool
import com.example.novaaiagent.platform.tools.OpenSystemSettingsTool
import com.example.novaaiagent.platform.tools.WebFetchPreviewTool

class NovaApp : Application() {
    lateinit var database: NovaDatabase
        private set
    lateinit var secureStorage: SecureStorageManager
        private set
    lateinit var preferencesStore: PreferencesStore
        private set
    lateinit var localInferenceEngine: LocalInferenceEngine
        private set
    val languageBridge by lazy { MlKitLanguageBridge(this) }
    val downloadCoordinator by lazy { NovaDownloadCoordinator(this) }
    val backgroundTaskScheduler by lazy { com.example.novaaiagent.worker.BackgroundTaskScheduler(this) }
    lateinit var localModelDownloader: LocalModelDownloader
        private set
    lateinit var voiceEngine: VoiceEngine
        private set
    lateinit var openRouterProvider: OpenRouterProvider
        private set
    lateinit var agentAvailability: AgentAvailabilityPolicy
        private set
    lateinit var providerRegistry: ProviderRegistry
        private set
    lateinit var toolRegistry: ToolRegistry
        private set
    lateinit var securityGuard: SecurityGuard
        private set
    lateinit var processingPowerPolicy: ProcessingPowerPolicy
        private set

    val providerBaseUrls: MutableMap<String, String> = ConcurrentHashMap()

    @Volatile
    var currentLocalServerBaseUrl: String = "http://127.0.0.1:11434/v1"

    override fun onCreate() {
        super.onCreate()
        database = NovaDatabase.getInstance(this)
        secureStorage = SecureStorageManager(this)
        preferencesStore = PreferencesStore(this)
        val agentPrefs = getSharedPreferences("nova_agent_availability", MODE_PRIVATE)
        agentAvailability = AgentAvailabilityPolicy(
            initialDisabled = agentPrefs.getStringSet("disabled_providers", emptySet()).orEmpty(),
            persist = { agentPrefs.edit().putStringSet("disabled_providers", it).commit() }
        )
        localInferenceEngine = LocalInferenceEngine(this) { agentAvailability.isEnabled("local_mediapipe") }
        localModelDownloader = LocalModelDownloader(this)
        voiceEngine = VoiceEngine(this)
        openRouterProvider = OpenRouterProvider(
            fallbackManager = FallbackChainManager(
                initialDisabledModelIds = agentPrefs.getStringSet("disabled_openrouter_models", emptySet()).orEmpty(),
                persistDisabledModelIds = { agentPrefs.edit().putStringSet("disabled_openrouter_models", it).commit() }
            ),
            isEnabled = { agentAvailability.isEnabled("openrouter") },
            backupKeys = secureStorage::authorizedOpenRouterBackupKeys,
            initialPlatformBlockedUntil = agentPrefs.getLong("openrouter_platform_blocked_until", 0L),
            persistPlatformBlockedUntil = { until -> agentPrefs.edit().putLong("openrouter_platform_blocked_until", until).commit() }
        )

        val localOpenAiProvider = OpenAiCompatibleProvider(
            baseUrlProvider = { providerBaseUrls["local_openai"] ?: currentLocalServerBaseUrl }
        )
        val batteryTool = BatteryStatusTool(this)
        val deviceTool = DeviceInfoTool(this)
        val memorySearchTool = MemorySearchTool(database.memoryDao())
        val novaCoreEngine = NovaCoreEngine(
            batteryStatus = { fa ->
                val result = batteryTool.execute(com.example.novaaiagent.agent.ToolInput())
                if (fa) result.summaryFa else result.summaryEn
            },
            deviceStatus = { fa ->
                val result = deviceTool.execute(com.example.novaaiagent.agent.ToolInput())
                if (fa) result.summaryFa else result.summaryEn
            },
            networkStatus = { fa ->
                val manager = getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
                val caps = manager.getNetworkCapabilities(manager.activeNetwork)
                val validated = caps?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
                val type = when {
                    caps == null -> "Offline"
                    caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                    caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                    caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
                    else -> "Other"
                }
                if (fa) {
                    val connection = when (type) {
                        "Wi-Fi" -> "وای‌فای"
                        "Cellular" -> "دیتای موبایل"
                        "Ethernet" -> "شبکه کابلی"
                        "Offline" -> "قطع"
                        else -> "سایر"
                    }
                    val access = if (validated) "دسترسی به اینترنت تأیید شده است." else "دسترسی به اینترنت تأیید نشده است."
                    "اتصال فعلی گوشی: $connection. $access\n" +
                        "هنوز سرعت اینترنت یا وضعیت خط مودم اندازه‌گیری نشده است؛ بنابراین نمی‌توانم علت کندی را قطعی اعلام کنم."
                } else {
                    val access = if (validated) "Internet access is validated." else "Internet access is not validated."
                    "Current connection: $type. $access\n" +
                        "Internet speed and modem line quality have not been measured, so the cause of slowness is not confirmed."
                }
            },
            memoryLookup = { query, fa ->
                val result = memorySearchTool.execute(com.example.novaaiagent.agent.ToolInput(query = query))
                if (fa) result.summaryFa else result.summaryEn
            }
        )
        val bridge = NovaLanguageBridge(
            modeFor = { model ->
                preferencesStore.languageBridgeModesFlow.first()[model]
                    ?: if (languageBridge.translationEnabled()) LanguageBridgeMode.ENHANCED else LanguageBridgeMode.DIRECT
            },
            packReady = languageBridge::ready,
            translate = languageBridge::translate
        ).apply { translationBudget = languageBridge::translationBudgetMillis }
        val localMediaPipeProvider = LocalInferenceProvider(localInferenceEngine, bridge) { command, fa ->
            val intent = NovaCoreEngine.classify(command).intent
            val group = when (intent) {
                NovaCoreEngine.OfflineIntent.BATTERY, NovaCoreEngine.OfflineIntent.DEVICE, NovaCoreEngine.OfflineIntent.NETWORK -> "sys"
                NovaCoreEngine.OfflineIntent.MEMORY -> "mem"
                else -> null
            }
            if (group != null && (group !in preferencesStore.enabledToolsFlow.first() ||
                    (group == "mem" && !preferencesStore.settingsFlow.first().memoryEnabled))) {
                if (fa) "این ابزار در تنظیمات غیرفعال است." else "This tool is disabled in settings."
            } else {
                novaCoreEngine.handle(command, fa)
            }
        }

        val nativeProviderIds = setOf("openrouter", "gemini", "anthropic", "local_mediapipe")
        val localProviderIds = setOf("ollama", "lm_studio", "freellmapi")
        val catalogProviders = ProviderCatalog.entries
            .filterNot { it.id in nativeProviderIds }
            .map { entry ->
                CatalogOpenAiCompatibleProvider(
                    id = entry.id,
                    displayName = entry.displayName,
                    supportedModels = listOf(entry.defaultModel),
                    baseUrlProvider = {
                        providerBaseUrls[entry.id] ?: entry.defaultBaseUrl
                    }
                )
            }
        val customProvider = CatalogOpenAiCompatibleProvider(
            id = "custom",
            displayName = "Custom OpenAI-compatible",
            supportedModels = listOf("default"),
            baseUrlProvider = { providerBaseUrls["custom"] ?: currentLocalServerBaseUrl }
        )

        providerRegistry = ProviderRegistry(
            listOf(
                openRouterProvider,
                GeminiApiProvider(),
                AnthropicApiProvider(baseUrlProvider = { "https://api.anthropic.com/v1" }),
                localOpenAiProvider,
                localMediaPipeProvider,
                customProvider
            ) + catalogProviders,
            availability = agentAvailability
        )
        processingPowerPolicy = ProcessingPowerPolicy()
        check(
            DatabaseMigrationGuard.validateChain(
                fromVersion = 1,
                targetVersion = 3,
                steps = listOf(MigrationStep(1, 2), MigrationStep(2, 3))
            ) is MigrationAuditResult.Valid
        ) { "Room migration chain audit failed." }

        toolRegistry = ToolRegistry(
            listOf(
                BatteryStatusTool(this),
                DeviceInfoTool(this),
                OpenSystemSettingsTool(this),
                LaunchIntentActionTool(this),
                MemorySearchTool(database.memoryDao()),
                MemorySaveTool(database.memoryDao()),
                WebFetchPreviewTool(this),
                NotificationRoleStatusTool(this)
            )
        )
        val emergencyPrefs = getSharedPreferences("nova_security_state", MODE_PRIVATE)
        securityGuard = SecurityGuard(
            allowlist = toolRegistry.all().associate { it.id to it.riskLevel },
            initialEmergencyStopped = runCatching { emergencyPrefs.getBoolean("emergency_stopped", false) }.getOrDefault(true),
            persistEmergencyStopped = { stopped -> emergencyPrefs.edit().putBoolean("emergency_stopped", stopped).commit() }
        )
        com.example.novaaiagent.platform.localai.GemmaTextPack.syncIfNeeded(
            this, localInferenceEngine.backupFolder.value
        )
    }

    fun verifyUpdatePackage(
        pkg: UpdatePackage,
        currentVersionCode: Int,
        availableStorageBytes: Long
    ): UpdateVerificationResult = SafeUpdateVerifier.verify(pkg, currentVersionCode, availableStorageBytes)
}
