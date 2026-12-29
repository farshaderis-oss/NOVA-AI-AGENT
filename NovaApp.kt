package com.example.novaaiagent

import android.app.Application
import java.util.concurrent.ConcurrentHashMap
import com.example.novaaiagent.agent.ToolRegistry
import com.example.novaaiagent.core.ai.GeminiApiProvider
import com.example.novaaiagent.core.ai.AnthropicApiProvider
import com.example.novaaiagent.core.ai.CatalogOpenAiCompatibleProvider
import com.example.novaaiagent.core.ai.ProviderCatalog
import com.example.novaaiagent.core.ai.LocalInferenceProvider
import com.example.novaaiagent.core.ai.OpenAiCompatibleProvider
import com.example.novaaiagent.core.ai.OpenRouterProvider
import com.example.novaaiagent.core.ai.ProviderRegistry
import com.example.novaaiagent.core.security.SecureStorageManager
import com.example.novaaiagent.data.local.NovaDatabase
import com.example.novaaiagent.data.preferences.PreferencesStore
import com.example.novaaiagent.platform.localai.LocalInferenceEngine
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
    lateinit var voiceEngine: VoiceEngine
        private set
    lateinit var openRouterProvider: OpenRouterProvider
        private set
    lateinit var providerRegistry: ProviderRegistry
        private set
    lateinit var toolRegistry: ToolRegistry
        private set

    val providerBaseUrls: MutableMap<String, String> = ConcurrentHashMap()

    @Volatile
    var currentLocalServerBaseUrl: String = "http://127.0.0.1:11434/v1"

    override fun onCreate() {
        super.onCreate()
        database = NovaDatabase.getInstance(this)
        secureStorage = SecureStorageManager(this)
        preferencesStore = PreferencesStore(this)
        localInferenceEngine = LocalInferenceEngine(this)
        voiceEngine = VoiceEngine(this)
        openRouterProvider = OpenRouterProvider()

        val localOpenAiProvider = OpenAiCompatibleProvider(
            baseUrlProvider = { providerBaseUrls["local_openai"] ?: currentLocalServerBaseUrl }
        )
        val localMediaPipeProvider = LocalInferenceProvider(localInferenceEngine) { command, fa ->
            val tool = when (command) {
                "باتری", "وضعیت باتری", "battery", "battery status" -> BatteryStatusTool(this)
                "دستگاه", "وضعیت دستگاه", "device info", "ram", "رم" -> DeviceInfoTool(this)
                else -> null
            }
            if (tool != null) {
                val result = tool.execute(com.example.novaaiagent.agent.ToolInput())
                if (fa) result.summaryFa else result.summaryEn
            } else if (command in setOf("شبکه", "وضعیت شبکه", "network", "network status")) {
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
                if (fa) "اتصال دستگاه: $type؛ اینترنت تأییدشده: $validated" else "Device connection: $type; validated internet: $validated"
            } else null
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
            ) + catalogProviders
        )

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
    }
}
