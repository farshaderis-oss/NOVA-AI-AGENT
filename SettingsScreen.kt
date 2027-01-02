package com.example.novaaiagent.feature.settings

import com.example.novaaiagent.ui.components.novaWaterPanel
import androidx.activity.compose.BackHandler
import android.content.Intent
import android.provider.Settings as AndroidSettings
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.novaaiagent.domain.model.AgentRolePreset
import android.net.Uri
import android.widget.Toast
import android.content.Context
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.rememberCoroutineScope
import com.example.novaaiagent.domain.model.MemoryScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.io.ByteArrayOutputStream
import com.example.novaaiagent.ui.components.NovaWaterAlertDialog as AlertDialog
import com.example.novaaiagent.ui.components.NovaGlassButton as Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import com.example.novaaiagent.ui.components.NovaGlassIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import com.example.novaaiagent.ui.components.NovaGlassScaffold as Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.novaaiagent.BuildConfig
import com.example.novaaiagent.core.ai.LocalServerPreset
import com.example.novaaiagent.data.NovaStateHolder
import com.example.novaaiagent.domain.model.AppLanguage
import com.example.novaaiagent.domain.model.NovaAppearanceStyle
import com.example.novaaiagent.domain.model.NovaSettingsState
import com.example.novaaiagent.domain.model.SettingsSection
import com.example.novaaiagent.platform.NovaPermissions
import com.example.novaaiagent.platform.notifications.NotificationCapturePolicy
import com.example.novaaiagent.platform.media.ScreenCapturePolicy
import com.example.novaaiagent.ui.theme.NovaAmber
import com.example.novaaiagent.ui.theme.NovaTeal
import com.example.novaaiagent.worker.BackgroundTaskScheduler


private enum class SettingsPage(val fa: String, val en: String) {
    ACCOUNT("مدیریت حساب", "Manage account"), USAGE("محدودیت‌های مصرف", "Usage limits"),
    STARTUP("بازشدن ایجنت هنگام شروع", "Open agent on start"), NOTIFICATIONS("اعلان‌ها", "Notifications"),
    PERSONAL("هوش شخصی", "Personal intelligence"), TASKS("تنظیمات وظایف", "Task settings"),
    THEME("پوسته ظاهری", "Theme"), VOICE("صدا", "Voice"), MEDIA("رسانه", "Media"),
    DEVICE("کنترل دستگاه", "Device controls"), NOTEBOOK("دفترچه NOVA", "NOVA Notebook"),
    BROWSER("مرورگر", "Browser"), TRANSFER("ورود و خروج حافظه", "Memory import & export"),
    CONTACTS("اطلاعات مخاطبین دستگاه", "Device contacts"), HISTORY("تاریخچه NOVA", "NOVA History"),
    SHARE("پیوندهای اشتراک‌گذاری", "Sharing links"), PRIVACY("مرکز حریم خصوصی", "Privacy center"),
    HELP("راهنما", "Help"), REPORT("گزارش مشکل", "Report a problem"),
    ABOUT("درباره NOVA", "About"), UPDATES("به‌روزرسانی‌ها", "Updates")
}

private fun pageIcon(page: SettingsPage): ImageVector = when (page) {
    SettingsPage.ACCOUNT, SettingsPage.CONTACTS -> Icons.Rounded.Person
    SettingsPage.USAGE, SettingsPage.ABOUT -> Icons.Rounded.Info
    SettingsPage.STARTUP, SettingsPage.PERSONAL -> Icons.Rounded.Psychology
    SettingsPage.NOTIFICATIONS -> Icons.Rounded.Notifications
    SettingsPage.TASKS, SettingsPage.DEVICE, SettingsPage.REPORT -> Icons.Rounded.Build
    SettingsPage.THEME, SettingsPage.PRIVACY -> Icons.Rounded.Settings
    SettingsPage.VOICE -> Icons.Rounded.Mic
    SettingsPage.MEDIA -> Icons.Rounded.Image
    SettingsPage.NOTEBOOK, SettingsPage.TRANSFER -> Icons.Rounded.Memory
    SettingsPage.BROWSER -> Icons.Rounded.Language
    SettingsPage.HISTORY -> Icons.Rounded.History
    SettingsPage.SHARE -> Icons.Rounded.Share
    SettingsPage.HELP -> Icons.Rounded.HelpOutline
    SettingsPage.UPDATES -> Icons.Rounded.Refresh
}

@Composable
private fun SettingsRow(title: String, icon: ImageVector? = null, value: String? = null, onClick: () -> Unit) {
    val direction = LocalLayoutDirection.current
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 17.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (icon != null) Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        if (value != null) Text(value, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.graphicsLayer { scaleX = if (direction == LayoutDirection.Rtl) -1f else 1f })
    }
}

@Composable
private fun SettingsToggle(title: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = change)
    }
}

@Composable
private fun SettingsGroup(title: String?, content: @Composable () -> Unit) {
    if (title != null) Text(title, style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 12.dp, bottom = 4.dp))
    Column(Modifier.fillMaxWidth().novaWaterPanel(seed = 26).padding(horizontal = 4.dp, vertical = 10.dp)) { content() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    stateHolder: NovaStateHolder,
    settings: NovaSettingsState,
    onOpenLocalModels: () -> Unit,
    onOpenProviders: () -> Unit = {},
    onBack: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenBrowser: () -> Unit,
    onOpenConnections: () -> Unit,
    onOpenVoice: () -> Unit,
    onClearBrowserSession: () -> Unit,
    initialPage: String? = null,
    createNotebookOnStart: Boolean = false
) {
    val context = LocalContext.current
    val isFa = settings.language == AppLanguage.FA
    fun tr(fa: String, en: String) = if (isFa) fa else en
    var pageName by rememberSaveable { mutableStateOf(initialPage?.takeIf { value -> SettingsPage.entries.any { it.name == value } }) }
    var sectionName by rememberSaveable { mutableStateOf<String?>(null) }
    val page = SettingsPage.entries.firstOrNull { it.name == pageName }
    val section = SettingsSection.entries.firstOrNull { it.name == sectionName }
    fun back() {
        when {
            section != null -> sectionName = null
            page != null && initialPage != null -> onBack()
            page != null -> pageName = null
            else -> onBack()
        }
    }
    BackHandler { back() }
    val groups = listOf(
        null to listOf(SettingsPage.ACCOUNT, SettingsPage.USAGE),
        tr("تنظیمات شخصی", "Preferences") to listOf(SettingsPage.STARTUP, SettingsPage.NOTIFICATIONS, SettingsPage.PERSONAL,
            SettingsPage.TASKS, SettingsPage.THEME, SettingsPage.VOICE, SettingsPage.MEDIA, SettingsPage.DEVICE, SettingsPage.NOTEBOOK, SettingsPage.BROWSER),
        tr("داده‌ها و حریم خصوصی", "Data & privacy") to listOf(SettingsPage.TRANSFER, SettingsPage.CONTACTS,
            SettingsPage.HISTORY, SettingsPage.SHARE, SettingsPage.PRIVACY),
        tr("پشتیبانی", "Support") to listOf(SettingsPage.HELP, SettingsPage.REPORT, SettingsPage.ABOUT, SettingsPage.UPDATES)
    )
    val rootScroll = rememberScrollState()
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = androidx.compose.ui.graphics.Color.Transparent,
                scrolledContainerColor = androidx.compose.ui.graphics.Color.Transparent),
            navigationIcon = { IconButton(onClick = { back() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr("بازگشت", "Back"))
            } },
            title = { Text(section?.let { tr(it.titleFa, it.titleEn) } ?: page?.let { tr(it.fa, it.en) } ?: tr("تنظیمات", "Settings")) }
        )
    }) { padding ->
        if (page == null) {
            Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rootScroll).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                groups.forEach { (title, pages) ->
                    SettingsGroup(title) {
                        pages.forEachIndexed { index, item ->
                            if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            if (item == SettingsPage.STARTUP) {
                                SettingsToggle(tr(item.fa, item.en), settings.openAgentOnStart, stateHolder::setOpenAgentOnStart)
                            } else {
                                val value = if (item == SettingsPage.THEME) {
                                    if (settings.appearanceStyle == NovaAppearanceStyle.CLASSIC_GLASS) tr("گلس سبک", "Classic Glass") else tr("آب زنده", "Living Water")
                                } else null
                                SettingsRow(tr(item.fa, item.en), pageIcon(item), value) { pageName = item.name }
                            }
                        }
                    }
                }
            }
        } else {
            androidx.compose.runtime.key(pageName, sectionName) {
                Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (section != null) {
                        SettingsSectionContent(section, stateHolder, settings, isFa,
                            NovaPermissions.getAllStatuses(context), { NovaPermissions.openAppSettings(context) },
                            onOpenLocalModels, onOpenProviders)
                    } else {
                        fun select(value: SettingsSection) { sectionName = value.name }
                        val connected by stateHolder.connectionStatus.collectAsStateWithLifecycle()
                        val tokens by stateHolder.totalTokensUsed.collectAsStateWithLifecycle()
                        when (page) {
                            SettingsPage.ACCOUNT -> SettingsGroup(null) {
                                SettingsRow(tr("ارائه‌دهندگان", "Providers"), onClick = onOpenProviders)
                                SettingsRow(tr("ارائه‌دهنده فعال", "Active provider"), value = settings.aiProvider) { select(SettingsSection.AI_PROVIDER) }
                                SettingsRow(tr("کلیدهای API و سرور", "API keys & server")) { select(SettingsSection.API_CONFIG) }
                                SettingsRow(tr("مدل و صف جایگزین", "Models & fallback"), value = settings.selectedModel) { select(SettingsSection.MODEL_SELECTION) }
                                Text(tr(connected.labelFa, connected.labelEn), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.primary)
                            }
                            SettingsPage.USAGE -> {
                                Text(tr("توکن‌های ثبت‌شده در نشست جاری: $tokens", "Recorded session tokens: $tokens"), style = MaterialTheme.typography.titleMedium)
                                Text(tr("سقف مصرف سرویس ابری وابسته به حساب ارائه‌دهنده است؛ نوا سهمیه نامعلوم را حدس نمی‌زند.", "Cloud quota depends on the provider account; NOVA does not estimate an unknown quota."))
                                SettingsGroup(null) {
                                    SettingsRow(tr("مدیریت سرویس و مدل", "Provider and model"), onClick = onOpenProviders)
                                    SettingsRow(tr("منابع و عیب‌یابی دستگاه", "Device resources")) { select(SettingsSection.DIAGNOSTICS) }
                                }
                            }
                            SettingsPage.STARTUP -> SettingsToggle(tr("بازشدن فضای ایجنت", "Open agent workspace"), settings.openAgentOnStart, stateHolder::setOpenAgentOnStart)
                            SettingsPage.NOTIFICATIONS -> {
                                SettingsToggle(tr("اعلان‌های نوا", "NOVA notifications"), settings.notificationsEnabled) { stateHolder.toggleNotificationsEnabled() }
                                SettingsRow(tr("خواندن اعلان‌ها و فهرست مجاز", "Notification access & allowlist")) { select(SettingsSection.NOTIFICATIONS) }
                                SettingsRow(tr("اعلان‌های اندروید", "Android notification settings")) { NovaPermissions.openAppSettings(context) }
                            }
                            SettingsPage.PERSONAL -> SettingsGroup(null) {
                                SettingsToggle(tr("حافظه شخصی", "Personal memory"), settings.memoryEnabled) { stateHolder.toggleMemoryEnabled() }
                                SettingsRow(tr("مدیریت حافظه", "Manage memory"), onClick = onOpenMemory)
                                SettingsRow(tr("مدل‌ها و مترجم آفلاین", "Offline models & translator"), onClick = onOpenLocalModels)
                                SettingsRow(tr("زبان و جهت صفحه", "Language & direction")) { select(SettingsSection.LANGUAGE) }
                                Text(tr("نقش ایجنت", "Agent role"), Modifier.padding(16.dp), style = MaterialTheme.typography.labelLarge)
                                AgentRolePreset.entries.forEach { role ->
                                    Row(Modifier.fillMaxWidth().clickable { stateHolder.setAgentRole(role) }.padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        RadioButton(selected = settings.activeRole == role, onClick = { stateHolder.setAgentRole(role) })
                                        Text(tr(role.labelFa, role.labelEn))
                                    }
                                }
                            }
                            SettingsPage.TASKS -> SettingsGroup(null) {
                                SettingsToggle(tr("وظایف پس‌زمینه", "Background tasks"), settings.backgroundTasksEnabled) { stateHolder.toggleBackgroundTasks() }
                                SettingsRow(tr("صف وظایف WorkManager", "WorkManager queue")) { select(SettingsSection.BACKGROUND_TASKS) }
                                SettingsRow(tr("تأیید عملیات حساس", "Sensitive operation approval")) { select(SettingsSection.AUTOMATION) }
                                SettingsRow(tr("مدیریت ابزارها", "Manage tools"), onClick = onOpenTools)
                            }
                            SettingsPage.THEME -> SettingsSectionContent(SettingsSection.THEME, stateHolder, settings, isFa, emptyList(), {}, onOpenLocalModels, onOpenProviders)
                            SettingsPage.VOICE -> {
                                SettingsSectionContent(SettingsSection.VOICE_SETTINGS, stateHolder, settings, isFa, emptyList(), {}, onOpenLocalModels, onOpenProviders)
                                val availability by stateHolder.voiceAvailability.collectAsStateWithLifecycle()
                                val caps = stateHolder.chatCapabilities(settings, availability = availability)
                                Text(tr("مکالمه زنده: ", "Live voice: ") + if (caps.liveVoice) tr("در دسترس", "Available") else tr("برای مدل فعلی در دسترس نیست", "Unavailable for this model"))
                                if (caps.liveVoice) SettingsRow(tr("بازکردن مکالمه زنده", "Open live voice"), onClick = onOpenVoice)
                                SettingsRow(tr("تنظیمات موتور گفتار دستگاه", "Device speech settings")) {
                                    runCatching { context.startActivity(Intent("com.android.settings.TTS_SETTINGS")) }
                                        .onFailure { Toast.makeText(context, tr("تنظیمات گفتار در این دستگاه در دسترس نیست", "Speech settings unavailable on this device"), Toast.LENGTH_SHORT).show() }
                                }
                            }
                            SettingsPage.MEDIA -> {
                                Text(tr("دسترسی رسانه و ابزارهای تصویری بر اساس مجوز و مدل فعال تعیین می‌شود.", "Media access depends on device permissions and the active model."))
                                SettingsRow(tr("مجوز دوربین و رسانه", "Camera & media permissions")) { select(SettingsSection.PERMISSIONS) }
                                SettingsRow(tr("مدیریت ابزارهای رسانه", "Manage media tools"), onClick = onOpenTools)
                                SettingsRow(tr("انتخاب موتور هوش مصنوعی", "Choose AI provider"), onClick = onOpenProviders)
                            }
                            SettingsPage.DEVICE -> SettingsGroup(null) {
                                SettingsRow(tr("مجوزهای دستگاه", "Device permissions")) { select(SettingsSection.PERMISSIONS) }
                                SettingsRow(tr("ابزارهای کنترل سیستم", "System tools"), onClick = onOpenTools)
                                SettingsRow(tr("اتصالات و شبکه", "Connections & network"), onClick = onOpenConnections)
                                SettingsRow(tr("باتری، حافظه و وضعیت دستگاه", "Battery, RAM and device status")) { select(SettingsSection.DIAGNOSTICS) }
                            }
                            SettingsPage.NOTEBOOK -> NovaNotebookPage(isFa, createNotebookOnStart)
                            SettingsPage.BROWSER -> {
                                SettingsRow(tr("مرورگر داخلی نوا", "NOVA browser"), onClick = onOpenBrowser)
                                SettingsRow(tr("بازکردن جستجو در مرورگر سیستم", "Open search in system browser")) { openSettingsLink(context, "https://www.google.com", isFa) }
                                var confirmClear by remember { mutableStateOf(false) }
                                SettingsRow(tr("پاک‌کردن نشست مرورگر داخلی", "Clear internal browser session")) { confirmClear = true }
                                if (confirmClear) AlertDialog(onDismissRequest = { confirmClear = false },
                                    title = { Text(tr("پاک‌کردن نشست؟", "Clear session?")) },
                                    text = { Text(tr("تاریخچه بازگشت نشست داخلی پاک می‌شود؛ کوکی‌ها و داده سایت‌ها تغییر نمی‌کنند.", "The saved internal navigation session is cleared; cookies and site data remain unchanged.")) },
                                    confirmButton = { TextButton(onClick = { onClearBrowserSession(); confirmClear = false }) { Text(tr("پاک‌کردن", "Clear")) } },
                                    dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(tr("انصراف", "Cancel")) } })
                                Text(tr("گواهی نامعتبر و نشانی ناامن همچنان مسدود می‌شوند.", "Existing browser security checks remain enforced."))
                            }
                            SettingsPage.TRANSFER -> MemoryTransferPage(stateHolder, isFa, onOpenMemory)
                            SettingsPage.CONTACTS -> NovaContactPage(isFa)
                            SettingsPage.HISTORY -> {
                                SettingsRow(tr("مشاهده تاریخچه", "View history"), onClick = onOpenHistory)
                                SettingsRow(tr("مدیریت داده‌ها", "Manage data")) { select(SettingsSection.DATA_MANAGEMENT) }
                            }
                            SettingsPage.SHARE -> NovaSharePage(stateHolder, isFa)
                            SettingsPage.PRIVACY -> SettingsGroup(null) {
                                SettingsRow(tr("محافظت داده‌های حساس", "Sensitive data protection")) { select(SettingsSection.PRIVACY) }
                                SettingsRow(tr("مجوزها", "Permissions")) { select(SettingsSection.PERMISSIONS) }
                                SettingsRow(tr("مدیریت داده‌ها", "Manage data")) { select(SettingsSection.DATA_MANAGEMENT) }
                            }
                            SettingsPage.HELP -> {
                                Text(tr("برای استفاده آفلاین ابتدا مدل سازگار را از کتابخانه فعال کن. ابزارهای حساس نیاز به تأیید دارند.", "For offline use, activate a compatible model in the library. Sensitive tools require approval."))
                                SettingsRow(tr("مدل‌های آفلاین و مترجم", "Offline models & translator"), onClick = onOpenLocalModels)
                                SettingsRow(tr("اتصال سرویس‌ها", "Connect providers"), onClick = onOpenProviders)
                                SettingsRow(tr("راهنمای مخزن رسمی", "Official repository guide")) { openSettingsLink(context, "https://github.com/farshaderis-oss/NOVA-AI-AGENT", isFa) }
                            }
                            SettingsPage.REPORT -> {
                                SettingsRow(tr("وضعیت واقعی دستگاه", "Device diagnostics")) { select(SettingsSection.DIAGNOSTICS) }
                                NovaReportPage(isFa)
                            }
                            SettingsPage.ABOUT -> SettingsSectionContent(SettingsSection.ABOUT, stateHolder, settings, isFa, emptyList(), {}, onOpenLocalModels, onOpenProviders)
                            SettingsPage.UPDATES -> {
                                Text(tr("نسخه نصب‌شده: ", "Installed version: ") + BuildConfig.VERSION_NAME)
                                SettingsRow(tr("نسخه‌های منتشرشده رسمی", "Official releases")) { openSettingsLink(context, "https://github.com/farshaderis-oss/NOVA-AI-AGENT/releases", isFa) }
                                SettingsRow(tr("مدیریت به‌روزرسانی مدل‌ها", "Manage model updates"), onClick = onOpenLocalModels)
                                Text(tr("نصب خودکار انجام نمی‌شود. نسخه رسمی باید با امضای معتبر همان برنامه تأیید شود.", "No silent installation. Official updates require a compatible verified signing identity."))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionContent(
    section: SettingsSection,
    stateHolder: NovaStateHolder,
    settings: NovaSettingsState,
    isFa: Boolean,
    permissionsList: List<com.example.novaaiagent.platform.PermissionStatus>,
    onOpenAppSettings: () -> Unit,
    onOpenLocalModels: () -> Unit,
    onOpenProviders: () -> Unit
) {
                when (section) {
                    SettingsSection.AI_PROVIDER -> {
                        val options = listOf(
                            "openrouter" to (if (isFa) "OpenRouter (مدل‌های رایگان + Failover خودکار)" else "OpenRouter (Free Models + Auto-Failover)"),
                            "gemini" to (if (isFa) "Google Gemini (مستقیم)" else "Google Gemini (Direct API)"),
                            "local_openai" to (if (isFa) "سرور محلی / شبکه LAN (Ollama / LM Studio / FreeLLMAPI)" else "Local / LAN Server (OpenAI-Compatible)"),
                            "local_mediapipe" to (if (isFa) "اجرای کاملاً آفلاین روی گوشی (MediaPipe)" else "On-Device Offline (MediaPipe)")
                        )
                        val disabledProviders by stateHolder.disabledAgentProviders.collectAsStateWithLifecycle()
                        val additionalProviders = stateHolder.registeredAgentProviders().filterNot { item -> options.any { it.first == item.first } }
                        (options + additionalProviders).forEach { (id, label) ->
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
                                Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Switch(checked = id !in disabledProviders, onCheckedChange = { enabled ->
                                    stateHolder.setAgentProviderEnabled(id, enabled)
                                    if (enabled && id == "local_mediapipe") stateHolder.ensureOfflineModel()
                                })
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        TextButton(onClick = onOpenProviders) {
                            Text(if (isFa) "فهرست ${com.example.novaaiagent.core.ai.ProviderCatalog.entries.size} سرویس‌دهنده" else "Browse ${com.example.novaaiagent.core.ai.ProviderCatalog.entries.size} Providers")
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
                            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Button(modifier = Modifier.fillMaxWidth(), onClick = { stateHolder.refreshOpenRouterFreeModels() }) {
                                    Text(if (isFa) "به‌روزرسانی رایگان‌ها" else "Refresh Free")
                                }
                                TextButton(modifier = Modifier.fillMaxWidth(), onClick = { stateHolder.resetFallbackCooldowns() }) {
                                    Text(if (isFa) "بازنشانی زمان انتظار" else "Reset Cooldown")
                                }
                            }
                            fallbackEntries.forEach { entry ->
                                val inCooldown = entry.cooldownUntilMillis > now
                                val remainSec = ((entry.cooldownUntilMillis - now) / 1000L).coerceAtLeast(0L)
                                Surface(
                                    color = androidx.compose.ui.graphics.Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().novaWaterPanel(seed = 23)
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
                        Text(if (isFa) "نوع پوسته" else "Surface style", style = MaterialTheme.typography.titleMedium)
                        NovaAppearanceStyle.entries.forEach { style ->
                            Row(Modifier.fillMaxWidth().clickable { stateHolder.setAppearanceStyle(style) }, verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(selected = settings.appearanceStyle == style, onClick = { stateHolder.setAppearanceStyle(style) })
                                Text(if (isFa) style.labelFa else style.labelEn)
                            }
                        }
                        HorizontalDivider(Modifier.padding(vertical = 8.dp))
                        Text(if (isFa) "حالت رنگ" else "Color mode", style = MaterialTheme.typography.titleMedium)
                        listOf("system", "light", "dark").forEach { mode ->
                            val current = if (settings.followSystemTheme) "system" else if (settings.isDarkTheme) "dark" else "light"
                            val title = when (mode) {
                                "system" -> if (isFa) "هماهنگ با سیستم" else "System"
                                "light" -> if (isFa) "روشن" else "Light"
                                else -> if (isFa) "تیره" else "Dark"
                            }
                            Row(Modifier.fillMaxWidth().clickable { stateHolder.setThemeMode(mode) }, verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(selected = current == mode, onClick = { stateHolder.setThemeMode(mode) })
                                Text(title)
                            }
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
                        var confirm by remember { mutableStateOf<String?>(null) }
                        TextButton(onClick = { confirm = "history" }) { Text(if (isFa) "پاک‌سازی کامل تاریخچه" else "Clear all history") }
                        TextButton(onClick = { confirm = "memory" }) { Text(if (isFa) "پاک‌سازی کامل حافظه" else "Clear all memory") }
                        confirm?.let { target ->
                            AlertDialog(onDismissRequest = { confirm = null },
                                title = { Text(if (isFa) "حذف دائمی؟" else "Delete permanently?") },
                                text = { Text(if (isFa) "این عملیات قابل بازگشت نیست." else "This action cannot be undone.") },
                                confirmButton = { TextButton(onClick = {
                                    if (target == "history") stateHolder.clearAllHistory() else stateHolder.clearAllMemories()
                                    confirm = null
                                }) { Text(if (isFa) "حذف" else "Delete") } },
                                dismissButton = { TextButton(onClick = { confirm = null }) { Text(if (isFa) "انصراف" else "Cancel") } })
                        }
                    }
                    SettingsSection.ABOUT -> {
                        Text("NOVA AI AGENT ANDROID")
                        Text("Package: ${BuildConfig.APPLICATION_ID}")
                        Text("Version: ${BuildConfig.VERSION_NAME}")
                        Text("Version code: ${BuildConfig.VERSION_CODE}")
                    }
                    SettingsSection.DIAGNOSTICS -> {
                        val ctx = LocalContext.current
                        val resources = remember { com.example.novaaiagent.platform.localai.ResourceGovernor(ctx).snapshot() }
                        NovaPermissions.getDeviceDiagnostics().forEach { (k, v) ->
                            Text("$k: $v", style = MaterialTheme.typography.bodyMedium)
                        }
                        HorizontalDivider()
                        Text(if (isFa) "وضعیت منابع دستگاه" else "Device resource status", style = MaterialTheme.typography.titleSmall)
                        Text(if (isFa) "RAM آزاد: ${resources.availableRamMb} MB از ${resources.totalRamMb} MB" else "Free RAM: ${resources.availableRamMb} MB of ${resources.totalRamMb} MB")
                        Text(if (isFa) "باتری: ${resources.batteryPercent}% | شارژ: ${if (resources.isCharging) "بله" else "خیر"}" else "Battery: ${resources.batteryPercent}% | Charging: ${resources.isCharging}")
                        Text(if (isFa) "وضعیت حرارتی: ${resources.thermalStatusLabel}" else "Thermal status: ${resources.thermalStatusLabel}")
                        Text(if (isFa) "بارگذاری مدل سنگین: ${if (resources.canLoadHeavyOfflineModel) "مجاز" else "فعلاً محدود"}" else "Heavy offline model loading: ${if (resources.canLoadHeavyOfflineModel) "Allowed" else "Deferred"}")
                    }
                    SettingsSection.BACKGROUND_TASKS -> {
                        val ctx = LocalContext.current
                        val scheduler = remember { BackgroundTaskScheduler(ctx) }
                        val statusText by remember(scheduler) { scheduler.observeNotificationTest() }
                            .collectAsStateWithLifecycle(initialValue = "…")
                        val failed by remember(scheduler) { scheduler.observeFailedReminders() }
                            .collectAsStateWithLifecycle(initialValue = 0)
                        Text(if (isFa) "وضعیت آزمایش اعلان: $statusText" else "Notification test: $statusText")
                        if (failed > 0) Text(if (isFa) "یادآورهای ارسال‌نشده در سوابق اخیر: $failed؛ تنظیمات اعلان را بررسی کنید." else "Recent unsent reminders: $failed. Check notification settings.")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = scheduler::enqueueNotificationTest) {
                                Text(if (isFa) "آزمایش اعلان" else "Test notification")
                            }
                            TextButton(onClick = scheduler::cancelAll) {
                                Text(if (isFa) "لغو آزمایش" else "Cancel test")
                            }
                        }
                    }
                    SettingsSection.NOTIFICATIONS -> {
                        val ctx = LocalContext.current
                        var captureEnabled by remember { mutableStateOf(NotificationCapturePolicy.isEnabled(ctx)) }
                        var allowlistText by remember { mutableStateOf(NotificationCapturePolicy.allowedPackages(ctx).joinToString(", ")) }
                        var hasAccess by remember { mutableStateOf(NotificationCapturePolicy.hasListenerAccess(ctx)) }
                        val lifecycleOwner = LocalLifecycleOwner.current
                        DisposableEffect(lifecycleOwner, ctx) {
                            val observer = LifecycleEventObserver { _, event ->
                                if (event == Lifecycle.Event.ON_RESUME) {
                                    hasAccess = NotificationCapturePolicy.hasListenerAccess(ctx)
                                    if (!hasAccess) {
                                        captureEnabled = false
                                        NotificationCapturePolicy.update(ctx, false, NotificationCapturePolicy.allowedPackages(ctx))
                                    }
                                }
                            }
                            lifecycleOwner.lifecycle.addObserver(observer)
                            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                        }
                        Text(if (isFa) "خواندن اعلان‌ها کاملاً اختیاری است. محتوای اعلان فقط در حافظه موقت همین دستگاه نگهداری می‌شود و به‌صورت خودکار برای هیچ سرویس ابری ارسال نمی‌شود." else "Notification reading is optional. Captured content stays in a short-lived on-device memory buffer and is never automatically sent to a cloud service.")
                        Text(if (isFa) "دسترسی سیستم: ${if (hasAccess) "فعال" else "نیازمند اجازه"}" else "System access: ${if (hasAccess) "Granted" else "Permission required"}", color = if (hasAccess) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                        Button(onClick = { ctx.startActivity(Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) {
                            Text(if (isFa) "بازکردن دسترسی خواندن اعلان‌ها" else "Open Notification Access Settings")
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(if (isFa) "فعال‌سازی خواندن اعلان‌ها" else "Enable notification capture", modifier = Modifier.weight(1f))
                            Switch(checked = captureEnabled, onCheckedChange = { enabled ->
                                captureEnabled = enabled
                                NotificationCapturePolicy.update(ctx, enabled, allowlistText.split(',').map { it.trim() }.filter { it.isNotBlank() }.toSet())
                            }, enabled = hasAccess)
                        }
                        OutlinedTextField(
                            value = allowlistText,
                            onValueChange = { allowlistText = it },
                            label = { Text(if (isFa) "فهرست مجاز شناسه بسته‌ها" else "Allowed package names") },
                            supportingText = { Text(if (isFa) "شناسه‌ها را با ویرگول جدا کن؛ فهرست خالی به معنی مسدود بودن همه اعلان‌هاست." else "Comma-separated package IDs. Empty list blocks all notifications.") },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 2, maxLines = 5
                        )
                        Button(onClick = {
                            NotificationCapturePolicy.update(ctx, captureEnabled && hasAccess, allowlistText.split(',').map { it.trim() }.filter { it.isNotBlank() }.toSet())
                        }) { Text(if (isFa) "ذخیره سیاست اعلان‌ها" else "Save notification policy") }
                        TextButton(onClick = {
                            NotificationCapturePolicy.update(ctx, false, emptySet())
                            captureEnabled = false
                            allowlistText = ""
                        }) { Text(if (isFa) "خاموش‌کردن و پاک‌کردن فهرست مجاز" else "Disable and clear allowlist") }
                    }
                    SettingsSection.PRIVACY -> {
                        var confirm by remember { mutableStateOf(false) }
                        SettingsToggle(if (isFa) "پوشاندن داده‌های حساس" else "Sensitive data redaction", settings.privacyRedactionEnabled) { enabled ->
                            if (enabled) stateHolder.togglePrivacyRedaction() else confirm = true
                        }
                        if (confirm) AlertDialog(onDismissRequest = { confirm = false },
                            title = { Text(if (isFa) "خاموش‌کردن محافظت؟" else "Disable redaction?") },
                            text = { Text(if (isFa) "اطلاعات حساس ممکن است به ارائه‌دهنده ارسال شود." else "Sensitive information could reach a provider.") },
                            confirmButton = { TextButton(onClick = { stateHolder.togglePrivacyRedaction(); confirm = false }) { Text(if (isFa) "تأیید" else "Confirm") } },
                            dismissButton = { TextButton(onClick = { confirm = false }) { Text(if (isFa) "انصراف" else "Cancel") } })
                        Text(if (isFa) ScreenCapturePolicy.explanationFa() else ScreenCapturePolicy.explanationEn())
                    }
                    SettingsSection.AUTOMATION -> {
                        var confirm by remember { mutableStateOf(false) }
                        SettingsToggle(if (isFa) "تأیید عملیات پرخطر" else "Require risky-operation approval", settings.automationRequireApproval) { enabled ->
                            if (enabled) stateHolder.toggleAutomationApproval() else confirm = true
                        }
                        if (confirm) AlertDialog(onDismissRequest = { confirm = false },
                            title = { Text(if (isFa) "تغییر سیاست تأیید؟" else "Change approval policy?") },
                            text = { Text(if (isFa) "این گزینه می‌تواند تأیید برخی عملیات را کاهش دهد." else "This could reduce confirmation for some operations.") },
                            confirmButton = { TextButton(onClick = { stateHolder.toggleAutomationApproval(); confirm = false }) { Text(if (isFa) "تأیید" else "Confirm") } },
                            dismissButton = { TextButton(onClick = { confirm = false }) { Text(if (isFa) "انصراف" else "Cancel") } })
                    }
                    SettingsSection.MEMORY -> SettingsToggle(if (isFa) "حافظه شخصی" else "Personal memory", settings.memoryEnabled) { stateHolder.toggleMemoryEnabled() }
                    else -> {
                        Text(if (isFa) section.subtitleFa else section.subtitleEn)
                    }
                }

}

private fun openSettingsLink(context: Context, url: String, isFa: Boolean) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        .onFailure { Toast.makeText(context, if (isFa) "مرورگر در دسترس نیست" else "No browser available", Toast.LENGTH_SHORT).show() }
}

private fun shareSettingsText(context: Context, value: String, isFa: Boolean) {
    runCatching {
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, value)
        }, if (isFa) "اشتراک‌گذاری" else "Share"))
    }.onFailure { Toast.makeText(context, if (isFa) "اشتراک‌گذاری ممکن نیست" else "Sharing unavailable", Toast.LENGTH_SHORT).show() }
}

private data class NotebookNote(val id: String, val title: String, val body: String)

@Composable
private fun NovaNotebookPage(isFa: Boolean, createImmediately: Boolean = false) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("nova_private_notebook", Context.MODE_PRIVATE) }
    var loadError by remember { mutableStateOf(false) }
    var notes by remember {
        mutableStateOf(runCatching {
            val a = JSONArray(prefs.getString("notes", "[]"))
            List(a.length()) { i -> a.getJSONObject(i).let { NotebookNote(it.getString("id"), it.getString("title"), it.getString("body")) } }
        }.getOrElse { loadError = true; emptyList() })
    }
    var query by rememberSaveable { mutableStateOf("") }
    var createPending by rememberSaveable { mutableStateOf(createImmediately) }
    var editing by remember { mutableStateOf<NotebookNote?>(null) }
    androidx.compose.runtime.LaunchedEffect(createPending) {
        if (createPending) {
            if (!loadError && notes.size < 100) editing = NotebookNote(UUID.randomUUID().toString(), "", "")
            createPending = false
        }
    }
    var deleting by remember { mutableStateOf<NotebookNote?>(null) }
    fun save(next: List<NotebookNote>) {
        if (loadError) return
        val data = JSONArray()
        next.forEach { data.put(JSONObject().put("id", it.id).put("title", it.title).put("body", it.body)) }
        prefs.edit().putString("notes", data.toString()).apply()
        notes = next
    }
    Text(if (isFa) "یادداشت‌ها فقط در فضای خصوصی برنامه ذخیره می‌شوند و حافظه خودکار ایجنت نیستند." else "Notes stay in app-private storage and are not agent memory.")
    if (loadError) {
        Text(if (isFa) "خواندن دفترچه ممکن نیست؛ داده قبلی دست‌نخورده باقی ماند." else "Could not read notebook; previous data was preserved.")
        return
    }
    OutlinedTextField(query, { query = it }, label = { Text(if (isFa) "جستجو" else "Search") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
    Button(onClick = { editing = NotebookNote(UUID.randomUUID().toString(), "", "") }, enabled = notes.size < 100) { Text(if (isFa) "یادداشت جدید" else "New note") }
    notes.filter { it.title.contains(query, true) || it.body.contains(query, true) }.forEach { note ->
        SettingsGroup(null) {
            SettingsRow(note.title) { editing = note }
            Text(note.body.take(240), Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            TextButton(onClick = { deleting = note }) { Text(if (isFa) "حذف" else "Delete") }
        }
    }
    editing?.let { note ->
        var title by remember(note.id) { mutableStateOf(note.title) }
        var body by remember(note.id) { mutableStateOf(note.body) }
        AlertDialog(onDismissRequest = { editing = null }, title = { Text(if (isFa) "یادداشت" else "Note") },
            text = { Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it.take(160) }, label = { Text(if (isFa) "عنوان" else "Title") })
                OutlinedTextField(body, { body = it.take(10000) }, label = { Text(if (isFa) "متن" else "Text") }, minLines = 4, maxLines = 8)
            } },
            confirmButton = { TextButton(enabled = title.isNotBlank() && body.isNotBlank(), onClick = {
                save(listOf(note.copy(title = title.trim(), body = body.trim())) + notes.filterNot { it.id == note.id })
                editing = null
            }) { Text(if (isFa) "ذخیره" else "Save") } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text(if (isFa) "انصراف" else "Cancel") } })
    }
    deleting?.let { note ->
        AlertDialog(onDismissRequest = { deleting = null }, title = { Text(if (isFa) "حذف یادداشت؟" else "Delete note?") },
            confirmButton = { TextButton(onClick = { save(notes.filterNot { it.id == note.id }); deleting = null }) { Text(if (isFa) "حذف" else "Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(if (isFa) "انصراف" else "Cancel") } })
    }
}

private const val MEMORY_BACKUP_MAX = 2 * 1024 * 1024
private fun parseMemoryBackup(raw: String): List<Triple<MemoryScope, String, String>> {
    val obj = JSONObject(raw)
    require(obj.getInt("version") == 1 && obj.getString("format") == "nova-memory")
    val a = obj.getJSONArray("entries")
    require(a.length() <= 500)
    return List(a.length()) { i ->
        val item = a.getJSONObject(i)
        val title = item.getString("title").trim()
        val content = item.getString("content").trim()
        require(title.isNotEmpty() && title.length <= 160 && content.isNotEmpty() && content.length <= 10000)
        Triple(MemoryScope.valueOf(item.getString("scope")), title, content)
    }.distinct()
}

@Composable
private fun MemoryTransferPage(stateHolder: NovaStateHolder, isFa: Boolean, onOpenMemory: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val memories by stateHolder.memories.collectAsStateWithLifecycle()
    var pending by remember { mutableStateOf<List<Triple<MemoryScope, String, String>>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    val exportFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            busy = true
            try {
                val snapshot = memories
                withContext(Dispatchers.IO) {
                    require(snapshot.size <= 500)
                    val a = JSONArray()
                    snapshot.forEach { m -> a.put(JSONObject().put("scope", m.scope.name).put("title", m.title).put("content", m.content)) }
                    val bytes = JSONObject().put("version", 1).put("format", "nova-memory").put("entries", a).toString().toByteArray(Charsets.UTF_8)
                    require(bytes.size <= MEMORY_BACKUP_MAX)
                    requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
                }
                status = if (isFa) "فایل پشتیبان ذخیره شد" else "Backup saved"
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { status = if (isFa) "ذخیره فایل ناموفق بود" else "Backup could not be saved" }
            finally { busy = false }
        }
    }
    val importFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            try {
                pending = withContext(Dispatchers.IO) {
                    val out = ByteArrayOutputStream()
                    requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                        val block = ByteArray(8192)
                        while (true) {
                            val n = input.read(block)
                            if (n < 0) break
                            require(out.size() + n <= MEMORY_BACKUP_MAX)
                            out.write(block, 0, n)
                        }
                    }
                    parseMemoryBackup(out.toString("UTF-8"))
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { status = if (isFa) "فایل حافظه معتبر نیست یا حجم آن زیاد است" else "Invalid or oversized memory backup" }
            finally { busy = false }
        }
    }
    Text(if (isFa) "پشتیبان JSON شامل متن حافظه شخصی است؛ آن را فقط در مکان امن ذخیره کن. کلیدهای API در فایل نیستند." else "The JSON backup contains personal memory text. Store it safely; API keys are excluded.")
    Text(if (isFa) "تعداد حافظه: ${memories.size}" else "Memory entries: ${memories.size}")
    Button(enabled = !busy, onClick = { exportFile.launch("nova-memory.json") }) { Text(if (isFa) "خروجی حافظه" else "Export memory") }
    Button(enabled = !busy, onClick = { importFile.launch(arrayOf("application/json", "text/plain")) }) { Text(if (isFa) "ورود فایل حافظه" else "Import memory file") }
    SettingsRow(if (isFa) "مدیریت حافظه" else "Manage memory", onClick = onOpenMemory)
    if (status.isNotBlank()) Text(status)
    pending?.let { entries ->
        AlertDialog(onDismissRequest = { pending = null }, title = { Text(if (isFa) "ورود ${entries.size} مورد؟" else "Import ${entries.size} entries?") },
            text = { Text(if (isFa) "موارد تکراری رد می‌شوند؛ هیچ داده موجود حذف یا بازنویسی نمی‌شود." else "Duplicates are skipped; existing data is not deleted or overwritten.") },
            confirmButton = { TextButton(onClick = {
                pending = null
                scope.launch {
                    busy = true
                    try {
                        val count = stateHolder.importMemoryBackup(entries)
                        status = if (isFa) "$count مورد وارد شد" else "$count entries imported"
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { status = if (isFa) "ورود حافظه ناموفق بود" else "Import failed" }
                    finally { busy = false }
                }
            }) { Text(if (isFa) "تأیید" else "Import") } },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(if (isFa) "انصراف" else "Cancel") } })
    }
}

@Composable
private fun NovaContactPage(isFa: Boolean) {
    val context = LocalContext.current
    var contact by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
        contact = if (uri == null) "" else runCatching {
            context.contentResolver.query(uri, arrayOf(ContactsContract.Contacts.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0).orEmpty() else ""
            }.orEmpty()
        }.getOrElse { if (isFa) "خواندن مخاطب ممکن نیست" else "Contact unavailable" }
    }
    Text(if (isFa) "فقط مخاطب انتخاب‌شده توسط خودت خوانده می‌شود؛ نوا به کل دفترچه تلفن دسترسی نمی‌گیرد و اطلاعات را ارسال نمی‌کند." else "Only a contact you explicitly select is read. No full address-book access or transmission.")
    Button(onClick = { runCatching { picker.launch(null) }.onFailure {
        contact = if (isFa) "انتخابگر مخاطبین موجود نیست" else "Contact picker unavailable"
    } }) { Text(if (isFa) "انتخاب مخاطب" else "Pick contact") }
    if (contact.isNotBlank()) {
        Text(contact, style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = { contact = "" }) { Text(if (isFa) "پاک کردن انتخاب" else "Clear selection") }
    }
}

@Composable
private fun NovaSharePage(stateHolder: NovaStateHolder, isFa: Boolean) {
    val context = LocalContext.current
    val messages by stateHolder.messages.collectAsStateWithLifecycle()
    var preview by remember { mutableStateOf<String?>(null) }
    Text(if (isFa) "اشتراک‌گذاری متن مکالمه با انتخاب خودت انجام می‌شود. بدون سرور میزبانی مجاز، پیوند عمومی ساخته نمی‌شود." else "Share conversation text with an explicit choice. Public links require an authorized hosting service.")
    val chat = messages.filterNot { it.id == "msg-welcome" }
    Button(enabled = chat.isNotEmpty(), onClick = {
        preview = chat.joinToString("\n\n") { (if (it.isUser) if (isFa) "شما" else "You" else "NOVA") + ": " + it.text }.take(50000)
    }) { Text(if (isFa) "پیش‌نمایش اشتراک مکالمه فعلی" else "Preview sharing current conversation") }
    preview?.let { value ->
        Text(value)
        Button(onClick = { shareSettingsText(context, value, isFa); preview = null }) { Text(if (isFa) "اشتراک‌گذاری متن" else "Share text") }
        TextButton(onClick = { preview = null }) { Text(if (isFa) "انصراف" else "Cancel") }
    }
}

@Composable
private fun NovaReportPage(isFa: Boolean) {
    val context = LocalContext.current
    val report = remember { "NOVA ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\nAndroid API ${android.os.Build.VERSION.SDK_INT}\nABI: ${android.os.Build.SUPPORTED_ABIS.joinToString()}" }
    Text(if (isFa) "این گزارش فقط اطلاعات نسخه و معماری دارد؛ کلید API و متن مکالمات در آن نیست." else "This report includes version and architecture only, not keys or conversations.")
    Text(report)
    Button(onClick = { shareSettingsText(context, report, isFa) }) { Text(if (isFa) "اشتراک‌گذاری گزارش" else "Share report") }
}
