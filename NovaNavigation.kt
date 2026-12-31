package com.example.novaaiagent.ui.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import com.example.novaaiagent.feature.chat.NovaBrowserSession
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
    val settingsReady by stateHolder.settingsReady.collectAsStateWithLifecycle()
    var startupApplied by rememberSaveable { mutableStateOf(false) }
    var browserStartUrl by rememberSaveable { mutableStateOf<String?>(null) }
    val browserSession = remember { NovaBrowserSession() }
    fun openBrowser(url: String?, resume: Boolean = false) {
        if (!resume || browserStartUrl != url) browserSession.clear()
        browserStartUrl = url
        navController.navigateSingleTop(NovaRoutes.WEB_VIEW)
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(stateHolder, navController, lifecycle) {
        // Do not open a website after leaving the conversation or while the app is backgrounded.
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            stateHolder.websiteRequests.collect { url ->
                if (navController.currentDestination?.route in setOf(NovaRoutes.CHAT, NovaRoutes.AGENT_WORKSPACE)) {
                    openBrowser(url)
                }
            }
        }
    }

    LaunchedEffect(settingsReady) {
        if (settingsReady && !startupApplied) {
            startupApplied = true
            // Opening the workspace never starts an agent task.
            if (stateHolder.settings.value.openAgentOnStart && navController.currentDestination?.route == NovaRoutes.CHAT) {
                navController.navigateSingleTop(NovaRoutes.AGENT_WORKSPACE)
            }
        }
    }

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
                    if (prompt.isNotBlank()) {
                        stateHolder.startAgentTask(prompt)
                    }
                    navController.navigateSingleTop(NovaRoutes.AGENT_WORKSPACE)
                },
                onOpenVoice = { if (stateHolder.chatCapabilities().liveVoice) navController.navigateSingleTop(NovaRoutes.LIVE_VOICE) },
                onOpenLocalModels = { navController.navigateSingleTop(NovaRoutes.LOCAL_MODELS) },
                onOpenProviders = { navController.navigateSingleTop(NovaRoutes.PROVIDERS) },
                onOpenTools = { navController.navigateSingleTop(NovaRoutes.TOOLS) },
                onOpenMemory = { navController.navigateSingleTop(NovaRoutes.MEMORY) },
                onOpenHistory = { navController.navigateSingleTop(NovaRoutes.HISTORY) },
                onOpenSettings = { navController.navigateSingleTop(NovaRoutes.SETTINGS) },
                onOpenWebView = { openBrowser(null) },
                onOpenReportWeb = { url -> openBrowser(url, resume = true) },
                onOpenConnections = { navController.navigateSingleTop(NovaRoutes.CONNECTIONS) },
                onOpenCustomize = { navController.navigateSingleTop("settings/personal") },
                onOpenNotebook = { navController.navigateSingleTop("settings/notebook") }
            )
        }
        composable(
            NovaRoutes.WEB_VIEW,
            enterTransition = { fadeIn(tween(220)) + slideInVertically(tween(260)) { it / 6 } },
            popExitTransition = { fadeOut(tween(180)) + slideOutVertically(tween(220)) { it / 6 } }
        ) {
            key(browserStartUrl) {
                NovaWebViewScreen(language = settings.language, onBack = { navController.safePopBack() }, initialUrl = browserStartUrl, session = browserSession)
            }
        }
        composable(NovaRoutes.CONNECTIONS) {
            NovaConnectionsScreen(
                language = settings.language,
                onBack = { navController.safePopBack() },
                onOpenWeb = { openBrowser(null) },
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
        listOf(NovaRoutes.SETTINGS to null, "settings/personal" to "PERSONAL", "settings/notebook" to "NOTEBOOK").forEach { (route, initialPage) ->
          composable(route) {
            SettingsScreen(
                stateHolder = stateHolder,
                settings = settings,
                onOpenLocalModels = { navController.navigateSingleTop(NovaRoutes.LOCAL_MODELS) },
                onOpenProviders = { navController.navigateSingleTop(NovaRoutes.PROVIDERS) },
                onBack = { navController.safePopBack() },
                onOpenMemory = { navController.navigateSingleTop(NovaRoutes.MEMORY) },
                onOpenHistory = { navController.navigateSingleTop(NovaRoutes.HISTORY) },
                onOpenTools = { navController.navigateSingleTop(NovaRoutes.TOOLS) },
                onOpenBrowser = { openBrowser(null) },
                onOpenConnections = { navController.navigateSingleTop(NovaRoutes.CONNECTIONS) },
                onOpenVoice = { if (stateHolder.chatCapabilities().liveVoice) navController.navigateSingleTop(NovaRoutes.LIVE_VOICE) },
                onClearBrowserSession = { browserSession.clear(); browserStartUrl = null },
                initialPage = initialPage,
                createNotebookOnStart = initialPage == "NOTEBOOK"
            )
          }
        }
    }
}
