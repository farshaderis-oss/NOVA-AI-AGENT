package com.example.novaaiagent.feature.providers

import com.example.novaaiagent.ui.components.NovaAgentCard
import com.example.novaaiagent.ui.components.NovaAgentWindow
import com.example.novaaiagent.ui.components.NovaAgentField as OutlinedTextField
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import com.example.novaaiagent.ui.components.NovaGlassButton as Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import com.example.novaaiagent.ui.components.NovaGlassIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import com.example.novaaiagent.ui.components.NovaGlassOutlinedButton as OutlinedButton
import com.example.novaaiagent.ui.components.NovaGlassScaffold as Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.novaaiagent.core.ai.ProviderAuthKind
import com.example.novaaiagent.core.ai.OpenRouterModelCatalog
import com.example.novaaiagent.core.ai.OpenRouterModelFilter
import com.example.novaaiagent.core.ai.ProviderCatalog
import com.example.novaaiagent.core.ai.ProviderCatalogEntry
import com.example.novaaiagent.core.ai.ProviderConnectionStatus
import com.example.novaaiagent.data.NovaStateHolder
import com.example.novaaiagent.domain.model.AppLanguage
import com.example.novaaiagent.ui.theme.NovaGreen

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProvidersScreen(
    stateHolder: NovaStateHolder,
    language: AppLanguage,
    onOpenLocalModels: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val isFa = language == AppLanguage.FA
    val settings by stateHolder.settings.collectAsStateWithLifecycle()
    val connectionMessage by stateHolder.connectionMessage.collectAsStateWithLifecycle()
    val providerConnectionStatuses by stateHolder.providerConnectionStatuses.collectAsStateWithLifecycle()
    val providerConfigs by stateHolder.providerConfigs.collectAsStateWithLifecycle()
    val providerModels by stateHolder.providerModels.collectAsStateWithLifecycle()
    val modelFetchInProgress by stateHolder.modelFetchInProgress.collectAsStateWithLifecycle()
    val disabledAgentProviders by stateHolder.disabledAgentProviders.collectAsStateWithLifecycle()
    val disabledOpenRouterModels by stateHolder.disabledOpenRouterModels.collectAsStateWithLifecycle()
    val openRouterProfiles by stateHolder.openRouterModelProfiles.collectAsStateWithLifecycle()
    val backupSlots by stateHolder.openRouterBackupSlots.collectAsStateWithLifecycle()

    var selectedEntry by remember { mutableStateOf<ProviderCatalogEntry?>(null) }
    var showAddCustom by remember { mutableStateOf(false) }
    var providerQuery by remember { mutableStateOf("") }
    val filteredProviders = ProviderCatalog.entries.filter { entry ->
        providerQuery.isBlank() || entry.displayName.contains(providerQuery.trim(), ignoreCase = true) ||
            entry.id.contains(providerQuery.trim(), ignoreCase = true)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = androidx.compose.ui.graphics.Color.Transparent,
                    scrolledContainerColor = androidx.compose.ui.graphics.Color.Transparent
                ),
                title = {
                    Text(
                        text = if (isFa) "ارائه‌دهندگان (Providers)" else "Providers",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .clickable { showAddCustom = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (isFa) "افزودن سفارشی" else "Add custom",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            item {
                com.example.novaaiagent.ui.components.NovaPageIntro(
                    title = if (isFa) "مدل و سرویس هوش مصنوعی" else "AI models and services",
                    description = if (isFa) "ارائه‌دهنده فعال را انتخاب و اتصال‌ها را مدیریت کن." else "Choose an active provider and manage connections."
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = providerQuery,
                    onValueChange = { providerQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text(if (isFa) "جستجوی سرویس یا ارائه‌دهنده…" else "Search providers…") }
                )
                Spacer(Modifier.height(10.dp))
                NovaAgentCard(Modifier.fillMaxWidth()) {
                    Column {
                        if (filteredProviders.isEmpty()) {
                            Text(
                                text = if (isFa) "ارائه‌دهنده‌ای با این نام پیدا نشد." else "No matching provider found.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                        filteredProviders.forEachIndexed { idx, entry ->
                            val isCurrent = settings.aiProvider == entry.id ||
                                (settings.aiProvider == "local_openai" && entry.id == "ollama")
                            val hasKey = stateHolder.hasProviderKey(entry.id)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (entry.authKind == ProviderAuthKind.ON_DEVICE) {
                                            onOpenLocalModels()
                                        } else {
                                            selectedEntry = entry
                                        }
                                    }
                                    .padding(horizontal = 18.dp, vertical = 16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.displayName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Normal
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = when {
                                            entry.id == "openrouter" && entry.id in disabledAgentProviders -> if (isFa) "غیرفعال" else "Disabled"
                                            isCurrent -> if (isFa) "فعلی" else "Current"
                                            hasKey -> if (isFa) "کلید ذخیره شده" else "Key saved"
                                            else -> if (isFa) "تنظیم" else "Set up"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (isCurrent && !(entry.id == "openrouter" && entry.id in disabledAgentProviders)) NovaGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            if (idx < filteredProviders.lastIndex) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                    thickness = 0.8.dp
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    selectedEntry?.let { entry ->
        val isOpenRouter = entry.id == "openrouter"
        val providerEnabled = entry.id !in disabledAgentProviders
        var apiKeyInput by remember(entry.id) { mutableStateOf(stateHolder.getProviderKey(entry.id).orEmpty()) }
        var baseUrlInput by remember(entry.id) {
            val saved = providerConfigs[entry.id]?.baseUrl ?: entry.defaultBaseUrl
            mutableStateOf(saved)
        }
        var modelInput by remember(entry.id) {
            val saved = providerConfigs[entry.id]?.modelId
                ?: if (settings.aiProvider == entry.id) settings.selectedModel else if (isOpenRouter) settings.openRouterModel else entry.defaultModel
            mutableStateOf(saved)
        }
        var showFeedback by remember(entry.id) { mutableStateOf(false) }
        var modelSearch by remember(entry.id) { mutableStateOf("") }
        var showModelCatalog by remember(entry.id) { mutableStateOf(false) }
        var modelFilter by remember(entry.id) { mutableStateOf(OpenRouterModelFilter.FREE) }
        var showBackups by remember(entry.id) { mutableStateOf(false) }
        var backupSlot by remember(entry.id) { mutableStateOf(1) }
        var backupInput by remember(entry.id) { mutableStateOf("") }
        val openRouterRouteAllowed = modelInput.trim() !in disabledOpenRouterModels &&
            (modelInput.trim() != "openrouter/free" || disabledOpenRouterModels.none { it != "openrouter/free" })

        val liveStatus = providerConnectionStatuses[entry.id] ?: ProviderConnectionStatus.NOT_TESTED
        val liveStatusLabel = when (liveStatus) {
            ProviderConnectionStatus.NOT_TESTED -> if (isFa) "اتصال بررسی نشده" else "Not tested"
            ProviderConnectionStatus.NOT_CONFIGURED -> if (isFa) "کلید یا تنظیمات ثبت نشده" else "Not configured"
            ProviderConnectionStatus.CONNECTING -> if (isFa) "در حال اتصال…" else "Connecting…"
            ProviderConnectionStatus.CONNECTED -> if (isFa) "اتصال واقعی موفق" else "Connected"
            ProviderConnectionStatus.AUTHENTICATION_FAILED -> if (isFa) "خطای احراز هویت" else "Authentication failed"
            ProviderConnectionStatus.RATE_LIMITED -> if (isFa) "محدودیت درخواست" else "Rate limited"
            ProviderConnectionStatus.NETWORK_UNAVAILABLE -> if (isFa) "شبکه در دسترس نیست" else "Network unavailable"
            ProviderConnectionStatus.SERVER_UNAVAILABLE -> if (isFa) "سرور در دسترس نیست" else "Server unavailable"
            ProviderConnectionStatus.CONFIGURATION_ERROR -> if (isFa) "خطای تنظیمات" else "Configuration error"
            ProviderConnectionStatus.UNKNOWN_ERROR -> if (isFa) "خطای نامشخص" else "Unknown error"
        }

        NovaAgentWindow(onDismissRequest = { selectedEntry = null },
            title = { Text(entry.displayName, fontWeight = FontWeight.SemiBold) },
            closeLabel = if (isFa) "بستن" else "Close",
            footer = {
                Text(
                    text = if (isOpenRouter && !providerEnabled) { if (isFa) "سرویس غیرفعال است" else "Provider disabled" } else liveStatusLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (liveStatus == ProviderConnectionStatus.CONNECTED) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            showFeedback = true
                            if (isOpenRouter) {
                                stateHolder.fetchProviderModels(entry.id, baseUrlInput.trim(), apiKeyInput.trim())
                            } else if (stateHolder.configureAndSelectProvider(
                                providerId = entry.id,
                                baseUrl = baseUrlInput.trim(),
                                modelId = modelInput.trim().ifEmpty { entry.defaultModel },
                                apiKey = apiKeyInput.trim()
                            )) {
                                stateHolder.testApiConnection()
                            }
                        },
                        enabled = !isOpenRouter || (providerEnabled && modelFetchInProgress == null),
                        modifier = Modifier.weight(1f).heightIn(min = 56.dp)
                    ) {
                        ProviderActionLabel(if (isFa) "تست اتصال" else "Test")
                    }
                    Button(
                        onClick = {
                            showFeedback = true
                            if (stateHolder.configureAndSelectProvider(
                                providerId = entry.id,
                                baseUrl = baseUrlInput.trim(),
                                modelId = modelInput.trim().ifEmpty { entry.defaultModel },
                                apiKey = apiKeyInput.trim()
                            )) selectedEntry = null
                        },
                        enabled = !isOpenRouter || (providerEnabled && openRouterRouteAllowed && modelInput.isNotBlank() && modelFetchInProgress == null),
                        modifier = Modifier.weight(1f).heightIn(min = 56.dp)
                    ) {
                        ProviderActionLabel(if (isFa) "ذخیره و فعال‌سازی" else "Save & Use")
                    }
                }
            }) {
                Text(
                    text = if (isFa) entry.noteFa else entry.noteEn,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (isOpenRouter) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (providerEnabled) { if (isFa) "OpenRouter فعال" else "OpenRouter enabled" } else { if (isFa) "OpenRouter غیرفعال" else "OpenRouter disabled" }, modifier = Modifier.weight(1f))
                        Switch(checked = providerEnabled, onCheckedChange = { stateHolder.setAgentProviderEnabled(entry.id, it) })
                    }
                }
                OutlinedTextField(
                    value = baseUrlInput,
                    onValueChange = { baseUrlInput = it },
                    label = { Text(if (isFa) "آدرس Base URL" else "Base URL") },
                    singleLine = false, technical = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = modelInput,
                    onValueChange = { modelInput = it },
                    label = { Text(if (isFa) "نام مدل (Model ID)" else "Model ID") },
                    singleLine = false, technical = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = { apiKeyInput = it },
                    label = {
                        Text(
                            if (entry.authKind == ProviderAuthKind.LOCAL_OPTIONAL_KEY) {
                                if (isFa) "کلید API (اختیاری برای سرور محلی)" else "API Key (optional for local)"
                            } else {
                                if (isFa) "کلید API (ذخیره رمزنگاری‌شده)" else "API Key (encrypted)"
                            }
                        )
                    },
                    visualTransformation = PasswordVisualTransformation(), technical = true,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (isOpenRouter) {
                    TextButton(onClick = { showBackups = !showBackups; backupInput = "" }) {
                        Text(if (isFa) "کلیدهای جایگزین مجاز (${backupSlots.size}/3)" else "Authorized backup keys (${backupSlots.size}/3)")
                    }
                    if (showBackups) {
                        Text(if (isFa) "فقط کلیدهای مجاز خود را ثبت کنید. استفاده خودکار فقط برای مسیر رایگان و خطای اختصاصی کلید است؛ سهمیه حساب دور زده نمی‌شود." else "Add only keys you are authorized to use. Automatic standby is limited to free routes and key-specific failures; account limits are respected.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        (1..3).forEach { slot ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text((if (isFa) "کلید $slot" else "Key $slot") + if (slot in backupSlots) (if (isFa) " · ذخیره شده" else " · Saved") else "", modifier = Modifier.weight(1f))
                                TextButton(onClick = { backupSlot = slot; backupInput = "" }) { Text(if (isFa) "ویرایش" else "Edit") }
                                if (slot in backupSlots) TextButton(onClick = { showFeedback = true; stateHolder.removeOpenRouterBackupKey(slot) }) { Text(if (isFa) "حذف" else "Remove") }
                            }
                        }
                        OutlinedTextField(value = backupInput, onValueChange = { backupInput = it }, singleLine = true,
                            visualTransformation = PasswordVisualTransformation(), technical = true, modifier = Modifier.fillMaxWidth(),
                            label = { Text(if (isFa) "کلید جایگزین $backupSlot" else "Backup key $backupSlot") })
                        OutlinedButton(onClick = { showFeedback = true; if (stateHolder.saveOpenRouterBackupKey(backupSlot, backupInput)) backupInput = "" }, enabled = backupInput.isNotBlank()) {
                            Text(if (isFa) "ذخیره امن کلید جایگزین" else "Securely save backup key")
                        }
                    }
                }
                if (isOpenRouter && !OpenRouterModelCatalog.isFree(modelInput.trim())) {
                    Text(if (isFa) "مدل انتخابی ممکن است هزینه داشته باشد." else "The selected model may incur usage charges.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                if (isOpenRouter && !openRouterRouteAllowed) {
                    Text(if (isFa) "مسیر انتخابی غیرفعال یا محدود است؛ مدل مجاز دیگری انتخاب کنید." else "Selected route is disabled or restricted. Choose an allowed model.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                if (connectionMessage.isNotBlank() && (showFeedback || settings.aiProvider == entry.id)) {
                    Text(
                        text = connectionMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                OutlinedButton(
                    onClick = {
                        showFeedback = true
                        showModelCatalog = true
                        stateHolder.fetchProviderModels(entry.id, baseUrlInput.trim(), apiKeyInput.trim())
                    },
                    enabled = modelFetchInProgress == null && (!isOpenRouter || providerEnabled),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (modelFetchInProgress == entry.id) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(when { entry.id == "local_mediapipe" -> if (isFa) "نمایش مدل‌های شناخته‌شده" else "Show known models"; isFa -> "کشف زنده مدل‌های سرویس" ; else -> "Discover live provider models" })
                }
                providerModels[entry.id]?.let { models ->
                    TextButton(onClick = { showModelCatalog = !showModelCatalog }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (showModelCatalog) {
                            if (isFa) "جمع کردن فهرست مدل‌ها (${models.size})" else "Hide models (${models.size})"
                        } else {
                            if (isFa) "نمایش مدل‌ها (${models.size})" else "Show models (${models.size})"
                        })
                    }
                    if (showModelCatalog) {
                        OutlinedTextField(
                            value = modelSearch,
                            onValueChange = { modelSearch = it },
                            label = { Text(if (isFa) "جست‌وجو در مدل‌ها (${models.size})" else "Search models (${models.size})") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (isOpenRouter) {
                            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(selected = modelFilter == OpenRouterModelFilter.FREE, onClick = { modelFilter = OpenRouterModelFilter.FREE }, label = { Text(if (isFa) "رایگان" else "Free") })
                                FilterChip(selected = modelFilter == OpenRouterModelFilter.POTENTIALLY_PAID, onClick = { modelFilter = OpenRouterModelFilter.POTENTIALLY_PAID }, label = { Text(if (isFa) "احتمال هزینه" else "May cost") })
                                FilterChip(selected = modelFilter == OpenRouterModelFilter.ALL, onClick = { modelFilter = OpenRouterModelFilter.ALL }, label = { Text(if (isFa) "همه" else "All") })
                            }
                            val matching = remember(models, modelSearch, modelFilter) { OpenRouterModelCatalog.filter(models, modelSearch, modelFilter) }
                            Text(if (isFa) "${matching.size} مدل" else "${matching.size} models", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 240.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                items(matching, key = { it }) { model ->
                                    val enabled = model !in disabledOpenRouterModels
                                    val routeAllowed = enabled && (model != "openrouter/free" || disabledOpenRouterModels.none { it != "openrouter/free" })
                                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f).clickable(enabled = providerEnabled && routeAllowed) { modelInput = model }.padding(vertical = 6.dp)) {
                                            Text(if (model == modelInput) "✓  $model" else model, style = MaterialTheme.typography.bodyMedium, color = if (model == modelInput) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface)
                                            Text(when {
                                                !enabled -> if (isFa) "غیرفعال" else "Disabled"
                                                !routeAllowed -> if (isFa) "محدود با توجه به مدل‌های مستثنا" else "Restricted by exclusions"
                                                !providerEnabled -> if (isFa) "سرویس غیرفعال" else "Provider disabled"
                                                OpenRouterModelCatalog.isFree(model) -> if (isFa) "رایگان • مجاز" else "Free • Allowed"
                                                else -> if (isFa) "احتمال هزینه • مجاز" else "May cost • Allowed"
                                            }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            openRouterProfiles[model]?.let { profile ->
                                                val tier = when (profile.tier) {
                                                    com.example.novaaiagent.core.ai.AdaptiveTier.LIGHT -> if (isFa) "سبک" else "Light"
                                                    com.example.novaaiagent.core.ai.AdaptiveTier.BALANCED -> if (isFa) "متوسط" else "Balanced"
                                                    com.example.novaaiagent.core.ai.AdaptiveTier.ADVANCED -> if (isFa) "پیشرفته" else "Advanced"
                                                    else -> if (isFa) "رده نامشخص" else "Unclassified"
                                                }
                                                Text("$tier · ${profile.contextLength} " + (if (isFa) "توکن زمینه" else "context tokens") + if ("image" in profile.inputModalities) (if (isFa) " · تصویر" else " · Image") else "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        Switch(checked = enabled, onCheckedChange = { stateHolder.setOpenRouterModelEnabled(model, it) })
                                    }
                                }
                                if (matching.isEmpty()) item { Text(if (isFa) "مدلی با این فیلتر پیدا نشد." else "No matching models.", style = MaterialTheme.typography.bodySmall) }
                            }
                        } else {
                        val matchingModels = models.filter { it.contains(modelSearch.trim(), ignoreCase = true) }.take(50)
                        Column(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            matchingModels.forEach { model ->
                                TextButton(
                                    onClick = { modelInput = model },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = if (model == modelInput) "✓  $model" else model,
                                        color = if (model == modelInput) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            if (matchingModels.isEmpty()) {
                                Text(
                                    text = if (isFa) "مدلی با این عبارت پیدا نشد." else "No models match this search.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        }
                    }
                }

        }
    }

    if (showAddCustom) {
        var customUrl by remember { mutableStateOf("http://127.0.0.1:8080/v1") }
        var customModel by remember { mutableStateOf("gpt-4o-mini") }
        var customKey by remember { mutableStateOf("") }
        var showCustomFeedback by remember { mutableStateOf(false) }
        var customModelSearch by remember { mutableStateOf("") }
        var showCustomCatalog by remember { mutableStateOf(false) }

        NovaAgentWindow(onDismissRequest = { showAddCustom = false },
            title = { Text(if (isFa) "افزودن ارائه‌دهنده سفارشی" else "Add Custom Provider", fontWeight = FontWeight.SemiBold) },
            closeLabel = if (isFa) "بستن" else "Close",
            footer = {
                FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { showAddCustom = false }) {
                        Text(if (isFa) "انصراف" else "Cancel")
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = {
                        showCustomFeedback = true
                        if (stateHolder.configureAndSelectProvider(
                            providerId = "custom",
                            baseUrl = customUrl.trim(),
                            modelId = customModel.trim().ifEmpty { "default" },
                            apiKey = customKey.trim()
                        )) showAddCustom = false
                    }) {
                        ProviderActionLabel(if (isFa) "ذخیره و فعال‌سازی" else "Save & Use")
                    }
                }
            }) {
                OutlinedTextField(
                    value = customUrl,
                    onValueChange = { customUrl = it },
                    label = { Text("OpenAI-compatible Base URL") },
                    singleLine = false, technical = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = customModel,
                    onValueChange = { customModel = it },
                    label = { Text("Model ID") },
                    singleLine = false, technical = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = customKey,
                    onValueChange = { customKey = it },
                    label = { Text(if (isFa) "کلید API (اختیاری)" else "API Key (optional)") },
                    visualTransformation = PasswordVisualTransformation(), technical = true,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (showCustomFeedback && connectionMessage.isNotBlank()) {
                    Text(connectionMessage, style = MaterialTheme.typography.bodySmall)
                }
                OutlinedButton(
                    onClick = {
                        showCustomFeedback = true
                        showCustomCatalog = true
                        stateHolder.fetchProviderModels("custom", customUrl.trim(), customKey.trim())
                    },
                    enabled = modelFetchInProgress != "custom",
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (modelFetchInProgress == "custom") {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (isFa) "دریافت مدل‌های سرور سفارشی" else "Fetch custom server models")
                }
                providerModels["custom"]?.let { models ->
                    TextButton(onClick = { showCustomCatalog = !showCustomCatalog }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (showCustomCatalog) {
                            if (isFa) "جمع کردن فهرست مدل‌ها (${models.size})" else "Hide models (${models.size})"
                        } else {
                            if (isFa) "نمایش مدل‌ها (${models.size})" else "Show models (${models.size})"
                        })
                    }
                    if (showCustomCatalog) {
                        OutlinedTextField(
                            value = customModelSearch,
                            onValueChange = { customModelSearch = it },
                            label = { Text(if (isFa) "جست‌وجو در مدل‌ها (${models.size})" else "Search models (${models.size})") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        val matchingModels = models.filter { it.contains(customModelSearch.trim(), ignoreCase = true) }.take(50)
                        Column(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            matchingModels.forEach { model ->
                                TextButton(onClick = { customModel = model }, modifier = Modifier.fillMaxWidth()) {
                                    Text(if (model == customModel) "✓  $model" else model, color = if (model == customModel) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface)
                                }
                            }
                            if (matchingModels.isEmpty()) {
                                Text(
                                    text = if (isFa) "مدلی با این عبارت پیدا نشد." else "No models match this search.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

        }
    }
}


@Composable
private fun ProviderActionLabel(label: String) {
    Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
}
