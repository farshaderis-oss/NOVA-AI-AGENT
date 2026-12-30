package com.example.novaaiagent.feature.localmodels

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import com.example.novaaiagent.core.ai.LanguageBridgeMode
import com.example.novaaiagent.core.ai.BridgePackStatus
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import com.example.novaaiagent.core.ai.BridgeProbePolicy
import com.example.novaaiagent.core.ai.BridgeProbeStatus
import com.example.novaaiagent.core.ai.LanguageBridgePolicy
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.novaaiagent.data.NovaStateHolder
import com.example.novaaiagent.platform.localai.DirectModelCatalog
import com.example.novaaiagent.platform.localai.DirectModelSpec
import com.example.novaaiagent.platform.localai.ModelDownloadStatus
import com.example.novaaiagent.platform.localai.ModelDownloadValidator
import com.example.novaaiagent.platform.localai.ModelBackupResult
import com.example.novaaiagent.domain.model.AppLanguage
import com.example.novaaiagent.ui.theme.NovaBlue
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
    val advancedAvailable by GemmaTextPack.available.collectAsStateWithLifecycle()
    val translationMode by GemmaTextPack.selected.collectAsStateWithLifecycle()
    val defaultFolderAccess = rememberNovaStorageAccess(stateHolder) {}
    val bridgeWifi = rememberNovaStorageAccess(stateHolder) { stateHolder.downloadLanguageBridge(wifiOnly = true) }
    val bridgeAnyNetwork = rememberNovaStorageAccess(stateHolder) { stateHolder.downloadLanguageBridge(wifiOnly = false) }
    var searchQuery by remember { mutableStateOf("") }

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

    val filteredPool = remember(poolModels, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) poolModels else poolModels.filter {
            it.name.lowercase().contains(q) ||
                it.formatBadge.lowercase().contains(q) ||
                it.parametersLabel.lowercase().contains(q)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background
                ),
                title = { Text(if (isFa) "On-device (آفلاین)" else "On-device", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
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
            item {
                com.example.novaaiagent.ui.components.NovaPageIntro(
                    title = if (isFa) "هوش مصنوعی روی دستگاه" else "On-device intelligence",
                    description = if (isFa) "مدل‌ها را وارد، بررسی و بدون اینترنت اجرا کن." else "Import, validate, and run supported models offline."
                )
            }
            // Top Status/Family/Current model card
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        StatusInfoRow(
                            label = if (isFa) "وضعیت" else "Status",
                            value = if (status.loadedModelName != null) {
                                if (isFa) "آماده (Ready)" else "Ready"
                            } else {
                                if (isFa) "بارگذاری نشده" else "Unloaded"
                            },
                            valueColor = if (status.loadedModelName != null) NovaGreen else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        StatusInfoRow(
                            label = if (isFa) "خانواده" else "Family",
                            value = "on-device"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        StatusInfoRow(
                            label = if (isFa) "مدل فعلی" else "Current model",
                            value = status.loadedModelName ?: (if (isFa) "انتخاب نشده" else "None")
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        StatusInfoRow(
                            label = if (isFa) "رم آزاد" else "Free RAM",
                            value = "${status.availableRamMb} / ${status.totalRamMb} MB"
                        )
                        Text(
                            text = if (status.isBusy) {
                                if (isFa) "در حال بارگذاری یا اجرای مدل…" else "Loading or running model…"
                            } else if (isFa) status.messageFa else status.messageEn,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("NOVA Language Bridge", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
                        Text(if (isFa) "وضعیت دانلود و نصب" else "Download and installation",
                            fontWeight = FontWeight.SemiBold)
                        Text(packLabel(bridgeStatus), color = if (mlKitReady) NovaGreen else MaterialTheme.colorScheme.onSurfaceVariant)
                        if (mlKitReady) {
                            Text(if (isFa) "دریافت بسته: کامل (۱۰۰٪)" else "Pack downloaded: complete (100%)",
                                style = MaterialTheme.typography.bodySmall)
                        }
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
                                Button(onClick = bridgeWifi, modifier = Modifier.fillMaxWidth()) {
                                    Text(if (isFa) "دانلود با وای‌فای" else "Download with Wi-Fi")
                                }
                                OutlinedButton(onClick = bridgeAnyNetwork, modifier = Modifier.fillMaxWidth()) {
                                    Text(if (isFa) "دانلود با اینترنت فعلی (شامل دیتا)" else "Download on current network (includes mobile data)")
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
                        Text(if (isFa) "فعال‌سازی مترجم برای چت آفلاین" else "Enable translator for offline chat",
                            fontWeight = FontWeight.SemiBold)
                        val activeModel = status.loadedModelName
                        TranslationEnginePicker(stateHolder, isFa, bridgeBusy, backupFolder) {
                            activeModel?.let { stateHolder.setLanguageBridgeMode(it, LanguageBridgeMode.ENHANCED) }
                        }
                        val selectedMode = activeModel?.let { bridgeModes[it] } ?: LanguageBridgeMode.DIRECT
                        val configured = activeModel != null && selectedMode != LanguageBridgeMode.DIRECT
                        val enabledForModel = configured && (selectedMode == LanguageBridgeMode.CONTEXTUAL || selectedMode == LanguageBridgeMode.ENHANCED ||
                            (activeModel != null && LanguageBridgePolicy.supportsAutoModel(activeModel)))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Switch(
                                checked = configured,
                                onCheckedChange = { enabled ->
                                    activeModel?.let { stateHolder.setLanguageBridgeMode(it, if (enabled) (if (packReady) LanguageBridgeMode.ENHANCED else LanguageBridgeMode.CONTEXTUAL) else LanguageBridgeMode.DIRECT) }
                                },
                                enabled = activeModel != null && !bridgeBusy
                            )
                            Text(when {
                                activeModel == null -> if (isFa) "غیرفعال؛ مدل زبانی بارگذاری نشده" else "Inactive; no language model loaded"
                                !configured -> if (isFa) "خاموش" else "Off"
                                selectedMode == LanguageBridgeMode.CONTEXTUAL -> if (isFa) "بافت و لحن؛ مستقل از بستهٔ گوگل" else "Context and tone; no Google pack required"
                                !packReady -> if (isFa) "تنظیم شده؛ بسته آماده نیست" else "Configured; pack not ready"
                                !enabledForModel -> if (isFa) "خودکار؛ برای این مدل فعال نمی‌شود" else "Auto; not enabled for this model"
                                else -> if (isFa) "روشن برای پیام‌های فارسی واجد شرایط" else "On for eligible Persian messages"
                            }, fontWeight = FontWeight.Medium)
                        }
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
            }

            // Refresh / Disable / Kill RAM buttons matching 20725.jpg
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { stateHolder.scanDeviceForLocalModels() },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isFa) "اسکن گوشی" else "Refresh", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { stateHolder.performGlobalRamKill() },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = NovaRed),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Memory, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isFa) "آزادسازی حافظه مدل" else "Release Model", maxLines = 1)
                    }
                }
                if (ramKillNote.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = ramKillNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = NovaGreen
                    )
                }
            }

            // Section header + Search matching 20725.jpg / 20726.jpg
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isFa) "مدل‌های دانلودشده روی این دستگاه می‌مانند" else "Downloaded models stay on this device",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = { stateHolder.scanDeviceForLocalModels() },
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(if (isFa) "بروزرسانی" else "Refresh", style = MaterialTheme.typography.labelMedium)
                    }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(if (isFa) "جستجوی مدل‌ها…" else "Search models") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Explicit Android storage permission; NOVA never traverses other folders automatically.
            item {
                Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (isFa) "کشف و نگهداری مدل‌ها" else "Discover & keep models", fontWeight = FontWeight.Bold)
                        Text(if (isFa) "مسیر پیش‌فرض: /storage/emulated/0/NOVA AGENT DOWNLOAD. با مجوز اندروید، پوشه و زیرپوشه‌ها خودکار ساخته می‌شوند. نوا مدل سالم را قبل از دانلود بازیابی می‌کند." else
                            "Default: /storage/emulated/0/NOVA AGENT DOWNLOAD. With Android access, NOVA creates and scans its folders before downloading.",
                            style = MaterialTheme.typography.bodySmall)
                        Text(if (isFa) "برای اجرا یک کپی در حافظه خصوصی نوا لازم است؛ فضای کافی برای دو نسخه را در نظر بگیر. حذف پوشه عمومی فقط دستی است." else
                            "The runtime needs a private copy; allow space for both copies. Delete the shared folder manually when no longer needed.",
                            style = MaterialTheme.typography.bodySmall)
                        Button(onClick = defaultFolderAccess, enabled = !storageBusy && !modelRunning,
                            modifier = Modifier.fillMaxWidth()) {
                            Text(if (isFa) "فعال‌سازی و اسکن پوشه پیش‌فرض نوا" else "Enable and scan default NOVA folder")
                        }
                        if (backupFolder != null) {
                            Text(if (isFa) "پوشه ماندگار فعال است" else "Persistent folder enabled", color = NovaGreen)
                            val uri = Uri.parse(backupFolder.orEmpty())
                            val id = if (NovaDownloadFolder.isDefault(uri)) uri.path else
                                runCatching { android.provider.DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
                            id?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                            OutlinedButton(onClick = { if (NovaDownloadFolder.isDefault(uri)) defaultFolderAccess() else stateHolder.scanSharedModelFolder(uri) },
                                enabled = !storageBusy && !modelRunning, modifier = Modifier.fillMaxWidth()) {
                                Text(if (isFa) "اسکن پوشه ماندگار" else "Scan persistent folder")
                            }
                            OutlinedButton(onClick = stateHolder::forgetModelBackupFolder, enabled = !storageBusy && !modelRunning,
                                modifier = Modifier.fillMaxWidth()) { Text(if (isFa) "قطع اتصال پوشه (بدون حذف)" else "Disconnect folder (keep files)") }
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
                }
            }
            if (sharedCandidates.isNotEmpty()) {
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

            // Scanned local files on device
            if (scannedFiles.isNotEmpty()) {
                item {
                    Text(
                        text = if (isFa) "فایل‌های یافت‌شده روی گوشی (${scannedFiles.size})" else "Detected files on device (${scannedFiles.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                items(scannedFiles, key = { it.path }) { file ->
                    val isLoaded = status.loadedModelPath == file.path
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(file.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "${file.sizeMb} MB • ${if (file.isMediaPipeCompatible) "MediaPipe candidate" else "External runtime reference"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (file.isMediaPipeCompatible) NovaGreen else NovaYellow
                                    )
                                }
                                if (isLoaded) {
                                    Icon(Icons.Rounded.Check, contentDescription = "Active", tint = NovaGreen)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { stateHolder.loadLocalModel(file.path) },
                                    enabled = !status.isBusy && !isLoaded && file.isMediaPipeCompatible && !storageBusy && !modelRunning,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(if (isLoaded) (if (isFa) "فعلی" else "Current") else (if (isFa) "بارگذاری" else "Load"))
                                }
                                OutlinedButton(
                                    onClick = { stateHolder.deleteLocalModel(file.path) },
                                    enabled = file.isManaged && !storageBusy && !modelRunning,
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete", modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isFa) "حذف" else "Delete")
                                }
                            }
                            if (file.isManaged && backupFolder != null) OutlinedButton(
                                onClick = { stateHolder.backupLocalModel(file.path) },
                                enabled = !storageBusy && !modelRunning,
                                modifier = Modifier.fillMaxWidth()) {
                                Text(if (isFa) "کپی به پوشه ماندگار" else "Back up to persistent folder")
                            }
                        }
                    }
                }
            }

            // Curated pool of 10 real Hugging Face offline models matching 20726.jpg
            item {
                Text(
                    text = if (isFa) "مدل‌های آفلاین و دانلود مستقیم" else "Offline models and direct downloads",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            items(filteredPool, key = { it.id }) { model ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = model.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            if (model.isSelected) {
                                Icon(Icons.Rounded.Check, contentDescription = "Current", tint = NovaGreen)
                            }
                        }
                        Text(
                            text = "${model.parametersLabel} - ${model.sizeLabel} - ${model.contextLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${model.formatBadge} • ${if (isFa) model.notesFa else model.notesEn}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (model.isMediaPipeDirect) NovaGreen else NovaBlue
                        )
                        Spacer(Modifier.height(2.dp))
                        val directSpec = DirectModelCatalog.find(model.id)
                        if (directSpec != null) {
                            DirectModelControls(stateHolder, directSpec, isFa, allowDelete = true)
                        } else {
                        val gatedFile = model.downloadUrl.substringAfter("/blob/main/", "")
                        val modelKey = model.id.substringBefore('-').lowercase()
                        val localMatch = scannedFiles.firstOrNull { file ->
                            file.isMediaPipeCompatible && if (gatedFile.isNotEmpty()) {
                                matchesBundle(file.name, gatedFile)
                            } else file.name.lowercase().contains(modelKey)
                        }
                        val usablePath = model.localPath ?: localMatch?.path
                        val loadedPath = status.loadedModelPath
                        val isThisModelLoaded = loadedPath != null && (loadedPath == usablePath ||
                            if (gatedFile.isNotEmpty()) matchesBundle(loadedPath.substringAfterLast('/'), gatedFile)
                            else loadedPath.substringAfterLast('/').lowercase().contains(modelKey))
                        if (gatedFile.isNotEmpty()) {
                            Text(
                                if (isFa) "در مرورگر وارد حساب شوید و در صورت موافقت، مجوز را بپذیرید. سپس صفحهٔ فایل را باز کنید، Download را بزنید و فایل را اینجا وارد کنید."
                                else "Sign in and review the terms in your browser. Once granted access, open the file page, choose Download and import the saved file here.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(gatedFile, style = MaterialTheme.typography.labelMedium)
                            OutlinedButton(
                                onClick = { openPage(model.downloadUrl.substringBefore("/blob/main/")) },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(if (isFa) "۱. ورود و بررسی مجوز" else "1. Sign in and review terms") }
                        }
                        Button(
                            onClick = { openPage(model.downloadUrl) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (gatedFile.isNotEmpty()) {
                                if (isFa) "۲. صفحهٔ منبع (نیازمند مجوز)" else "2. Source page (access required)"
                            } else if (isFa) "مشاهدهٔ مخزن" else "View repository")
                        }
                        if (gatedFile.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { filePicker.launch(arrayOf("*/*")) },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(if (isFa) "۳. وارد کردن فایل" else "3. Import file") }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { usablePath?.let(stateHolder::loadLocalModel) },
                                enabled = !status.isBusy && usablePath != null && !isThisModelLoaded && model.isMediaPipeDirect,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    if (isThisModelLoaded) (if (isFa) "فعال" else "Active")
                                    else if (isFa) "استفاده" else "Use",
                                    maxLines = 1
                                )
                            }
                            OutlinedButton(
                                onClick = { stateHolder.unloadLocalModel() },
                                enabled = isThisModelLoaded,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = NovaRed),
                                modifier = Modifier.weight(0.9f)
                            ) {
                                Icon(Icons.Rounded.StopCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(2.dp))
                                Text(if (isFa) "توقف" else "Stop", maxLines = 1)
                            }
                        }
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (isFa) {
                        "مدل‌های دارای دانلود مستقیم در خود نوا اعتبارسنجی و ذخیره می‌شوند. مدل‌های محدود یا ناسازگار فقط برای مراجعه به منبع یا وارد کردن فایل مجاز نمایش داده می‌شوند."
                    } else {
                        "Downloads are verified and stored only on this device."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 28.dp)
                )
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
    allowDelete: Boolean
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
    val localFile = models.firstOrNull { it.name == spec.fileName && it.isMediaPipeCompatible }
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
            Button(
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
            if (status.isBusy || (!active && status.loadedModelName == null)) {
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
            if (backupFolder == null && !running) Text(
                if (isFa) "با اولین دانلود، مجوز پوشه پیش‌فرض نوا درخواست می‌شود." else "First download requests access to the default NOVA folder.",
                style = MaterialTheme.typography.bodySmall)
            if (running && !thisDownload && backupFolder != null) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(if (isFa) "در حال بررسی پوشه ماندگار…" else "Checking persistent folder…", style = MaterialTheme.typography.bodySmall)
            }
            if (!running && (restoreError == "STORAGE_PERMISSION" || storageNotice.contains(if (isFa) "دسترسی فایل" else "permission denied"))) Text(
                if (isFa) "مجوز حافظه لازم است؛ دانلود آغاز نشده." else "Storage permission required; download not started.",
                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            if (restoreError == "BACKUP_INVALID" && !running) Text(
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
        if (!status.isArm64Supported) {
            Text(if (isFa) "اجرای محلی به دستگاه ARM64 نیاز دارد." else "On-device execution requires ARM64.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun StatusInfoRow(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
        Text(text = value, style = MaterialTheme.typography.bodyMedium, color = valueColor)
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
private fun TranslationEnginePicker(stateHolder: NovaStateHolder, isFa: Boolean, busy: Boolean, backupFolder: String?, activate: (() -> Unit)?) {
    val context = LocalContext.current
    val prefs = remember { GemmaTextPack.prefs(context) }
    val mode by GemmaTextPack.selected.collectAsStateWithLifecycle()
    var pendingActivation by rememberSaveable { mutableStateOf(false) }
    val download = rememberNovaStorageAccess(stateHolder, syncTranslation = false) {
        pendingActivation = true
        GemmaTextPack.enqueue(context, allowNetwork = true, activate = true)
    }
    val restoreOrBackup = rememberNovaStorageAccess(stateHolder, syncTranslation = false) {
        val activateRestored = !GemmaTextPack.available.value
        pendingActivation = activateRestored
        GemmaTextPack.enqueue(context, allowNetwork = false, activate = activateRestored)
    }
    val manager = remember { androidx.work.WorkManager.getInstance(context) }
    val jobs by remember { manager.getWorkInfosForUniqueWorkFlow(GemmaTextPack.WORK) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val running = jobs.firstOrNull { !it.state.isFinished }
    val installed by GemmaTextPack.available.collectAsStateWithLifecycle()
    LaunchedEffect(jobs) { GemmaTextPack.verifyLocal(context) }
    LaunchedEffect(installed, mode, running) {
        if (pendingActivation && installed && mode == "pro" && running == null) {
            pendingActivation = false
            activate?.invoke()
        }
    }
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
