package com.example.novaaiagent

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.novaaiagent.data.NovaStateHolder
import com.example.novaaiagent.domain.model.AppLanguage
import com.example.novaaiagent.ui.navigation.NovaNavHost
import com.example.novaaiagent.ui.theme.NovaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val novaApp = application as NovaApp
        setContent {
            val stateHolder: NovaStateHolder = viewModel(
                factory = NovaStateHolder.factory(
                    database = novaApp.database,
                    secureStorage = novaApp.secureStorage,
                    preferencesStore = novaApp.preferencesStore,
                    providerRegistry = novaApp.providerRegistry,
                    toolRegistry = novaApp.toolRegistry,
                    openRouterProvider = novaApp.openRouterProvider,
                    localInferenceEngine = novaApp.localInferenceEngine,
                    localModelDownloader = novaApp.localModelDownloader,
                    languageBridge = novaApp.languageBridge,
                    downloadCoordinator = novaApp.downloadCoordinator,
                    backgroundTaskScheduler = novaApp.backgroundTaskScheduler,
                    voiceEngine = novaApp.voiceEngine,
                    securityGuard = novaApp.securityGuard,
                    onLocalServerBaseUrlChanged = { novaApp.currentLocalServerBaseUrl = it },
                    onProviderBaseUrlChanged = { providerId, url -> novaApp.providerBaseUrls[providerId] = url }
                )
            )
            val settings by stateHolder.settings.collectAsStateWithLifecycle()
            val layoutDirection = if (settings.language == AppLanguage.FA) {
                LayoutDirection.Rtl
            } else {
                LayoutDirection.Ltr
            }
            NovaTheme(
                darkTheme = if (settings.followSystemTheme) isSystemInDarkTheme() else settings.isDarkTheme,
                appearanceStyle = settings.appearanceStyle
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                    NovaNavHost(stateHolder = stateHolder)
                }
            }
        }
    }
}
