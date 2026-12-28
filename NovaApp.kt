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
        val localMediaPipeProvider = LocalInferenceProvider(localInferenceEngine)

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
                        providerBaseUrls[entry.id] ?: if (entry.id in localProviderIds) currentLocalServerBaseUrl else entry.defaultBaseUrl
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
