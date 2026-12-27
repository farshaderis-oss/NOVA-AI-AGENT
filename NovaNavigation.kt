package com.example.novaaiagent.ui.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.novaaiagent.data.NovaStateHolder
import com.example.novaaiagent.feature.agent.AgentWorkspaceScreen
import com.example.novaaiagent.feature.chat.ChatScreen
import com.example.novaaiagent.feature.history.HistoryScreen
import com.example.novaaiagent.feature.localmodels.LocalModelsScreen
import com.example.novaaiagent.feature.memory.MemoryScreen
import com.example.novaaiagent.feature.settings.SettingsScreen
import com.example.novaaiagent.feature.tools.ToolsScreen
import com.example.novaaiagent.feature.voice.LiveVoiceScreen

@Composable
fun NovaNavHost(stateHolder: NovaStateHolder) {
    val navController = rememberNavController()
    val settings by stateHolder.settings.collectAsStateWithLifecycle()

    NavHost(
        navController = navController,
        startDestination = NovaRoutes.CHAT,
        modifier = Modifier.fillMaxSize()
    ) {
        composable(NovaRoutes.CHAT) {
            ChatScreen(
                stateHolder = stateHolder,
                settings = settings,
                onOpenAgent = { prompt ->
                    stateHolder.startAgentTask(prompt)
                    navController.navigate(NovaRoutes.AGENT_WORKSPACE)
                },
                onOpenVoice = { navController.navigate(NovaRoutes.LIVE_VOICE) },
                onOpenLocalModels = { navController.navigate(NovaRoutes.LOCAL_MODELS) },
                onOpenTools = { navController.navigate(NovaRoutes.TOOLS) },
                onOpenMemory = { navController.navigate(NovaRoutes.MEMORY) },
                onOpenHistory = { navController.navigate(NovaRoutes.HISTORY) },
                onOpenSettings = { navController.navigate(NovaRoutes.SETTINGS) }
            )
        }
        composable(NovaRoutes.AGENT_WORKSPACE) {
            AgentWorkspaceScreen(
                stateHolder = stateHolder,
                language = settings.language,
                onBack = { navController.popBackStack() }
            )
        }
        composable(NovaRoutes.LIVE_VOICE) {
            LiveVoiceScreen(
                stateHolder = stateHolder,
                language = settings.language,
                onBack = { navController.popBackStack() }
            )
        }
        composable(NovaRoutes.LOCAL_MODELS) {
            LocalModelsScreen(
                stateHolder = stateHolder,
                language = settings.language,
                onBack = { navController.popBackStack() }
            )
        }
        composable(NovaRoutes.TOOLS) {
            ToolsScreen(
                stateHolder = stateHolder,
                language = settings.language,
                onBack = { navController.popBackStack() }
            )
        }
        composable(NovaRoutes.MEMORY) {
            MemoryScreen(
                stateHolder = stateHolder,
                language = settings.language,
                onBack = { navController.popBackStack() }
            )
        }
        composable(NovaRoutes.HISTORY) {
            HistoryScreen(
                stateHolder = stateHolder,
                language = settings.language,
                onBack = { navController.popBackStack() }
            )
        }
        composable(NovaRoutes.SETTINGS) {
            SettingsScreen(
                stateHolder = stateHolder,
                settings = settings,
                onOpenLocalModels = { navController.navigate(NovaRoutes.LOCAL_MODELS) },
                onBack = { navController.popBackStack() }
            )
        }
    }
}
