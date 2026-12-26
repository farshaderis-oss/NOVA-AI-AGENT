package com.example.novaaiagent

import android.app.Application
import com.example.novaaiagent.agent.ToolRegistry
import com.example.novaaiagent.core.ai.GeminiApiProvider
import com.example.novaaiagent.core.ai.ProviderRegistry
import com.example.novaaiagent.core.security.SecureStorageManager
import com.example.novaaiagent.data.local.NovaDatabase
import com.example.novaaiagent.data.preferences.PreferencesStore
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
    lateinit var providerRegistry: ProviderRegistry
        private set
    lateinit var toolRegistry: ToolRegistry
        private set

    override fun onCreate() {
        super.onCreate()
        database = NovaDatabase.getInstance(this)
        secureStorage = SecureStorageManager(this)
        preferencesStore = PreferencesStore(this)
        providerRegistry = ProviderRegistry(listOf(GeminiApiProvider()))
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
