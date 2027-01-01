package com.example.novaaiagent.feature.providers

import com.example.novaaiagent.ui.components.novaWaterPanel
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import com.example.novaaiagent.ui.components.NovaGlassIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import com.example.novaaiagent.ui.components.NovaGlassOutlinedButton as OutlinedButton
import androidx.compose.material3.OutlinedTextField
import com.example.novaaiagent.ui.components.NovaGlassScaffold as Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.novaaiagent.core.ai.ProviderAuthKind
import com.example.novaaiagent.core.ai.ProviderCatalog
import com.example.novaaiagent.core.ai.ProviderCatalogEntry
import com.example.novaaiagent.core.ai.ProviderConnectionStatus
import com.example.novaaiagent.data.NovaStateHolder
import com.example.novaaiagent.domain.model.AppLanguage
import com.example.novaaiagent.ui.theme.NovaGreen

@OptIn(ExperimentalMaterial3Api::class)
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
                    shape = RoundedCornerShape(20.dp),
                    placeholder = { Text(if (isFa) "جستجوی سرویس یا ارائه‌دهنده…" else "Search providers…") }
                )
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = androidx.compose.ui.graphics.Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface,
                    tonalElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth().novaWaterPanel(seed = 23)
                ) {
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
                                            isCurrent -> if (isFa) "فعلی" else "Current"
                                            hasKey -> if (isFa) "کلید ذخیره شده" else "Key saved"
                                            else -> if (isFa) "تنظیم" else "Set up"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (isCurrent) NovaGreen else MaterialTheme.colorScheme.onSurfaceVariant,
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
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var apiKeyInput by remember(entry.id) { mutableStateOf(stateHolder.getProviderKey(entry.id).orEmpty()) }
        var baseUrlInput by remember(entry.id) {
            val saved = providerConfigs[entry.id]?.baseUrl ?: entry.defaultBaseUrl
            mutableStateOf(saved)
        }
        var modelInput by remember(entry.id) {
            val saved = providerConfigs[entry.id]?.modelId
                ?: if (settings.aiProvider == entry.id) settings.selectedModel else entry.defaultModel
            mutableStateOf(saved)
        }
        var showFeedback by remember(entry.id) { mutableStateOf(false) }
        var modelSearch by remember(entry.id) { mutableStateOf("") }

        ModalBottomSheet(
            modifier = Modifier.novaWaterPanel(seed = 32, contrast = true),
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.12f),
            onDismissRequest = { selectedEntry = null },
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = entry.displayName,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isFa) entry.noteFa else entry.noteEn,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = baseUrlInput,
                    onValueChange = { baseUrlInput = it },
                    label = { Text(if (isFa) "آدرس Base URL" else "Base URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = modelInput,
                    onValueChange = { modelInput = it },
                    label = { Text(if (isFa) "نام مدل (Model ID)" else "Model ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        showFeedback = true
                        stateHolder.fetchProviderModels(entry.id, baseUrlInput.trim(), apiKeyInput.trim())
                    },
                    enabled = modelFetchInProgress != entry.id,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (modelFetchInProgress == entry.id) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(when { entry.id == "local_mediapipe" -> if (isFa) "نمایش مدل‌های شناخته‌شده" else "Show known models"; isFa -> "کشف زنده مدل‌های سرویس" ; else -> "Discover live provider models" })
                }
                providerModels[entry.id]?.let { models ->
                    OutlinedTextField(
                        value = modelSearch,
                        onValueChange = { modelSearch = it },
                        label = { Text(if (isFa) "جست‌وجو در مدل‌ها (${models.size})" else "Search models (${models.size})") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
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
                                    color = if (model == modelInput) NovaGreen else MaterialTheme.colorScheme.onSurface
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
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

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
                Text(
                    text = liveStatusLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (liveStatus == ProviderConnectionStatus.CONNECTED) NovaGreen else MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (connectionMessage.isNotBlank() && (showFeedback || settings.aiProvider == entry.id)) {
                    Text(
                        text = connectionMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            showFeedback = true
                            if (stateHolder.configureAndSelectProvider(
                                providerId = entry.id,
                                baseUrl = baseUrlInput.trim(),
                                modelId = modelInput.trim().ifEmpty { entry.defaultModel },
                                apiKey = apiKeyInput.trim()
                            )) {
                                stateHolder.testApiConnection()
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isFa) "تست اتصال" else "Test")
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
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isFa) "ذخیره و فعال‌سازی" else "Save & Use")
                    }
                }
            }
        }
    }

    if (showAddCustom) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var customUrl by remember { mutableStateOf("http://127.0.0.1:8080/v1") }
        var customModel by remember { mutableStateOf("gpt-4o-mini") }
        var customKey by remember { mutableStateOf("") }
        var showCustomFeedback by remember { mutableStateOf(false) }
        var customModelSearch by remember { mutableStateOf("") }

        ModalBottomSheet(
            modifier = Modifier.novaWaterPanel(seed = 32, contrast = true),
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.12f),
            onDismissRequest = { showAddCustom = false },
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isFa) "افزودن ارائه‌دهنده سفارشی" else "Add Custom Provider",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = customUrl,
                    onValueChange = { customUrl = it },
                    label = { Text("OpenAI-compatible Base URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = customModel,
                    onValueChange = { customModel = it },
                    label = { Text("Model ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        showCustomFeedback = true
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
                                Text(if (model == customModel) "✓  $model" else model)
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
                OutlinedTextField(
                    value = customKey,
                    onValueChange = { customKey = it },
                    label = { Text(if (isFa) "کلید API (اختیاری)" else "API Key (optional)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (showCustomFeedback && connectionMessage.isNotBlank()) {
                    Text(connectionMessage, style = MaterialTheme.typography.bodySmall)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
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
                        Text(if (isFa) "ذخیره و فعال‌سازی" else "Save & Use")
                    }
                }
            }
        }
    }
}
