package com.example.novaaiagent.feature.settings

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.novaaiagent.BuildConfig
import com.example.novaaiagent.core.ai.LocalServerPreset
import com.example.novaaiagent.data.NovaStateHolder
import com.example.novaaiagent.domain.model.AppLanguage
import com.example.novaaiagent.domain.model.NovaSettingsState
import com.example.novaaiagent.domain.model.SettingsSection
import com.example.novaaiagent.platform.NovaPermissions
import com.example.novaaiagent.platform.media.ScreenCapturePolicy
import com.example.novaaiagent.ui.theme.NovaAmber
import com.example.novaaiagent.ui.theme.NovaTeal
import com.example.novaaiagent.worker.BackgroundTaskScheduler

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    stateHolder: NovaStateHolder,
    settings: NovaSettingsState,
    onOpenLocalModels: () -> Unit,
    onOpenProviders: () -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val isFa = settings.language == AppLanguage.FA
    var activeSection by remember { mutableStateOf<SettingsSection?>(null) }

    BackHandler {
        if (activeSection != null) {
            activeSection = null
        } else {
            onBack()
        }
    }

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
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { activeSection = section }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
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
            stateHolder = stateHolder,
            settings = settings,
            isFa = isFa,
            permissionsList = remember { NovaPermissions.getAllStatuses(context) },
            onOpenAppSettings = { NovaPermissions.openAppSettings(context) },
            onOpenLocalModels = {
                activeSection = null
                onOpenLocalModels()
            },
            onOpenProviders = {
                activeSection = null
                onOpenProviders()
            },
            onDismiss = { activeSection = null }
        )
    }
}

@Composable
private fun SettingsSectionDialog(
    section: SettingsSection,
    stateHolder: NovaStateHolder,
    settings: NovaSettingsState,
    isFa: Boolean,
    permissionsList: List<com.example.novaaiagent.platform.PermissionStatus>,
    onOpenAppSettings: () -> Unit,
    onOpenLocalModels: () -> Unit,
    onOpenProviders: () -> Unit = {},
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isFa) section.titleFa else section.titleEn) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (section) {
                    SettingsSection.AI_PROVIDER -> {
                        val options = listOf(
                            "openrouter" to (if (isFa) "OpenRouter (مدل‌های رایگان + Failover خودکار)" else "OpenRouter (Free Models + Auto-Failover)"),
                            "gemini" to (if (isFa) "Google Gemini (مستقیم)" else "Google Gemini (Direct API)"),
                            "local_openai" to (if (isFa) "سرور محلی / شبکه LAN (Ollama / LM Studio / FreeLLMAPI)" else "Local / LAN Server (OpenAI-Compatible)"),
                            "local_mediapipe" to (if (isFa) "اجرای کاملاً آفلاین روی گوشی (MediaPipe)" else "On-Device Offline (MediaPipe)")
                        )
                        options.forEach { (id, label) ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { stateHolder.updateProvider(id) }
                            ) {
                                RadioButton(
                                    selected = settings.aiProvider == id,
                                    onClick = { stateHolder.updateProvider(id) }
                                )
                                Text(label, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        TextButton(onClick = onOpenProviders) {
                            Text(if (isFa) "فهرست ۳۲ سرویس‌دهنده" else "Browse 32+ Providers")
                        }
                        TextButton(onClick = onOpenLocalModels) {
                            Text(if (isFa) "مدیریت مدل‌های آفلاین (.task / .bin)" else "Manage Offline Models (.task / .bin)")
                        }
                    }

                    SettingsSection.API_CONFIG -> {
                        val connectionStatus by stateHolder.connectionStatus.collectAsStateWithLifecycle()
                        val connectionMessage by stateHolder.connectionMessage.collectAsStateWithLifecycle()
                        var openRouterKeyInput by remember { mutableStateOf("") }
                        var geminiKeyInput by remember { mutableStateOf("") }
                        var localUrlInput by remember(settings.localServerBaseUrl) { mutableStateOf(settings.localServerBaseUrl) }
                        var localModelInput by remember(settings.localServerModel) { mutableStateOf(settings.localServerModel) }
                        var localKeyInput by remember { mutableStateOf("") }

                        Text(
                            text = if (isFa) {
                                "همه کلیدها با رمزنگاری AES-256-GCM در Android Keystore ذخیره می‌شوند و هرگز داخل کد یا APK قرار نمی‌گیرند."
                            } else {
                                "All keys are encrypted with AES-256-GCM in Android Keystore and never hardcoded in the APK."
                            },
                            style = MaterialTheme.typography.bodySmall
                        )

                        HorizontalDivider()
                        Text("OpenRouter (sk-or-v1-...)", style = MaterialTheme.typography.titleSmall)
                        OutlinedTextField(
                            value = openRouterKeyInput,
                            onValueChange = { openRouterKeyInput = it },
                            label = { Text(if (isFa) "کلید OpenRouter API" else "OpenRouter API Key") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                stateHolder.saveOpenRouterKey(openRouterKeyInput)
                                openRouterKeyInput = ""
                            }) {
                                Text(if (isFa) "ذخیره" else "Save")
                            }
                            TextButton(onClick = { stateHolder.clearOpenRouterKey() }) {
                                Text(if (isFa) "حذف" else "Clear")
                            }
                        }

                        HorizontalDivider()
                        Text("Google Gemini", style = MaterialTheme.typography.titleSmall)
                        OutlinedTextField(
                            value = geminiKeyInput,
                            onValueChange = { geminiKeyInput = it },
                            label = { Text(if (isFa) "کلید Gemini API" else "Gemini API Key") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                stateHolder.saveApiKey(geminiKeyInput)
                                geminiKeyInput = ""
                            }) {
                                Text(if (isFa) "ذخیره" else "Save")
                            }
                            TextButton(onClick = { stateHolder.clearApiKey() }) {
                                Text(if (isFa) "حذف" else "Clear")
                            }
                        }

                        HorizontalDivider()
                        Text(if (isFa) "سرور محلی / شبکه LAN" else "Local / LAN Server", style = MaterialTheme.typography.titleSmall)
                        LocalServerPreset.entries.forEach { preset ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { stateHolder.updateLocalServerPreset(preset) }
                            ) {
                                RadioButton(
                                    selected = settings.localServerPreset == preset.id,
                                    onClick = { stateHolder.updateLocalServerPreset(preset) }
                                )
                                Text(preset.label, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        OutlinedTextField(
                            value = localUrlInput,
                            onValueChange = { localUrlInput = it },
                            label = { Text("Base URL") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = localModelInput,
                            onValueChange = { localModelInput = it },
                            label = { Text(if (isFa) "نام مدل محلی" else "Local Model Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = localKeyInput,
                            onValueChange = { localKeyInput = it },
                            label = { Text(if (isFa) "کلید اختیاری سرور" else "Optional Server Key") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                stateHolder.updateLocalServerBaseUrl(localUrlInput)
                                stateHolder.updateLocalServerModel(localModelInput)
                                if (localKeyInput.isNotBlank()) {
                                    stateHolder.saveLocalServerKey(localKeyInput)
                                    localKeyInput = ""
                                }
                            }) {
                                Text(if (isFa) "ثبت سرور" else "Save Server")
                            }
                            TextButton(onClick = { stateHolder.testApiConnection() }) {
                                Text(if (isFa) "تست اتصال" else "Test")
                            }
                        }

                        Text(
                            text = (if (isFa) "وضعیت: ${connectionStatus.labelFa}" else "Status: ${connectionStatus.labelEn}") +
                                if (connectionMessage.isNotBlank()) "\n$connectionMessage" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    SettingsSection.MODEL_SELECTION -> {
                        val fallbackEntries by stateHolder.fallbackEntries.collectAsStateWithLifecycle()
                        val now = System.currentTimeMillis()
                        if (settings.aiProvider == "openrouter") {
                            Text(
                                text = if (isFa) {
                                    "صف Failover خودکار: در خطای 429/402/404/502/503/504 یا timeout، مدل بعدی بدون وقفه انتخاب می‌شود."
                                } else {
                                    "Auto-Failover Queue: rotates automatically on HTTP 429/402/404/502/503/504 or timeouts."
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { stateHolder.refreshOpenRouterFreeModels() }) {
                                    Text(if (isFa) "به‌روزرسانی رایگان‌ها" else "Refresh Free")
                                }
                                TextButton(onClick = { stateHolder.resetFallbackCooldowns() }) {
                                    Text(if (isFa) "ریست Cooldown" else "Reset Cooldown")
                                }
                            }
                            fallbackEntries.forEach { entry ->
                                val inCooldown = entry.cooldownUntilMillis > now
                                val remainSec = ((entry.cooldownUntilMillis - now) / 1000L).coerceAtLeast(0L)
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            RadioButton(
                                                selected = settings.openRouterModel == entry.id,
                                                onClick = { stateHolder.updateModel(entry.id) }
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(entry.label, style = MaterialTheme.typography.bodySmall)
                                                Text(
                                                    text = if (inCooldown) {
                                                        if (isFa) "خنک‌سازی: ${remainSec}s" else "Cooldown: ${remainSec}s"
                                                    } else {
                                                        entry.id
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (inCooldown) NovaAmber else NovaTeal
                                                )
                                            }
                                            Switch(
                                                checked = entry.enabled,
                                                onCheckedChange = { stateHolder.toggleFallbackEnabled(entry.id) }
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                            IconButton(onClick = { stateHolder.moveFallbackUp(entry.id) }) {
                                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up")
                                            }
                                            IconButton(onClick = { stateHolder.moveFallbackDown(entry.id) }) {
                                                Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down")
                                            }
                                        }
                                    }
                                }
                            }
                        } else if (settings.aiProvider == "gemini") {
                            listOf("gemini-2.5-flash", "gemini-2.5-pro").forEach { model ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { stateHolder.updateModel(model) }
                                ) {
                                    RadioButton(
                                        selected = settings.selectedModel == model,
                                        onClick = { stateHolder.updateModel(model) }
                                    )
                                    Text(model)
                                }
                            }
                        } else if (settings.aiProvider == "local_openai") {
                            listOf("llama3.2", "qwen2.5:3b", "gemma3:4b", "local-model").forEach { model ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { stateHolder.updateModel(model) }
                                ) {
                                    RadioButton(
                                        selected = settings.selectedModel == model,
                                        onClick = { stateHolder.updateModel(model) }
                                    )
                                    Text(model)
                                }
                            }
                        } else {
                            TextButton(onClick = onOpenLocalModels) {
                                Text(if (isFa) "بازکردن صفحه مدل‌های آفلاین" else "Open Offline Models Screen")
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
                        Text("Layout: Root-flat Unified v0.6.0")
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
