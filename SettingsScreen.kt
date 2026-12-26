package com.example.novaaiagent.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.novaaiagent.BuildConfig
import com.example.novaaiagent.data.NovaStateHolder
import com.example.novaaiagent.domain.model.AppLanguage
import com.example.novaaiagent.domain.model.NovaSettingsState
import com.example.novaaiagent.domain.model.SettingsSection
import com.example.novaaiagent.platform.NovaPermissions
import com.example.novaaiagent.platform.media.ScreenCapturePolicy
import com.example.novaaiagent.worker.BackgroundTaskScheduler

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    stateHolder: NovaStateHolder,
    settings: NovaSettingsState,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val isFa = settings.language == AppLanguage.FA
    var activeSection by remember { mutableStateOf<SettingsSection?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text(if (isFa) "تنظیمات (۱۵ بخش)" else "Settings (15 Sections)") }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(SettingsSection.entries, key = { it.id }) { section ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { activeSection = section }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isFa) section.titleFa else section.titleEn,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (isFa) section.subtitleFa else section.subtitleEn,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        when (section) {
                            SettingsSection.THEME -> Switch(
                                checked = settings.isDarkTheme,
                                onCheckedChange = { stateHolder.toggleTheme() }
                            )
                            SettingsSection.PRIVACY -> Switch(
                                checked = settings.privacyRedactionEnabled,
                                onCheckedChange = { stateHolder.togglePrivacyRedaction() }
                            )
                            SettingsSection.MEMORY -> Switch(
                                checked = settings.memoryEnabled,
                                onCheckedChange = { stateHolder.toggleMemoryEnabled() }
                            )
                            SettingsSection.NOTIFICATIONS -> Switch(
                                checked = settings.notificationsEnabled,
                                onCheckedChange = { stateHolder.toggleNotificationsEnabled() }
                            )
                            SettingsSection.BACKGROUND_TASKS -> Switch(
                                checked = settings.backgroundTasksEnabled,
                                onCheckedChange = { stateHolder.toggleBackgroundTasks() }
                            )
                            SettingsSection.AUTOMATION -> Switch(
                                checked = settings.automationRequireApproval,
                                onCheckedChange = { stateHolder.toggleAutomationApproval() }
                            )
                            else -> Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                        }
                    }
                }
            }
        }
    }

    activeSection?.let { section ->
        SettingsSectionDialog(
            section = section,
            settings = settings,
            stateHolder = stateHolder,
            isFa = isFa,
            onOpenAppSettings = { NovaPermissions.openAppSettings(context) },
            permissionsList = NovaPermissions.getAllStatuses(context),
            onDismiss = { activeSection = null }
        )
    }
}

@Composable
private fun SettingsSectionDialog(
    section: SettingsSection,
    settings: NovaSettingsState,
    stateHolder: NovaStateHolder,
    isFa: Boolean,
    onOpenAppSettings: () -> Unit,
    permissionsList: List<com.example.novaaiagent.platform.PermissionStatus>,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isFa) section.titleFa else section.titleEn) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (section) {
                    SettingsSection.AI_PROVIDER -> {
                        listOf("Gemini (Proxy-Ready)", "Vertex AI Enterprise", "Local Simulation").forEach { provider ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { stateHolder.updateProvider(provider) }
                            ) {
                                RadioButton(selected = settings.aiProvider == provider, onClick = { stateHolder.updateProvider(provider) })
                                Text(provider)
                            }
                        }
                    }
                    SettingsSection.API_CONFIG -> {
                        val connectionStatus by stateHolder.connectionStatus.collectAsStateWithLifecycle()
                        val connectionMessage by stateHolder.connectionMessage.collectAsStateWithLifecycle()
                        var apiKeyInput by remember { mutableStateOf("") }
                        Text(
                            text = if (isFa) {
                                "کلید API با رمزنگاری AES-256-GCM در Android Keystore ذخیره می‌شود و هرگز داخل کد یا APK قرار نمی‌گیرد."
                            } else {
                                "Your API key is encrypted with AES-256-GCM inside Android Keystore and never embedded in the APK."
                            }
                        )
                        OutlinedTextField(
                            value = apiKeyInput,
                            onValueChange = { apiKeyInput = it },
                            label = { Text(if (isFa) "کلید Gemini API" else "Gemini API Key") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                stateHolder.saveApiKey(apiKeyInput)
                                apiKeyInput = ""
                            }) {
                                Text(if (isFa) "ذخیره امن" else "Save")
                            }
                            TextButton(onClick = { stateHolder.testApiConnection() }) {
                                Text(if (isFa) "تست اتصال" else "Test Connection")
                            }
                        }
                        if (settings.apiConfigured) {
                            TextButton(onClick = { stateHolder.clearApiKey() }) {
                                Text(if (isFa) "حذف کلید ذخیره‌شده" else "Clear Stored Key")
                            }
                        }
                        Text(
                            text = (if (isFa) "وضعیت: ${connectionStatus.labelFa}" else "Status: ${connectionStatus.labelEn}") +
                                if (connectionMessage.isNotBlank()) "\n$connectionMessage" else "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    SettingsSection.MODEL_SELECTION -> {
                        listOf("gemini-2.5-flash", "gemini-2.5-pro", "on-device-fallback").forEach { model ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { stateHolder.updateModel(model) }
                            ) {
                                RadioButton(selected = settings.selectedModel == model, onClick = { stateHolder.updateModel(model) })
                                Text(model)
                            }
                        }
                    }
                    SettingsSection.VOICE_SETTINGS -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (isFa) "پخش خودکار پاسخ صوتی (TTS)" else "Auto-speak replies (TTS)")
                            Switch(checked = settings.voiceAutoSpeak, onCheckedChange = { stateHolder.toggleVoiceAutoSpeak() })
                        }
                    }
                    SettingsSection.LANGUAGE -> {
                        AppLanguage.entries.forEach { lang ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { stateHolder.setLanguage(lang) }
                            ) {
                                RadioButton(selected = settings.language == lang, onClick = { stateHolder.setLanguage(lang) })
                                Text(if (isFa) lang.labelFa else lang.labelEn)
                            }
                        }
                    }
                    SettingsSection.THEME -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (isFa) "حالت تیره (Dark Mode)" else "Dark Mode")
                            Switch(checked = settings.isDarkTheme, onCheckedChange = { stateHolder.toggleTheme() })
                        }
                    }
                    SettingsSection.PERMISSIONS -> {
                        permissionsList.forEach { status ->
                            Text(
                                text = (if (isFa) status.labelFa else status.labelEn) + ": " +
                                    if (status.isGranted) (if (isFa) "مجاز" else "GRANTED") else (if (isFa) "نامشخص/ردشده" else "NOT GRANTED")
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        TextButton(onClick = onOpenAppSettings) {
                            Text(if (isFa) "بازکردن تنظیمات سیستم" else "Open Android Settings")
                        }
                    }
                    SettingsSection.DATA_MANAGEMENT -> {
                        TextButton(onClick = { stateHolder.clearAllHistory() }) {
                            Text(if (isFa) "پاک‌سازی کامل تاریخچه" else "Clear All History")
                        }
                        TextButton(onClick = { stateHolder.clearAllMemories() }) {
                            Text(if (isFa) "پاک‌سازی کامل حافظه" else "Clear All Memory")
                        }
                    }
                    SettingsSection.ABOUT -> {
                        Text("NOVA AI AGENT ANDROID")
                        Text("Package: ${BuildConfig.APPLICATION_ID}")
                        Text("Version: ${BuildConfig.VERSION_NAME}")
                        Text("Layout: Root-flat Stage 2 UI")
                    }
                    SettingsSection.DIAGNOSTICS -> {
                        NovaPermissions.getDeviceDiagnostics().forEach { (k, v) ->
                            Text("$k: $v", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    SettingsSection.BACKGROUND_TASKS -> {
                        val ctx = LocalContext.current
                        val scheduler = remember { BackgroundTaskScheduler(ctx) }
                        var statusText by remember { mutableStateOf(scheduler.getStatusSummary()) }
                        Text(if (isFa) "وضعیت صف WorkManager: $statusText" else "WorkManager status: $statusText")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                scheduler.enqueueSyncTask("NOVA Background Sync")
                                statusText = scheduler.getStatusSummary()
                            }) {
                                Text(if (isFa) "زمان‌بندی" else "Enqueue")
                            }
                            TextButton(onClick = {
                                scheduler.cancelAll()
                                statusText = scheduler.getStatusSummary()
                            }) {
                                Text(if (isFa) "لغو وظیفه" else "Cancel Work")
                            }
                        }
                    }
                    SettingsSection.PRIVACY -> {
                        Text(if (isFa) ScreenCapturePolicy.explanationFa() else ScreenCapturePolicy.explanationEn())
                    }
                    else -> {
                        Text(if (isFa) section.subtitleFa else section.subtitleEn)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isFa) "بستن" else "Close")
            }
        }
    )
}
