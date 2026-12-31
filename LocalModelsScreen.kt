package com.example.novaaiagent.feature.localmodels

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.UploadFile
import com.example.novaaiagent.ui.components.NovaGlassButton as Button
import androidx.compose.material3.AlertDialog
import com.example.novaaiagent.ui.components.NovaGlassDropdown as DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import com.example.novaaiagent.ui.components.NovaGlassIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import com.example.novaaiagent.ui.components.NovaGlassOutlinedButton as OutlinedButton
import androidx.compose.material3.RadioButton
import com.example.novaaiagent.core.ai.LanguageBridgeMode
import com.example.novaaiagent.core.ai.BridgePackStatus
import androidx.compose.material3.OutlinedTextField
import com.example.novaaiagent.ui.components.NovaGlassScaffold as Scaffold
import androidx.compose.material3.Surface
import com.example.novaaiagent.core.ai.BridgeProbePolicy
import com.example.novaaiagent.core.ai.BridgeProbeStatus
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import com.example.novaaiagent.platform.localai.GemmaTextPack
import com.example.novaaiagent.platform.localai.NovaDownloadFolder
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.novaaiagent.ui.components.novaLiquidGlass
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.novaaiagent.data.NovaStateHolder
import com.example.novaaiagent.platform.localai.DirectModelCatalog
import com.example.novaaiagent.platform.localai.DirectModelSpec
import com.example.novaaiagent.platform.localai.ModelDownloadStatus
import com.example.novaaiagent.platform.localai.ModelDownloadValidator
import com.example.novaaiagent.platform.localai.ModelBackupResult
import com.example.novaaiagent.platform.localai.LocalModelFile
import com.example.novaaiagent.data.local.LocalModelEntity
import com.example.novaaiagent.domain.model.AppLanguage
import com.example.novaaiagent.ui.theme.NovaGreen
import com.example.novaaiagent.ui.theme.NovaRed
import com.example.novaaiagent.ui.theme.NovaYellow

/** The OS grants access once; after grant the same initiating click resumes automatically. */
@Composable
private fun rememberNovaStorageAccess(stateHolder: NovaStateHolder, syncTranslation: Boolean = true, action: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val currentAction by rememberUpdatedState(action)
    var pending by rememberSaveable { mutableStateOf(false) }
    fun complete() {
        if (!pending) return
        pending = false
        if (NovaDownloadFolder.hasAccess(context)) stateHolder.prepareDefaultModelStorage(syncTranslation, currentAction)
        else stateHolder.reportDefaultStorageDenied()
    }
    val settingsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { complete() }
    val legacyLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { complete() }
    return {
        if (NovaDownloadFolder.hasAccess(context)) stateHolder.prepareDefaultModelStorage(syncTranslation, currentAction)
        else if (!pending) {
            pending = true
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                try {
                    settingsLauncher.launch(Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + context.packageName)))
                } catch (_: Exception) {
                    try { settingsLauncher.launch(Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
                    catch (_: Exception) { complete() }
                }
            } else legacyLauncher.launch(arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE,
                android.Manifest.permission.WRITE_EXTERNAL_STORAGE))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalModelsScreen(
    stateHolder: NovaStateHolder,
    language: AppLanguage,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val isFa = language == AppLanguage.FA
    val context = LocalContext.current
    fun openPage(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            .onFailure {
                android.widget.Toast.makeText(
                    context,
                    if (isFa) "باز کردن لینک ممکن نشد. مرورگر را بررسی کنید." else "Could not open link. Check your browser.",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
    }
    val status by stateHolder.localEngineStatus.collectAsStateWithLifecycle()
    val bridgeStatus by stateHolder.languageBridgeStatus.collectAsStateWithLifecycle()
    val bridgeErrorCode by stateHolder.languageBridgeErrorCode.collectAsStateWithLifecycle()
    val serviceError by stateHolder.downloadServiceError.collectAsStateWithLifecycle()
    val bridgeModes by stateHolder.languageBridgeModes.collectAsStateWithLifecycle()
    val bridgeCheckRunning by stateHolder.bridgeCheckRunning.collectAsStateWithLifecycle()
    val bridgeDownloadRunning by stateHolder.bridgeDownloadRunning.collectAsStateWithLifecycle()
    val bridgeLastCheck by stateHolder.bridgeLastCheck.collectAsStateWithLifecycle()
    val bridgeProbe by stateHolder.bridgeProbe.collectAsStateWithLifecycle()
    val poolModels by stateHolder.localModelCatalog.collectAsStateWithLifecycle()
    val scannedFiles by stateHolder.localModels.collectAsStateWithLifecycle()
    val ramKillNote by stateHolder.ramKillNotice.collectAsStateWithLifecycle()
    val sharedCandidates by stateHolder.sharedModelCandidates.collectAsStateWithLifecycle()
    val storageBusy by stateHolder.modelStorageBusy.collectAsStateWithLifecycle()
    val storageNote by stateHolder.modelStorageNotice.collectAsStateWithLifecycle()
    val backupFolder by stateHolder.modelBackupFolder.collectAsStateWithLifecycle()
    val backupResult by stateHolder.modelBackupResult.collectAsStateWithLifecycle()
    val modelRunning by stateHolder.modelDownloadRunning.collectAsStateWithLifecycle()
    val currentDownload by stateHolder.modelDownloadState.collectAsStateWithLifecycle()
    val advancedAvailable by GemmaTextPack.available.collectAsStateWithLifecycle()
    val translationMode by GemmaTextPack.selected.collectAsStateWithLifecycle()
    val defaultFolderAccess = rememberNovaStorageAccess(stateHolder) {}
    val bridgeWifi = rememberNovaStorageAccess(stateHolder) { stateHolder.downloadLanguageBridge(wifiOnly = true) }
    val bridgeAnyNetwork = rememberNovaStorageAccess(stateHolder) { stateHolder.downloadLanguageBridge(wifiOnly = false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var modelFilter by rememberSaveable { mutableStateOf("all") }
    var bridgeExpanded by rememberSaveable { mutableStateOf(false) }
    var storageExpanded by rememberSaveable { mutableStateOf(false) }
    var extraModelsExpanded by rememberSaveable { mutableStateOf(false) }
    var emergencyDialog by rememberSaveable { mutableStateOf(false) }
    var deletePath by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingTranslationActivation by rememberSaveable { mutableStateOf(false) }
    val manager = remember { androidx.work.WorkManager.getInstance(context) }
    val translationJobs by remember { manager.getWorkInfosForUniqueWorkFlow(GemmaTextPack.WORK) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    LaunchedEffect(translationJobs) { GemmaTextPack.verifyLocal(context) }
    LaunchedEffect(pendingTranslationActivation, advancedAvailable, translationMode, translationJobs) {
        if (pendingTranslationActivation && advancedAvailable && translationMode == "pro" &&
            translationJobs.none { !it.state.isFinished }) {
            pendingTranslationActivation = false
            status.loadedModelName?.let { stateHolder.setLanguageBridgeMode(it, LanguageBridgeMode.ENHANCED) }
        }
    }

    LaunchedEffect(Unit) {
        stateHolder.refreshLocalModels()
        stateHolder.refreshLanguageBridge()
        GemmaTextPack.selected.value = GemmaTextPack.prefs(context).getString("mode", "fast") ?: "fast"
        GemmaTextPack.verifyLocal(context)
        if (NovaDownloadFolder.hasAccess(context)) stateHolder.prepareDefaultModelStorage()
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val displayName = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
            }.getOrNull() ?: ""
            stateHolder.importLocalModel(uri, displayName)
        }
    }

    val discoveryPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        uri?.let(stateHolder::scanSharedModelFolder)
    }

    val matchedFiles = remember(poolModels, scannedFiles) {
        poolModels.associate { model -> model.id to offlineCatalogMatch(model, scannedFiles) }
    }
    val representedPaths = remember(matchedFiles) { matchedFiles.values.mapNotNull { it?.path }.toSet() }
    val representedNames = remember(matchedFiles) { matchedFiles.values.mapNotNull { it?.name }.toSet() }
    // Public copies with the same name are not presumed byte-identical; retain them in Storage.
    val additionalCopies = scannedFiles.filter { !it.isManaged && it.path !in representedPaths && it.name in representedNames &&
        it.path != status.loadedModelPath }
    // Only one primary row per exact catalog-file match. Different physical versions remain available.
    val query = searchQuery.trim()
    val visibleLocal = scannedFiles.filter { file ->
        file.path !in representedPaths && additionalCopies.none { it.path == file.path } && file.isMediaPipeCompatible && modelFilter != "download" &&
            file.name.contains(query, ignoreCase = true)
    }
    val filteredPool = poolModels.filter { model ->
        model.isMediaPipeDirect &&
            (query.isBlank() || listOf(model.name, model.formatBadge, model.parametersLabel, matchedFiles[model.id]?.name.orEmpty())
                .any { it.contains(query, ignoreCase = true) }) &&
            when (modelFilter) {
                "installed" -> matchedFiles[model.id] != null
                "download" -> matchedFiles[model.id] == null
                else -> true
            }
    }
    val otherCatalog = poolModels.filter { modelFilter != "installed" && !it.isMediaPipeDirect &&
        (query.isBlank() || listOf(it.name, it.formatBadge, it.parametersLabel).any { value -> value.contains(query, ignoreCase = true) }) }
    val otherFiles = scannedFiles.filter { modelFilter != "download" && !it.isMediaPipeCompatible && it.name.contains(query, ignoreCase = true) }

    if (emergencyDialog) {
        AlertDialog(onDismissRequest = { emergencyDialog = false },
            title = { Text(if (isFa) "توقف همه فعالیت‌های نوا؟" else "Stop all NOVA activity?") },
            text = { Text(if (isFa) "ایجنت و صدا متوقف و منابع مدل آزاد می‌شوند. فایل‌ها حذف نمی‌شوند." else "This stops agent and voice activity and releases model resources. Files are not deleted.") },
            confirmButton = { TextButton(onClick = { emergencyDialog = false; stateHolder.performGlobalRamKill() }) { Text(if (isFa) "توقف همه" else "Stop all") } },
            dismissButton = { TextButton(onClick = { emergencyDialog = false }) { Text(if (isFa) "انصراف" else "Cancel") } })
    }
    deletePath?.let { path ->
        AlertDialog(onDismissRequest = { deletePath = null },
            title = { Text(if (isFa) "حذف نسخهٔ داخل نوا؟" else "Delete the NOVA copy?") },
            text = { Text(path.substringAfterLast('/') + "\n" + if (isFa) "نسخهٔ پوشه عمومی حذف نمی‌شود." else "The public-folder copy is not deleted.") },
            confirmButton = { TextButton(onClick = { deletePath = null; stateHolder.deleteLocalModel(path) }) { Text(if (isFa) "حذف" else "Delete", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deletePath = null }) { Text(if (isFa) "انصراف" else "Cancel") } })
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = androidx.compose.ui.graphics.Color.Transparent,
                    scrolledContainerColor = androidx.compose.ui.graphics.Color.Transparent
                ),
                title = { Text(if (isFa) "ایجنت‌های آفلاین" else "Offline agents", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = stateHolder::scanDeviceForLocalModels, enabled = !storageBusy && !modelRunning) {
                        Icon(Icons.Rounded.Refresh, if (isFa) "اسکن گوشی" else "Scan device")
                    }
                    IconButton(onClick = { filePicker.launch(arrayOf("*/*")) }, enabled = !storageBusy && !modelRunning) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = if (isFa) "وارد کردن مدل" else "Import model")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "offline-status") {
                Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Memory, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(status.loadedModelName ?: if (isFa) "مدلی بارگذاری نشده" else "No model loaded",
                                    fontWeight = FontWeight.SemiBold)
                                Text(if (status.isBusy) (if (isFa) "در حال پردازش…" else "Working…")
                                    else if (status.loadedModelPath != null) (if (isFa) "فعال" else "Active")
                                    else (if (isFa) "آماده انتخاب مدل" else "Select a model"),
                                    color = if (status.loadedModelPath != null) NovaGreen else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        HorizontalDivider()
                        Text((if (isFa) "رم آزاد: " else "Free RAM: ") + "${status.availableRamMb} / ${status.totalRamMb} MB",
                            style = MaterialTheme.typography.bodySmall)
                        if (status.isBusy || status.loadedModelPath == null) Text(if (isFa) status.messageFa else status.messageEn,
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (modelRunning && filteredPool.none { it.id == currentDownload.modelId }) {
                            if (currentDownload.totalBytes > 0 && currentDownload.status != ModelDownloadStatus.VERIFYING) {
                                LinearProgressIndicator(progress = { currentDownload.progressPercent / 100f }, modifier = Modifier.fillMaxWidth())
                                Text(if (isFa) "دانلود مدل: ${currentDownload.progressPercent}٪" else "Model download: ${currentDownload.progressPercent}%")
                            } else LinearProgressIndicator(Modifier.fillMaxWidth())
                            TextButton(onClick = stateHolder::cancelDirectModelDownload) { Text(if (isFa) "توقف دانلود" else "Pause download") }
                        }
                        if (!status.isArm64Supported) Text(if (isFa) "اجرای محلی به دستگاه ARM64 نیاز دارد." else "On-device execution requires ARM64.", color = NovaYellow)
                        if (serviceError == "BACKUP_INVALID" || serviceError == "STORAGE_PERMISSION") Text(
                            if (serviceError == "BACKUP_INVALID") (if (isFa) "نسخه ماندگار قابل تأیید نیست؛ دانلود آغاز نشد." else "Backup could not be verified; download not started.")
                            else (if (isFa) "مجوز حافظه لازم است؛ دانلود آغاز نشده." else "Storage permission required; download not started."),
                            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        if (ramKillNote.isNotBlank()) Text(ramKillNote, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item(key = "model-search") {
                OutlinedTextField(value = searchQuery, onValueChange = { searchQuery = it; if (it.isNotBlank()) extraModelsExpanded = true },
                    placeholder = { Text(if (isFa) "جستجوی مدل‌ها…" else "Search models") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) }, singleLine = true,
                    shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("all" to (if (isFa) "همه" else "All"), "installed" to (if (isFa) "نصب‌شده" else "Installed"),
                        "download" to (if (isFa) "قابل دریافت" else "Available")).forEach { (key, label) ->
                        FilterChip(selected = modelFilter == key, onClick = { modelFilter = key }, label = { Text(label) })
                    }
                }
            }
            items(visibleLocal, key = { "local:" + it.path }) { file ->
                CompactLocalFileCard(file, status.loadedModelPath == file.path, isFa,
                    enabled = !status.isBusy && !storageBusy && !modelRunning,
                    backupConfigured = backupFolder != null,
                    onLoad = { stateHolder.loadLocalModel(file.path) },
                    onUnload = stateHolder::unloadLocalModel,
                    onBackup = { stateHolder.backupLocalModel(file.path) },
                    onDelete = { deletePath = file.path })
            }
            items(filteredPool, key = { "catalog:" + it.id }) { model ->
                val file = matchedFiles[model.id]
                val directSpec = DirectModelCatalog.find(model.id)
                val active = file != null && status.loadedModelPath == file.path
                val enabled = !status.isBusy && !storageBusy && !modelRunning
                var details by rememberSaveable { mutableStateOf(false) }
                Surface(shape = RoundedCornerShape(18.dp), color = androidx.compose.ui.graphics.Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface, tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth().novaLiquidGlass(18.dp, panel = true)) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(model.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text("${model.sizeLabel} • ${model.formatBadge}", style = MaterialTheme.typography.bodySmall)
                                if (active) Text(if (isFa) "فعال" else "Active", color = NovaGreen, style = MaterialTheme.typography.labelMedium)
                                else if (file != null) Text(if (isFa) "نصب‌شده" else "Installed", color = NovaGreen, style = MaterialTheme.typography.labelMedium)
                            }
                            OfflineModelMenu(isFa = isFa, onDetails = { details = !details },
                                onUnload = if (active && enabled) stateHolder::unloadLocalModel else null,
                                onBackup = if (file != null && file.isManaged && backupFolder != null && enabled) ({ stateHolder.backupLocalModel(file.path) }) else null,
                                onDelete = if (file != null && file.isManaged && !active && enabled) ({ deletePath = file.path }) else null)
                        }
                        if (directSpec != null) {
                            DirectModelControls(stateHolder, directSpec, isFa, allowDelete = false, compact = true)
                        } else if (file != null && !active) {
                            Button(onClick = { stateHolder.loadLocalModel(file.path) }, enabled = enabled && status.isArm64Supported,
                                modifier = Modifier.fillMaxWidth()) { Text(if (isFa) "فعال‌سازی" else "Use model") }
                        } else if (file == null) {
                            OutlinedButton(onClick = { details = !details }, modifier = Modifier.fillMaxWidth()) {
                                Text(if (isFa) "دریافت یا وارد کردن" else "Get or import")
                            }
                        }
                        AnimatedVisibility(details) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("${model.parametersLabel} • ${model.contextLabel}", style = MaterialTheme.typography.bodySmall)
                                Text(if (isFa) model.notesFa else model.notesEn, style = MaterialTheme.typography.bodySmall)
                                if (directSpec == null) {
                                    val gated = model.downloadUrl.substringAfter("/blob/main/", "")
                                    if (gated.isNotEmpty()) {
                                        Text(if (isFa) "در صورت نیاز ابتدا مجوز منبع را بپذیر و فایل مجاز را دانلود کن." else "If required, accept the source terms before downloading the file.",
                                            style = MaterialTheme.typography.bodySmall)
                                        TextButton(onClick = { openPage(model.downloadUrl.substringBefore("/blob/main/")) }) {
                                            Text(if (isFa) "۱. بررسی مجوز" else "1. Review terms")
                                        }
                                        TextButton(onClick = { openPage(model.downloadUrl) }) { Text(if (isFa) "۲. صفحهٔ فایل" else "2. File page") }
                                        TextButton(onClick = { filePicker.launch(arrayOf("*/*")) }, enabled = enabled) {
                                            Text(if (isFa) "۳. وارد کردن فایل" else "3. Import file")
                                        }
                                    } else TextButton(onClick = { openPage(model.downloadUrl) }) { Text(if (isFa) "مشاهدهٔ مخزن" else "View repository") }
                                }
                            }
                        }
                    }
                }
            }
            if (filteredPool.isEmpty() && visibleLocal.isEmpty()) item(key = "empty-models") {
                Text(if (isFa) "مدل قابل اجرا مطابق این فیلتر پیدا نشد." else "No runnable models match this filter.", style = MaterialTheme.typography.bodySmall)
            }
            item(key = "bridge-section") {
                OfflineSection(title = "NOVA Language Bridge",
                    subtitle = when {
                        translationJobs.any { !it.state.isFinished } -> if (isFa) "در حال دریافت یا بررسی TranslateGemma" else "Checking or downloading TranslateGemma"
                        bridgeCheckRunning || bridgeDownloadRunning -> if (isFa) "در حال بررسی یا دریافت ML Kit" else "Checking or downloading ML Kit"
                        else -> (if (isFa) "موتور: " else "Engine: ") + when (translationMode) {
                            "pro" -> if (advancedAvailable) "TranslateGemma • " + (if (isFa) "آماده" else "Ready") else "TranslateGemma"
                            "auto" -> if (isFa) "هوشمند" else "Smart"
                            else -> if (bridgeStatus == BridgePackStatus.READY) "ML Kit • " + (if (isFa) "آماده" else "Ready") else "ML Kit"
                        }
                    },
                    expanded = bridgeExpanded, onToggle = { bridgeExpanded = !bridgeExpanded }) {
                        Text(if (isFa) "ترجمهٔ فارسی ↔ انگلیسی روی گوشی برای مدل‌های آفلاین؛ ممکن است خطا یا تأخیر اضافه کند." else "On-device Persian ↔ English for offline models; may introduce errors or latency.")
                        Text(if (isFa) "ترجمه توسط Google Translate (ML Kit) انجام می‌شود. متن و پاسخ روی دستگاه پردازش می‌شوند؛ SDK ممکن است اطلاعات آماری عملکرد و به‌روزرسانی‌ها را با گوگل تبادل کند." else "Powered by Google Translate (ML Kit). Text and output are processed on-device; the SDK may exchange usage metrics and updates with Google.",
                            style = MaterialTheme.typography.bodySmall)
                        fun packLabel(packStatus: BridgePackStatus) = when (packStatus) {
                            BridgePackStatus.UNKNOWN -> if (isFa) "وضعیت بسته هنوز بررسی نشده" else "Pack not checked"
                            BridgePackStatus.CHECKING -> if (isFa) "در حال بررسی بستهٔ ترجمه…" else "Checking translation pack…"
                            BridgePackStatus.MISSING -> if (isFa) "بستهٔ فارسی نصب نیست" else "Persian pack missing"
                            BridgePackStatus.DOWNLOADING -> if (isFa) "درخواست دانلود ارسال شد؛ در انتظار تکمیل دریافت…" else "Download requested; waiting for completion…"
                            BridgePackStatus.READY -> if (isFa) "دانلود کامل؛ بسته روی گوشی نصب است" else "Download complete; pack installed on device"
                            BridgePackStatus.WIFI_REQUIRED -> if (isFa) "وای‌فای فعال نیست؛ به وای‌فای وصل شو یا دیتای موبایل را انتخاب کن." else "Wi-Fi is not active. Connect to Wi-Fi or choose mobile data."
                            BridgePackStatus.NO_NETWORK -> if (isFa) "مسیر اینترنت فعال پیدا نشد." else "No active internet route found."
                            BridgePackStatus.TIMEOUT -> if (isFa) "مهلت انتظار تمام شد؛ ممکن است دانلود در پس‌زمینه ادامه یابد. وضعیت بسته را دوباره بررسی کن." else "Wait timed out; download may continue in the background. Check the pack again."
                            BridgePackStatus.WAIT_STOPPED -> if (isFa) "انتظار متوقف شد؛ ممکن است دانلود گوگل در پس‌زمینه ادامه یابد." else "Stopped waiting; Google's download may continue in the background."
                            BridgePackStatus.ERROR -> if (isFa) "بررسی یا دریافت بسته ناموفق بود. اتصال به اینترنت و دسترسی گوگل را بررسی کن." else "Pack check or download failed. Check connectivity and Google access."
                        }
                        val mlKitReady = bridgeStatus == BridgePackStatus.READY
                        val packReady = mlKitReady || (advancedAvailable && translationMode != "fast")
                        val probing = bridgeProbe.status == BridgeProbeStatus.RUNNING
                        val packBusy = bridgeDownloadRunning || bridgeCheckRunning ||
                            bridgeStatus == BridgePackStatus.DOWNLOADING || bridgeStatus == BridgePackStatus.CHECKING
                        val bridgeBusy = packBusy || probing
                        Text(packLabel(bridgeStatus), color = if (mlKitReady) NovaGreen else MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(if (isFa) "حجم تقریبی هر بسته: ۳۰ مگابایت؛ حجم دقیق و درصد زنده توسط ML Kit اعلام نمی‌شود." else "Typical language pack: about 30 MB; ML Kit does not expose exact size or live download percentage.",
                            style = MaterialTheme.typography.bodySmall)
                        bridgeLastCheck?.let { (time, result) ->
                            val checkedAt = java.text.DateFormat.getTimeInstance().format(java.util.Date(time))
                            Text(if (isFa) "آخرین بررسی ($checkedAt): ${packLabel(result)}" else "Last check ($checkedAt): ${packLabel(result)}",
                                style = MaterialTheme.typography.bodySmall)
                        }
                        serviceError?.takeUnless { it == "BACKUP_INVALID" }?.let { code ->
                            Text(if (isFa) "سرویس دانلود متوقف شد یا راه‌اندازی نشد: $code" else "Download service stopped or could not start: $code",
                                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(if (isFa) "دانلود با اعلان نوا در پس‌زمینه ادامه می‌یابد؛ با بستن کامل نوا یا توقف اعلان، دریافت مدل متوقف می‌شود." else "Downloads continue in the background with the NOVA notification; closing NOVA completely or choosing Stop pauses model transfers.",
                            style = MaterialTheme.typography.bodySmall)
                        bridgeErrorCode?.let { code -> Text("ML Kit: $code", style = MaterialTheme.typography.labelSmall) }
                        if (packBusy) {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                            Text(if (bridgeCheckRunning) {
                                if (isFa) "در حال بررسی نصب بسته…" else "Checking installation…"
                            } else if (isFa) "در حال انتظار برای سرویس دریافت بسته…" else "Waiting for pack download service…",
                                style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick = { stateHolder.stopWaitingForLanguageBridge() }, modifier = Modifier.fillMaxWidth()) {
                                Text(if (isFa) "توقف انتظار" else "Stop waiting")
                            }
                            if (bridgeStatus == BridgePackStatus.DOWNLOADING) {
                                Text(if (isFa) "حداکثر ۲ دقیقه منتظر می‌مانیم. اگر دانلود قبلی فقط با وای‌فای شروع شده باشد، ممکن است اتصال وای‌فای لازم باشد." else "Wait up to two minutes. A previously queued Wi-Fi-only download may still require Wi-Fi.",
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        } else {
                            OutlinedButton(onClick = { stateHolder.refreshLanguageBridge() }, enabled = !bridgeBusy, modifier = Modifier.fillMaxWidth()) {
                                Text(if (isFa) "بررسی مجدد نصب بسته" else "Recheck pack installation")
                            }
                            if (bridgeStatus != BridgePackStatus.READY) {
                                var networkMenu by remember { mutableStateOf(false) }
                                Box {
                                    Button(onClick = { networkMenu = true }, modifier = Modifier.fillMaxWidth()) {
                                        Text(if (isFa) "دانلود بستهٔ سبک" else "Download lightweight pack")
                                    }
                                    DropdownMenu(expanded = networkMenu, onDismissRequest = { networkMenu = false }) {
                                        DropdownMenuItem(text = { Text(if (isFa) "فقط وای‌فای" else "Wi-Fi only") },
                                            onClick = { networkMenu = false; bridgeWifi() })
                                        DropdownMenuItem(text = { Text(if (isFa) "اینترنت فعلی (شامل دیتا)" else "Current network (includes mobile data)") },
                                            onClick = { networkMenu = false; bridgeAnyNetwork() })
                                    }
                                }
                            }
                        }
                        Text(if (isFa) "حالت بافت و لحن از مدل چت روی گوشی استفاده می‌کند و بستهٔ گوگل لازم ندارد. برای امتحان، Qwen 2.5 1.5B را از فهرست مدل‌ها بارگذاری کن. پردازش دو مرحله‌ای کندتر است و ممکن است اصطلاحات محلی را اشتباه بفهمد."
                            else "Context and tone uses the loaded chat model without Google translation. Try Qwen 2.5 1.5B. Two passes are slower and regional expressions can be misunderstood.",
                            style = MaterialTheme.typography.bodySmall)
                        HorizontalDivider()
                        Text(if (isFa) "آزمایش مترجم مستقل از مدل زبانی" else "Translator test independent of the language model",
                            fontWeight = FontWeight.SemiBold)
                        Button(onClick = { stateHolder.testLanguageBridge() }, enabled = packReady && !bridgeBusy, modifier = Modifier.fillMaxWidth()) {
                            Text(if (isFa) "آزمایش واقعی فارسی ↔ انگلیسی" else "Test Persian ↔ English")
                        }
                        if (probing) {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                            OutlinedButton(onClick = { stateHolder.stopWaitingForLanguageBridge() }, modifier = Modifier.fillMaxWidth()) {
                                Text(if (isFa) "توقف آزمایش" else "Stop test")
                            }
                        }
                        val probeLabel = when (bridgeProbe.status) {
                            BridgeProbeStatus.IDLE -> if (isFa) "هنوز آزمایش نشده" else "Not tested yet"
                            BridgeProbeStatus.RUNNING -> if (isFa) "در حال اجرای هر دو جهت…" else "Testing both directions…"
                            BridgeProbeStatus.PASSED -> if (isFa) "هر دو جهت خروجی معتبر زبانی تولید کردند." else "Both directions produced language-appropriate output."
                            BridgeProbeStatus.INVALID_OUTPUT -> if (isFa) "خروجی خالی یا زبان خروجی نامعتبر است." else "Empty output or unexpected output language."
                            BridgeProbeStatus.TIMEOUT -> if (isFa) "آزمایش پس از ۳۰ ثانیه متوقف شد." else "Test timed out after 30 seconds."
                            BridgeProbeStatus.ERROR -> if (isFa) "اجرای ترجمه ناموفق بود؛ بسته را دوباره بررسی کن." else "Translation failed; recheck the pack."
                            BridgeProbeStatus.STOPPED -> if (isFa) "آزمایش متوقف شد." else "Test stopped."
                        }
                        Text(probeLabel, color = when (bridgeProbe.status) {
                            BridgeProbeStatus.PASSED -> NovaGreen
                            BridgeProbeStatus.INVALID_OUTPUT, BridgeProbeStatus.TIMEOUT, BridgeProbeStatus.ERROR -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        })
                        bridgeProbe.errorCode?.let { code -> Text("ML Kit: $code", style = MaterialTheme.typography.labelSmall) }
                        bridgeProbe.english?.let { output ->
                            Text("FA → EN: ${BridgeProbePolicy.PERSIAN_SAMPLE} → $output", style = MaterialTheme.typography.bodySmall)
                        }
                        bridgeProbe.persian?.let { output ->
                            Text("EN → FA: ${BridgeProbePolicy.ENGLISH_SAMPLE} → $output", style = MaterialTheme.typography.bodySmall)
                        }
                        HorizontalDivider()
                        Text(if (isFa) "موتور و حالت ترجمه" else "Translation engine and mode",
                            fontWeight = FontWeight.SemiBold)
                        val activeModel = status.loadedModelName
                        TranslationEnginePicker(stateHolder, isFa, bridgeBusy, backupFolder, translationJobs,
                            onPendingActivation = { pendingTranslationActivation = it }) {
                            activeModel?.let { stateHolder.setLanguageBridgeMode(it, LanguageBridgeMode.ENHANCED) }
                        }
                        val selectedMode = activeModel?.let { bridgeModes[it] } ?: LanguageBridgeMode.DIRECT
                        if (activeModel == null) {
                            Text(if (isFa) "برای چت، یک مدل زبانی بارگذاری کن. آزمایش مترجم مستقل است." else "Load a language model for chat. Translator testing is independent.")
                        } else {
                            Text(activeModel, style = MaterialTheme.typography.labelSmall)
                            LanguageBridgeMode.entries.forEach { mode ->
                                val label = when (mode) {
                                    LanguageBridgeMode.CONTEXTUAL -> if (isFa) "بافت و لحن محاوره‌ای (آزمایشی)" else "Context and tone (experimental)"
                                    LanguageBridgeMode.DIRECT -> if (isFa) "فارسی مستقیم (بدون مترجم)" else "Direct Persian (no translation)"
                                    LanguageBridgeMode.AUTO -> if (isFa) "خودکار (مدل‌ کوچک Qwen 2.5)" else "Auto (small Qwen 2.5)"
                                    LanguageBridgeMode.ENHANCED -> if (isFa) "فارسی تقویت‌شده (موتور انتخابی)" else "Enhanced Persian (selected engine)"
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(selected = selectedMode == mode,
                                        enabled = !bridgeBusy && (packReady || mode == LanguageBridgeMode.DIRECT || mode == LanguageBridgeMode.CONTEXTUAL),
                                        onClick = { stateHolder.setLanguageBridgeMode(activeModel, mode) })
                                    Text(label)
                                }
                            }
                        }
                        Text(if (isFa) "دستورهای فنی و ابزارهای واقعی بدون ترجمه اجرا می‌شوند. حالت مستقیم پیش‌فرض است." else "Technical requests and real tools bypass translation. Direct mode is the default.", style = MaterialTheme.typography.bodySmall)
                }
            }
            item(key = "storage-section") {
                OfflineSection(title = if (isFa) "حافظه و دانلودها" else "Storage & downloads",
                    subtitle = if (backupFolder != null) (if (isFa) "پوشه ماندگار متصل" else "Persistent folder connected")
                        else (if (isFa) "NOVA AGENT DOWNLOAD • نیازمند مجوز" else "NOVA AGENT DOWNLOAD • permission needed"),
                    expanded = storageExpanded, onToggle = { storageExpanded = !storageExpanded }) {
                        Text(if (isFa) "مسیر پیش‌فرض: /storage/emulated/0/NOVA AGENT DOWNLOAD. با مجوز اندروید، پوشه و زیرپوشه‌ها خودکار ساخته می‌شوند. نوا مدل سالم را قبل از دانلود بازیابی می‌کند." else
                            "Default: /storage/emulated/0/NOVA AGENT DOWNLOAD. With Android access, NOVA creates and scans its folders before downloading.",
                            style = MaterialTheme.typography.bodySmall)
                        Text(if (isFa) "برای اجرا یک کپی در حافظه خصوصی نوا لازم است؛ فضای کافی برای دو نسخه را در نظر بگیر. حذف پوشه عمومی فقط دستی است." else
                            "The runtime needs a private copy; allow space for both copies. Delete the shared folder manually when no longer needed.",
                            style = MaterialTheme.typography.bodySmall)
                        val selectedFolder = backupFolder?.let(Uri::parse)
                        val selectedDefault = selectedFolder?.let(NovaDownloadFolder::isDefault) == true
                        Button(onClick = {
                            if (selectedFolder == null || selectedDefault) defaultFolderAccess()
                            else stateHolder.scanSharedModelFolder(selectedFolder)
                        }, enabled = !storageBusy && !modelRunning, modifier = Modifier.fillMaxWidth()) {
                            Text(if (selectedFolder == null) (if (isFa) "فعال‌سازی پوشه نوا" else "Enable NOVA folder")
                                else (if (isFa) "اسکن پوشه ماندگار" else "Scan persistent folder"))
                        }
                        if (selectedFolder != null) {
                            val id = if (selectedDefault) selectedFolder.path else
                                runCatching { android.provider.DocumentsContract.getTreeDocumentId(selectedFolder) }.getOrNull()
                            id?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                            if (!selectedDefault) TextButton(onClick = defaultFolderAccess, enabled = !storageBusy && !modelRunning) {
                                Text(if (isFa) "انتخاب پوشه پیش‌فرض" else "Use default folder")
                            }
                            TextButton(onClick = stateHolder::forgetModelBackupFolder, enabled = !storageBusy && !modelRunning) {
                                Text(if (isFa) "قطع اتصال پوشه (بدون حذف)" else "Disconnect folder (keep files)")
                            }
                        }
                        OutlinedButton(onClick = { discoveryPicker.launch(null) }, enabled = !storageBusy && !modelRunning,
                            modifier = Modifier.fillMaxWidth()) {
                            Text(if (isFa) "افزودن مدل از پوشه دیگر" else "Add model from another folder")
                        }
                        Text(if (isFa) "مدل‌های خصوصی برنامه‌های دیگر قابل دسترسی نیستند؛ از Export آن برنامه استفاده کن." else
                            "Other apps' private model files cannot be accessed; use their Export feature.",
                            style = MaterialTheme.typography.bodySmall)
                        if (storageBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                        if (storageNote.isNotBlank()) Text(storageNote, style = MaterialTheme.typography.bodySmall)
                        if (backupResult == ModelBackupResult.SAVED) Text(if (isFa) "آخرین پشتیبان با هش تأیید شد." else "Last backup passed hash verification.", color = NovaGreen)
                        if (backupResult == ModelBackupResult.FAILED) Text(if (isFa) "آخرین ساخت پشتیبان ناموفق بود؛ فضای خالی و پوشه را بررسی کن." else "Last backup failed; check free storage and folder access.", color = NovaYellow)
                }
                if (!storageExpanded && (storageBusy || storageNote.isNotBlank())) {
                    if (storageBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (storageNote.isNotBlank()) Text(storageNote, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (storageExpanded && additionalCopies.isNotEmpty()) {
                item(key = "additional-copies") { Text(if (isFa) "نسخه‌های دیگر روی گوشی" else "Additional on-device copies", fontWeight = FontWeight.Medium) }
                items(additionalCopies, key = { "copy:" + it.path }) { file ->
                    CompactLocalFileCard(file, false, isFa, enabled = !status.isBusy && !storageBusy && !modelRunning,
                        backupConfigured = false, onLoad = { stateHolder.loadLocalModel(file.path) },
                        onUnload = stateHolder::unloadLocalModel, onBackup = {}, onDelete = {})
                }
            }
            if (storageExpanded && sharedCandidates.isNotEmpty()) {
                item { Text(if (isFa) "مدل‌های کشف‌شده در پوشه" else "Models found in selected folder", fontWeight = FontWeight.Bold) }
                items(sharedCandidates, key = { "shared:" + it.uri.toString() }) { candidate ->
                    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(candidate.name, fontWeight = FontWeight.Medium)
                            val size = if (candidate.sizeBytes < 0L) "?" else (candidate.sizeBytes / 1_000_000L).toString()
                            Text("$size MB • " + if (candidate.isMediaPipeCandidate) {
                                if (isFa) "قابل آزمایش در MediaPipe؛ سازگاری قطعی نیست" else "MediaPipe candidate; compatibility unverified"
                            } else if (isFa) "نیازمند موتور دیگر؛ فعلاً قابل اجرا نیست" else "Requires another runtime; not runnable here",
                                style = MaterialTheme.typography.bodySmall)
                            if (candidate.isMediaPipeCandidate) OutlinedButton(
                                onClick = { stateHolder.importLocalModel(candidate.uri, candidate.name) },
                                enabled = !storageBusy && !modelRunning,
                                modifier = Modifier.fillMaxWidth()) {
                                Text(if (isFa) "وارد کردن بدون دانلود" else "Import without downloading")
                            }
                        }
                    }
                }
            }

            item(key = "other-models") {
                OfflineSection(title = if (isFa) "مدل‌های دیگر و فرمت‌های خارجی" else "Other models & external formats",
                    subtitle = if (isFa) "نیازمند موتور دیگر یا سازگاری تأییدنشده" else "External runtime or unverified compatibility",
                    expanded = extraModelsExpanded, onToggle = { extraModelsExpanded = !extraModelsExpanded }) {
                    Text(if (isFa) "این مدل‌ها برای اجرای مستقیم در موتور فعلی تأیید نشده‌اند." else "These entries are not verified for direct execution.",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
            if (extraModelsExpanded) {
                items(otherFiles, key = { "external:" + it.path }) { file ->
                    CompactLocalFileCard(file, false, isFa, enabled = !status.isBusy && !storageBusy && !modelRunning,
                        backupConfigured = backupFolder != null, onLoad = {}, onUnload = {},
                        onBackup = { stateHolder.backupLocalModel(file.path) }, onDelete = { deletePath = file.path })
                }
                items(otherCatalog, key = { "reference:" + it.id }) { model ->
                    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(model.name, fontWeight = FontWeight.Medium)
                            Text("${model.sizeLabel} • ${model.formatBadge}", style = MaterialTheme.typography.bodySmall)
                            Text(if (isFa) model.notesFa else model.notesEn, style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { openPage(model.downloadUrl) }) { Text(if (isFa) "مشاهدهٔ منبع" else "View source") }
                        }
                    }
                }
            }
            item(key = "emergency") {
                TextButton(onClick = { emergencyDialog = true }) {
                    Icon(Icons.Rounded.StopCircle, null, tint = NovaRed)
                    Spacer(Modifier.width(8.dp))
                    Text(if (isFa) "توقف اضطراری فعالیت‌ها" else "Emergency stop", color = NovaRed)
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

/** UI-only association: prefer the selected path or managed copy, never fuzzy name prefixes. */
internal fun offlineCatalogMatch(model: LocalModelEntity, files: List<LocalModelFile>): LocalModelFile? {
    if (!model.isMediaPipeDirect) return null
    val direct = DirectModelCatalog.find(model.id)
    val gated = model.downloadUrl.substringAfter("/blob/main/", "")
    val compatible = files.filter { file ->
        file.isMediaPipeCompatible && when {
            direct != null -> file.name == direct.fileName
            !model.localPath.isNullOrBlank() && file.path == model.localPath -> true
            gated.isNotBlank() -> matchesBundle(file.name, gated)
            else -> false
        }
    }
    // Direct activation uses the first exact runtime candidate in the engine's list.
    if (direct != null) return compatible.firstOrNull()
    return compatible.firstOrNull { it.path == model.localPath } ?: compatible.firstOrNull { it.isManaged } ?: compatible.firstOrNull()
}

@Composable
private fun OfflineSection(title: String, subtitle: String, expanded: Boolean, onToggle: () -> Unit,
                           content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(18.dp), color = androidx.compose.ui.graphics.Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface, tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth().novaLiquidGlass(18.dp, panel = true)) {
        Column(Modifier.padding(12.dp)) {
            Row(Modifier.fillMaxWidth().clickable(onClick = onToggle), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                    Text(title, fontWeight = FontWeight.SemiBold)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onToggle) {
                    Icon(if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                        if (expanded) "Collapse" else "Expand")
                }
            }
            AnimatedVisibility(expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider()
                    Spacer(Modifier.height(2.dp))
                    content()
                }
            }
        }
    }
}

@Composable
private fun OfflineModelMenu(isFa: Boolean, onDetails: () -> Unit, onUnload: (() -> Unit)?,
                             onBackup: (() -> Unit)?, onDelete: (() -> Unit)?) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Rounded.MoreVert, if (isFa) "گزینه‌های مدل" else "Model options") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text(if (isFa) "مشخصات و سازگاری" else "Details & compatibility") },
                onClick = { open = false; onDetails() })
            onUnload?.let { action ->
                DropdownMenuItem(text = { Text(if (isFa) "توقف مدل" else "Unload model") },
                    onClick = { open = false; action() })
            }
            onBackup?.let { action ->
                DropdownMenuItem(text = { Text(if (isFa) "کپی به پوشه ماندگار" else "Back up to persistent folder") },
                    onClick = { open = false; action() })
            }
            onDelete?.let { action ->
                DropdownMenuItem(text = { Text(if (isFa) "حذف نسخهٔ داخل نوا" else "Delete NOVA copy", color = MaterialTheme.colorScheme.error) },
                    onClick = { open = false; action() })
            }
        }
    }
}

@Composable
private fun CompactLocalFileCard(file: LocalModelFile, active: Boolean, isFa: Boolean, enabled: Boolean,
    backupConfigured: Boolean, onLoad: () -> Unit, onUnload: () -> Unit, onBackup: () -> Unit, onDelete: () -> Unit) {
    var details by rememberSaveable { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(18.dp), color = androidx.compose.ui.graphics.Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface, tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth().novaLiquidGlass(18.dp, panel = true)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(file.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text("${file.sizeMb} MB • " + if (file.isMediaPipeCompatible) (if (isFa) "قابل آزمایش" else "Runtime candidate")
                        else (if (isFa) "موتور خارجی" else "External runtime"), style = MaterialTheme.typography.bodySmall)
                    if (active) Text(if (isFa) "فعال" else "Active", color = NovaGreen, style = MaterialTheme.typography.labelMedium)
                }
                OfflineModelMenu(isFa, { details = !details },
                    if (active && enabled) onUnload else null,
                    if (file.isManaged && backupConfigured && enabled) onBackup else null,
                    if (file.isManaged && !active && enabled) onDelete else null)
            }
            if (!active && file.isMediaPipeCompatible) {
                OutlinedButton(onClick = onLoad, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                    Text(if (isFa) "بارگذاری" else "Load")
                }
            }
            AnimatedVisibility(details) {
                Text(file.path, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// Shared by chat and Offline Models: a single ViewModel-owned transfer, no browser.
@Composable
fun DirectModelControls(
    stateHolder: NovaStateHolder,
    spec: DirectModelSpec,
    isFa: Boolean,
    allowDelete: Boolean,
    compact: Boolean = false
) {
    val download by stateHolder.modelDownloadState.collectAsStateWithLifecycle()
    val running by stateHolder.modelDownloadRunning.collectAsStateWithLifecycle()
    val storageBusy by stateHolder.modelStorageBusy.collectAsStateWithLifecycle()
    val backupFolder by stateHolder.modelBackupFolder.collectAsStateWithLifecycle()
    val restoreError by stateHolder.downloadServiceError.collectAsStateWithLifecycle()
    val storageNotice by stateHolder.modelStorageNotice.collectAsStateWithLifecycle()
    val downloadWithStorage = rememberNovaStorageAccess(stateHolder) { stateHolder.downloadDirectModel(spec.id) }
    val partialDownloads by stateHolder.partialModelDownloads.collectAsStateWithLifecycle()
    val savedBytes = partialDownloads[spec.id] ?: 0L
    val status by stateHolder.localEngineStatus.collectAsStateWithLifecycle()
    val models by stateHolder.localModels.collectAsStateWithLifecycle()
    val matchingFiles = models.filter { it.name == spec.fileName && it.isMediaPipeCompatible }
    val localFile = matchingFiles.firstOrNull()
    val active = localFile != null && status.loadedModelPath == localFile.path
    val thisDownload = running && download.modelId == spec.id
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (thisDownload) {
            val verifying = download.status == ModelDownloadStatus.VERIFYING
            if (verifying || download.totalBytes <= 0L) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(progress = { download.progressPercent / 100f }, modifier = Modifier.fillMaxWidth())
            }
            Text(
                if (verifying) {
                    if (isFa) "در حال بررسی سلامت فایل…" else "Verifying file integrity…"
                } else {
                    val mb = download.downloadedBytes / 1_000_000L
                    if (isFa) "دریافت: $mb MB • ${download.progressPercent}٪" else "Downloaded: $mb MB • ${download.progressPercent}%"
                },
                style = MaterialTheme.typography.bodySmall
            )
            OutlinedButton(onClick = stateHolder::cancelDirectModelDownload, modifier = Modifier.fillMaxWidth()) {
                Text(if (isFa) "توقف دانلود" else "Pause download")
            }
        } else if (localFile != null) {
            if (!compact || !active) Button(
                onClick = { stateHolder.activateDirectModel(spec.id) },
                enabled = !active && !status.isBusy && !running && status.isArm64Supported,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (active) {
                    if (isFa) "مدل فعال است" else "Model active"
                } else if (isFa) "فعال‌سازی مدل" else "Use model")
            }
            if (allowDelete) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (active) {
                        OutlinedButton(onClick = stateHolder::unloadLocalModel, enabled = !status.isBusy && !running, modifier = Modifier.weight(1f)) {
                            Text(if (isFa) "توقف" else "Unload")
                        }
                    }
                    OutlinedButton(onClick = { stateHolder.deleteLocalModel(localFile.path) },
                        enabled = localFile.isManaged && !active && !status.isBusy && !running && !storageBusy, modifier = Modifier.weight(1f)) {
                        Text(if (isFa) "حذف" else "Delete")
                    }
                }
            }
            if (!compact && (status.isBusy || (!active && status.loadedModelName == null))) {
                Text(if (status.isBusy) {
                    if (isFa) "در حال بارگذاری مدل…" else "Loading model…"
                } else if (isFa) status.messageFa else status.messageEn, style = MaterialTheme.typography.bodySmall)
            }
        } else {
            if (savedBytes > 0L) {
                val percent = ModelDownloadValidator.computePercent(savedBytes, spec.sizeBytes)
                LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth())
                Text(
                    if (isFa) "ذخیره‌شده: ${savedBytes / 1_000_000L} MB • $percent٪"
                    else "Saved: ${savedBytes / 1_000_000L} MB • $percent%",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Button(
                onClick = downloadWithStorage,
                enabled = !running && !storageBusy && !status.isBusy && status.isArm64Supported,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (savedBytes > 0L) {
                    if (isFa) "ادامهٔ دانلود" else "Resume download"
                } else {
                    if (backupFolder != null) {
                        if (isFa) "بازیابی یا دانلود ${spec.name}" else "Restore or download ${spec.name}"
                    } else if (isFa) "دانلود ${spec.name} • ${spec.sizeLabel}" else "Download ${spec.name} • ${spec.sizeLabel}"
                })
            }
            if (backupFolder == null && !running && !compact) Text(
                if (isFa) "با اولین دانلود، مجوز پوشه پیش‌فرض نوا درخواست می‌شود." else "First download requests access to the default NOVA folder.",
                style = MaterialTheme.typography.bodySmall)
            if (running && !thisDownload && backupFolder != null && !compact) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(if (isFa) "در حال بررسی پوشه ماندگار…" else "Checking persistent folder…", style = MaterialTheme.typography.bodySmall)
            }
            if (!compact && !running && (restoreError == "STORAGE_PERMISSION" || storageNotice.contains(if (isFa) "دسترسی فایل" else "permission denied"))) Text(
                if (isFa) "مجوز حافظه لازم است؛ دانلود آغاز نشده." else "Storage permission required; download not started.",
                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            if (!compact && restoreError == "BACKUP_INVALID" && !running) Text(
                if (isFa) "پوشه ماندگار در دسترس نبود یا فایل هم‌نام سالم نبود؛ دانلود شروع نشد. پوشه یا فایل را بررسی کن." else
                    "Backup folder unavailable or matching model invalid; no download started. Check the folder or file.",
                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            if (download.modelId == spec.id && !running &&
                download.status in setOf(ModelDownloadStatus.FAILED, ModelDownloadStatus.AUTH_REQUIRED, ModelDownloadStatus.CANCELLED)) {
                Text(
                    if (isFa) download.messageFa.orEmpty() else "Download: ${download.status.name} (${download.errorCode.orEmpty()})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (!status.isArm64Supported && !compact) {
            Text(if (isFa) "اجرای محلی به دستگاه ARM64 نیاز دارد." else "On-device execution requires ARM64.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

internal fun matchesBundle(name: String, expected: String): Boolean {
    if (expected.isBlank()) return false
    val stem = Regex.escape(expected.substringBeforeLast('.'))
    val extension = Regex.escape(expected.substringAfterLast('.'))
    // Android's importer sanitizes " (1)" to "__1_".
    return Regex("$stem(?:__\\d+_| \\(\\d+\\))?\\.$extension", RegexOption.IGNORE_CASE).matches(name)
}

@Composable
private fun TranslationEnginePicker(stateHolder: NovaStateHolder, isFa: Boolean, busy: Boolean, backupFolder: String?,
    jobs: List<androidx.work.WorkInfo>, onPendingActivation: (Boolean) -> Unit, activate: (() -> Unit)?) {
    val context = LocalContext.current
    val prefs = remember { GemmaTextPack.prefs(context) }
    val mode by GemmaTextPack.selected.collectAsStateWithLifecycle()
    val download = rememberNovaStorageAccess(stateHolder, syncTranslation = false) {
        onPendingActivation(true)
        GemmaTextPack.enqueue(context, allowNetwork = true, activate = true)
    }
    val restoreOrBackup = rememberNovaStorageAccess(stateHolder, syncTranslation = false) {
        val activateRestored = !GemmaTextPack.available.value
        onPendingActivation(activateRestored)
        GemmaTextPack.enqueue(context, allowNetwork = false, activate = activateRestored)
    }
    val manager = remember { androidx.work.WorkManager.getInstance(context) }
    val running = jobs.firstOrNull { !it.state.isFinished }
    val installed by GemmaTextPack.available.collectAsStateWithLifecycle()
    val status by GemmaTextPack.activity.collectAsStateWithLifecycle()
    val backedUp = remember(jobs, backupFolder) {
        backupFolder != null && prefs.getString("saved_folder", null) == backupFolder
    }
    val lastStorage = jobs.firstOrNull { it.state.isFinished }?.outputData?.getString("storage")
    val supported = android.os.Build.VERSION.SDK_INT >= 29 && "arm64-v8a" in android.os.Build.SUPPORTED_ABIS
    Text(if (isFa) "موتور ترجمهٔ متنی آفلاین" else "Offline text engine", fontWeight = FontWeight.Bold)
    Text(if (isFa) "TranslateGemma 4B • نسخهٔ تبدیل‌شدهٔ barakplasma • ۲٫۰۱ گیگابایت • حداقل ۶ گیگابایت رم آزاد. بستهٔ ML Kit برای حالت پشتیبان اختیاری است."
        else "TranslateGemma 4B • barakplasma conversion • 2.01 GB • 6 GB free RAM. ML Kit is optional for fallback.")
    if (!supported) Text("Android 10+ • ARM64")
    else if (running != null) {
        Text(if (isFa) "در حال بررسی، بازیابی یا دانلود فایل مترجم" else "Checking, restoring or downloading translation pack")
        if (running.progress.getLong("mb", 0) > 0) Text("TranslateGemma • ${running.progress.getLong("mb", 0)} / 2010 MB")
        OutlinedButton(onClick = { manager.cancelUniqueWork(GemmaTextPack.WORK) }) {
            Text(if (isFa) "توقف و نگهداری بخش دانلودشده" else "Pause and keep partial download")
        }
    } else if (!installed) {
            jobs.firstOrNull { it.state == androidx.work.WorkInfo.State.FAILED }?.let {
                Text(it.outputData.getString("error") ?: if (isFa) "دانلود ناموفق بود" else "Download failed")
            }
            OutlinedButton(onClick = download) {
                Text(if (isFa) "بازیابی یا دانلود خودکار" else "Restore or download automatically")
            }
    } else Text(if (isFa) "فایل بررسی و نصب شد؛ آماده بارگذاری محلی" else "File verified and installed; ready for local loading")
    if (backupFolder == null) {
        Text(if (isFa) "برای حفظ مترجم پس از حذف برنامه، با اولین دانلود مجوز پوشه پیش‌فرض نوا داده می‌شود."
            else "First download requests the default NOVA folder to retain the translator after reinstall.")
    } else {
        Text(if (backedUp) {
            if (isFa) "نسخه ماندگار مترجم در پوشه انتخابی ثبت شده است" else "Persistent translator copy recorded in selected folder"
        } else if (isFa) "پوشه ماندگار انتخاب شده؛ نسخه مترجم هنوز تأیید نشده است" else "Persistent folder selected; translator copy not yet verified")
        if (lastStorage == "PERMISSION_REQUIRED") Text(if (isFa) "مجوز پوشه نوا داده نشده؛ دریافت متوقف شد." else "NOVA folder permission required.")
        if (lastStorage == "FAILED" || lastStorage == "INVALID_OR_UNAVAILABLE") {
            Text(if (isFa) "فایل پشتیبان قابل تأیید نبود؛ نسخه هم‌نام و فضای آزاد را بررسی کن."
                else "Backup could not be verified; check conflicting files and free storage.")
        }
        OutlinedButton(onClick = restoreOrBackup, enabled = supported && running == null) {
            Text(if (installed) {
                if (isFa) "بررسی و ذخیره نسخه ماندگار" else "Verify and save persistent copy"
            } else if (isFa) "بازیابی مترجم از پوشه گوشی (بدون اینترنت)" else "Restore translator from phone (offline)")
        }
    }
    listOf("fast" to (if (isFa) "سریع • ML Kit" else "Fast • ML Kit"),
        "pro" to (if (isFa) "پیشرفته • TranslateGemma" else "Advanced • TranslateGemma"),
        "auto" to (if (isFa) "هوشمند • بر اساس طول متن و رم" else "Smart • length and RAM")
    ).forEach { (key, label) ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = mode == key, enabled = !busy && (key == "fast" || (supported && installed)),
                onClick = {
                    GemmaTextPack.setMode(context, key)
                    GemmaTextPack.activity.value = ""
                    if (key != "fast") activate?.invoke()
                })
            Text(label)
        }
    }
    Text(if (isFa) "انتخاب موتور برای همهٔ مدل‌هاست. انتخاب پیشرفته یا هوشمند، ترجمهٔ تقویت‌شده را برای مدل فعال روشن می‌کند. در کمبود حافظه، در صورت نصب ML Kit از آن استفاده می‌شود."
        else "Global engine. Advanced or Smart enables enhanced translation for the loaded model. Low memory uses ML Kit if installed.")
    if (status.isNotBlank()) Text(status)
}
