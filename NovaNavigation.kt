package com.example.novaaiagent.ui.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.novaaiagent.data.NovaStateHolder
import com.example.novaaiagent.feature.agent.AgentWorkspaceScreen
import com.example.novaaiagent.feature.chat.ChatScreen
import com.example.novaaiagent.feature.chat.NovaWebViewScreen
import com.example.novaaiagent.feature.chat.NovaConnectionsScreen
import com.example.novaaiagent.feature.history.HistoryScreen
import com.example.novaaiagent.feature.localmodels.LocalModelsScreen
import com.example.novaaiagent.feature.memory.MemoryScreen
import com.example.novaaiagent.feature.providers.ProvidersScreen
import com.example.novaaiagent.feature.settings.SettingsScreen
import com.example.novaaiagent.feature.tools.ToolsScreen
import com.example.novaaiagent.feature.voice.LiveVoiceScreen

private fun NavHostController.navigateSingleTop(route: String) {
    navigate(route) {
        launchSingleTop = true
    }
}

private fun NavHostController.safePopBack() {
    if (previousBackStackEntry != null) {
        popBackStack()
    } else if (currentDestination?.route != NovaRoutes.CHAT) {
        navigate(NovaRoutes.CHAT) {
            launchSingleTop = true
        }
    }
}

@Composable
fun NovaNavHost(stateHolder: NovaStateHolder) {
    val navController = rememberNavController()
    val settings by stateHolder.settings.collectAsStateWithLifecycle()
    var browserStartUrl by rememberSaveable { mutableStateOf<String?>(null) }

    NavHost(
        navController = navController,
        startDestination = NovaRoutes.CHAT,
        modifier = Modifier.fillMaxSize(),
        // Move the existing page and reveal the next one rather than replacing it instantly.
        // WebView follows the physical right-swipe gesture: it enters from the left.
        enterTransition = {
            val direction = if (targetState.destination.route == NovaRoutes.WEB_VIEW) -1 else 1
            slideInHorizontally(tween(320, easing = FastOutSlowInEasing)) { direction * it / 3 } +
                fadeIn(tween(280, easing = FastOutSlowInEasing))
        },
        exitTransition = {
            val direction = if (targetState.destination.route == NovaRoutes.WEB_VIEW) 1 else -1
            slideOutHorizontally(tween(300, easing = FastOutSlowInEasing)) { direction * it / 5 } +
                fadeOut(tween(230, easing = FastOutSlowInEasing))
        },
        popEnterTransition = {
            val direction = if (initialState.destination.route == NovaRoutes.WEB_VIEW) 1 else -1
            slideInHorizontally(tween(320, easing = FastOutSlowInEasing)) { direction * it / 5 } +
                fadeIn(tween(280, easing = FastOutSlowInEasing))
        },
        popExitTransition = {
            val direction = if (initialState.destination.route == NovaRoutes.WEB_VIEW) -1 else 1
            slideOutHorizontally(tween(300, easing = FastOutSlowInEasing)) { direction * it / 3 } +
                fadeOut(tween(230, easing = FastOutSlowInEasing))
        }
    ) {
        composable(NovaRoutes.CHAT) {
            ChatScreen(
                stateHolder = stateHolder,
                settings = settings,
                onOpenAgent = { prompt ->
                    if (prompt.isNotBlank()) {
                        stateHolder.startAgentTask(prompt)
                    }
                    navController.navigateSingleTop(NovaRoutes.AGENT_WORKSPACE)
                },
                onOpenVoice = { navController.navigateSingleTop(NovaRoutes.LIVE_VOICE) },
                onOpenLocalModels = { navController.navigateSingleTop(NovaRoutes.LOCAL_MODELS) },
                onOpenProviders = { navController.navigateSingleTop(NovaRoutes.PROVIDERS) },
                onOpenTools = { navController.navigateSingleTop(NovaRoutes.TOOLS) },
                onOpenMemory = { navController.navigateSingleTop(NovaRoutes.MEMORY) },
                onOpenHistory = { navController.navigateSingleTop(NovaRoutes.HISTORY) },
                onOpenSettings = { navController.navigateSingleTop(NovaRoutes.SETTINGS) },
                onOpenWebView = { browserStartUrl = null; navController.navigateSingleTop(NovaRoutes.WEB_VIEW) },
                onOpenReportWeb = { url -> browserStartUrl = url; navController.navigateSingleTop(NovaRoutes.WEB_VIEW) },
                onOpenConnections = { navController.navigateSingleTop(NovaRoutes.CONNECTIONS) }
            )
        }
        composable(NovaRoutes.WEB_VIEW) {
            NovaWebViewScreen(language = settings.language, onBack = { navController.safePopBack() }, initialUrl = browserStartUrl)
        }
        composable(NovaRoutes.CONNECTIONS) {
            NovaConnectionsScreen(
                language = settings.language,
                onBack = { navController.safePopBack() },
                onOpenWeb = { browserStartUrl = null; navController.navigateSingleTop(NovaRoutes.WEB_VIEW) },
                onOpenProviders = { navController.navigateSingleTop(NovaRoutes.PROVIDERS) }
            )
        }
        composable(NovaRoutes.AGENT_WORKSPACE) {
            AgentWorkspaceScreen(
                stateHolder = stateHolder,
                language = settings.language,
                onBack = { navController.safePopBack() }
            )
        }
        composable(NovaRoutes.LIVE_VOICE) {
            LiveVoiceScreen(
                stateHolder = stateHolder,
                language = settings.language,
                onBack = { navController.safePopBack() }
            )
        }
        composable(NovaRoutes.LOCAL_MODELS) {
            LocalModelsScreen(
                stateHolder = stateHolder,
                language = settings.language,
                onBack = { navController.safePopBack() }
            )
        }
        composable(NovaRoutes.PROVIDERS) {
            ProvidersScreen(
                stateHolder = stateHolder,
                language = settings.language,
                onOpenLocalModels = { navController.navigateSingleTop(NovaRoutes.LOCAL_MODELS) },
                onBack = { navController.safePopBack() }
            )
        }
        composable(NovaRoutes.TOOLS) {
            ToolsScreen(
                stateHolder = stateHolder,
                language = settings.language,
                onBack = { navController.safePopBack() }
            )
        }
        composable(NovaRoutes.MEMORY) {
            MemoryScreen(
                stateHolder = stateHolder,
                language = settings.language,
                onBack = { navController.safePopBack() }
            )
        }
        composable(NovaRoutes.HISTORY) {
            HistoryScreen(
                stateHolder = stateHolder,
                language = settings.language,
                onBack = { navController.safePopBack() }
            )
        }
        composable(NovaRoutes.SETTINGS) {
            SettingsScreen(
                stateHolder = stateHolder,
                settings = settings,
                onOpenLocalModels = { navController.navigateSingleTop(NovaRoutes.LOCAL_MODELS) },
                onOpenProviders = { navController.navigateSingleTop(NovaRoutes.PROVIDERS) },
                onBack = { navController.safePopBack() }
            )
        }
    }
}
