package com.example.novaaiagent.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.novaaiagent.domain.model.AgentRolePreset
import com.example.novaaiagent.domain.model.AppLanguage
import com.example.novaaiagent.domain.model.NovaAppearanceStyle
import com.example.novaaiagent.domain.model.NovaSettingsState
import com.example.novaaiagent.core.ai.LanguageBridgeMode
import com.example.novaaiagent.core.ai.ProcessingPowerMode
import com.example.novaaiagent.core.ai.ProcessingPowerPolicy
import org.json.JSONObject
import com.example.novaaiagent.agent.AgentPerformance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class ProviderConnectionConfig(val baseUrl: String, val modelId: String)

private val Context.novaDataStore by preferencesDataStore(name = "nova_preferences")

class PreferencesStore(context: Context) {

    private val dataStore = context.applicationContext.novaDataStore

    val providerConfigsFlow: Flow<Map<String, ProviderConnectionConfig>> = dataStore.data.map { prefs ->
        val json = runCatching { JSONObject(prefs[KEY_PROVIDER_CONFIGS] ?: "{}") }.getOrDefault(JSONObject())
        buildMap {
            val keys = json.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val item = json.optJSONObject(id) ?: continue
                put(id, ProviderConnectionConfig(
                    baseUrl = item.optString("baseUrl"),
                    modelId = item.optString("modelId")
                ))
            }
        }
    }

    suspend fun saveProviderConfig(providerId: String, config: ProviderConnectionConfig) {
        dataStore.edit { prefs ->
            val json = runCatching { JSONObject(prefs[KEY_PROVIDER_CONFIGS] ?: "{}") }.getOrDefault(JSONObject())
            json.put(providerId, JSONObject()
                .put("baseUrl", config.baseUrl)
                .put("modelId", config.modelId))
            prefs[KEY_PROVIDER_CONFIGS] = json.toString()
        }
    }

        val processingPowerModesFlow: Flow<Map<String, ProcessingPowerMode>> = dataStore.data.map { prefs ->
        val json = runCatching { JSONObject(prefs[KEY_PROCESSING_POWER] ?: "{}") }.getOrDefault(JSONObject())
        buildMap {
            val keys = json.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val raw = json.optString(key)
                runCatching { ProcessingPowerMode.valueOf(raw) }.getOrNull()?.let { put(key, it) }
            }
        }
    }

    suspend fun saveProcessingPowerMode(providerId: String, modelId: String, mode: ProcessingPowerMode) {
        dataStore.edit { prefs ->
            val json = runCatching { JSONObject(prefs[KEY_PROCESSING_POWER] ?: "{}") }.getOrDefault(JSONObject())
            json.put(ProcessingPowerPolicy.keyOf(providerId, modelId), mode.name)
            prefs[KEY_PROCESSING_POWER] = json.toString()
        }
    }

    val languageBridgeModesFlow: Flow<Map<String, LanguageBridgeMode>> = dataStore.data.map { prefs ->
        val json = runCatching { JSONObject(prefs[KEY_LANGUAGE_BRIDGE] ?: "{}") }.getOrDefault(JSONObject())
        buildMap {
            val keys = json.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                runCatching { LanguageBridgeMode.valueOf(json.optString(key)) }.getOrNull()?.let { put(key, it) }
            }
        }
    }

    suspend fun saveLanguageBridgeMode(modelName: String, mode: LanguageBridgeMode) {
        dataStore.edit { prefs ->
            val json = runCatching { JSONObject(prefs[KEY_LANGUAGE_BRIDGE] ?: "{}") }.getOrDefault(JSONObject())
            json.put(modelName, mode.name)
            prefs[KEY_LANGUAGE_BRIDGE] = json.toString()
        }
    }

    val settingsFlow: Flow<NovaSettingsState> = dataStore.data.map { prefs ->
        NovaSettingsState(
            isDarkTheme = prefs[KEY_DARK_THEME] ?: false,
            language = if (prefs[KEY_LANGUAGE] == AppLanguage.EN.code) AppLanguage.EN else AppLanguage.FA,
            aiProvider = prefs[KEY_PROVIDER] ?: "local_mediapipe",
            selectedModel = prefs[KEY_MODEL] ?: "gemma3-1b-it-mediapipe",
            apiConfigured = prefs[KEY_API_CONFIGURED] ?: false,
            openRouterModel = prefs[KEY_OPENROUTER_MODEL] ?: "openrouter/free",
            localServerPreset = prefs[KEY_LOCAL_PRESET] ?: "ollama",
            localServerBaseUrl = prefs[KEY_LOCAL_BASE_URL] ?: "http://127.0.0.1:11434/v1",
            localServerModel = prefs[KEY_LOCAL_MODEL] ?: "llama3.2",
            voiceAutoSpeak = prefs[KEY_VOICE_AUTO_SPEAK] ?: true,
            memoryEnabled = prefs[KEY_MEMORY_ENABLED] ?: true,
            notificationsEnabled = prefs[KEY_NOTIFICATIONS] ?: true,
            backgroundTasksEnabled = prefs[KEY_BACKGROUND] ?: true,
            automationRequireApproval = prefs[KEY_AUTOMATION_APPROVAL] ?: true,
            privacyRedactionEnabled = prefs[KEY_PRIVACY_REDACTION] ?: true,
            activeRole = AgentRolePreset.fromId(prefs[KEY_AGENT_ROLE]),
            followSystemTheme = prefs[KEY_SYSTEM_THEME] ?: false,
            openAgentOnStart = prefs[KEY_OPEN_AGENT_START] ?: false,
            appearanceStyle = NovaAppearanceStyle.fromId(prefs[KEY_APPEARANCE_STYLE])
        )
    }

    val enabledToolsFlow: Flow<Set<String>> = dataStore.data.map { prefs ->
        prefs[KEY_ENABLED_TOOLS] ?: setOf("sys", "web", "file", "mem")
    }

    suspend fun saveSettings(state: NovaSettingsState) {
        dataStore.edit { prefs ->
            prefs[KEY_DARK_THEME] = state.isDarkTheme
            prefs[KEY_SYSTEM_THEME] = state.followSystemTheme
            prefs[KEY_APPEARANCE_STYLE] = state.appearanceStyle.id
            prefs[KEY_OPEN_AGENT_START] = state.openAgentOnStart
            prefs[KEY_LANGUAGE] = state.language.code
            prefs[KEY_PROVIDER] = state.aiProvider
            prefs[KEY_MODEL] = state.selectedModel
            prefs[KEY_API_CONFIGURED] = state.apiConfigured
            prefs[KEY_OPENROUTER_MODEL] = state.openRouterModel
            prefs[KEY_LOCAL_PRESET] = state.localServerPreset
            prefs[KEY_LOCAL_BASE_URL] = state.localServerBaseUrl
            prefs[KEY_LOCAL_MODEL] = state.localServerModel
            prefs[KEY_VOICE_AUTO_SPEAK] = state.voiceAutoSpeak
            prefs[KEY_MEMORY_ENABLED] = state.memoryEnabled
            if (!state.memoryEnabled) prefs.remove(KEY_AGENT_PERFORMANCE)
            prefs[KEY_NOTIFICATIONS] = state.notificationsEnabled
            prefs[KEY_BACKGROUND] = state.backgroundTasksEnabled
            prefs[KEY_AUTOMATION_APPROVAL] = state.automationRequireApproval
            prefs[KEY_PRIVACY_REDACTION] = state.privacyRedactionEnabled
            prefs[KEY_AGENT_ROLE] = state.activeRole.id
        }
    }

    suspend fun saveEnabledTools(ids: Set<String>) {
        dataStore.edit { prefs ->
            prefs[KEY_ENABLED_TOOLS] = ids
            if ("mem" !in ids) prefs.remove(KEY_AGENT_PERFORMANCE)
        }
    }

    suspend fun clearAgentPerformance() {
        dataStore.edit { it.remove(KEY_AGENT_PERFORMANCE) }
    }

    suspend fun readAgentPerformance(): Map<String, List<Long>> =
        AgentPerformance.decode(dataStore.data.first()[KEY_AGENT_PERFORMANCE].orEmpty())

    suspend fun recordAgentPerformance(samples: List<Pair<String, Long>>) {
        if (samples.isEmpty()) return
        dataStore.edit { prefs ->
            // Recheck current settings inside the atomic update.
            if (prefs[KEY_MEMORY_ENABLED] == false || "mem" !in (prefs[KEY_ENABLED_TOOLS] ?: setOf("sys", "web", "file", "mem"))) return@edit
            val initial = AgentPerformance.decode(prefs[KEY_AGENT_PERFORMANCE].orEmpty())
            val updated = samples.fold(initial) { state, sample -> AgentPerformance.record(state, sample.first, sample.second) }
            prefs[KEY_AGENT_PERFORMANCE] = AgentPerformance.encode(updated)
        }
    }

    suspend fun replaceAgentProbeSamples(samples: Map<String, List<Long>>) {
        if (samples.isEmpty()) return
        dataStore.edit { prefs ->
            if (prefs[KEY_MEMORY_ENABLED] == false || "mem" !in (prefs[KEY_ENABLED_TOOLS] ?: setOf("sys", "web", "file", "mem"))) return@edit
            var state = AgentPerformance.decode(prefs[KEY_AGENT_PERFORMANCE].orEmpty())
            for ((key, values) in samples) {
                if (values.size != 3 || values.any { it != -1L && it != 0L }) continue
                state = values.fold(state - key) { current, value -> AgentPerformance.record(current, key, value) }
            }
            prefs[KEY_AGENT_PERFORMANCE] = AgentPerformance.encode(state)
        }
    }

    companion object {
        private val KEY_AGENT_PERFORMANCE = stringPreferencesKey("agent_performance_v1")
        private val KEY_PROVIDER_CONFIGS = stringPreferencesKey("provider_configs_json")
        private val KEY_LANGUAGE_BRIDGE = stringPreferencesKey("language_bridge_modes_json")
        private val KEY_PROCESSING_POWER = stringPreferencesKey("processing_power_json")
        private val KEY_DARK_THEME = booleanPreferencesKey("is_dark_theme")
        private val KEY_SYSTEM_THEME = booleanPreferencesKey("follow_system_theme")
        private val KEY_APPEARANCE_STYLE = stringPreferencesKey("appearance_style")
        private val KEY_OPEN_AGENT_START = booleanPreferencesKey("open_agent_on_start")
        private val KEY_LANGUAGE = stringPreferencesKey("language_code")
        private val KEY_PROVIDER = stringPreferencesKey("ai_provider")
        private val KEY_MODEL = stringPreferencesKey("selected_model")
        private val KEY_API_CONFIGURED = booleanPreferencesKey("api_configured")
        private val KEY_OPENROUTER_MODEL = stringPreferencesKey("openrouter_model")
        private val KEY_LOCAL_PRESET = stringPreferencesKey("local_server_preset")
        private val KEY_LOCAL_BASE_URL = stringPreferencesKey("local_server_base_url")
        private val KEY_LOCAL_MODEL = stringPreferencesKey("local_server_model")
        private val KEY_VOICE_AUTO_SPEAK = booleanPreferencesKey("voice_auto_speak")
        private val KEY_MEMORY_ENABLED = booleanPreferencesKey("memory_enabled")
        private val KEY_NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
        private val KEY_BACKGROUND = booleanPreferencesKey("background_tasks")
        private val KEY_AUTOMATION_APPROVAL = booleanPreferencesKey("automation_approval")
        private val KEY_PRIVACY_REDACTION = booleanPreferencesKey("privacy_redaction")
        private val KEY_ENABLED_TOOLS = stringSetPreferencesKey("enabled_tools")
        private val KEY_AGENT_ROLE = stringPreferencesKey("active_agent_role")
    }
}
