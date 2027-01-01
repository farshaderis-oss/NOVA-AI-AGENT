package com.example.novaaiagent.feature.chat

import android.app.Activity
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.foundation.Canvas
import com.example.novaaiagent.ui.components.novaLivingWater
import com.example.novaaiagent.ui.components.novaWaterPanel
import com.example.novaaiagent.ui.components.rememberNovaWaterMotion
import com.example.novaaiagent.ui.components.NovaWaterFrame
import androidx.compose.material3.IconToggleButton
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.graphics.luminance
import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.provider.OpenableColumns
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.runtime.produceState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Build
import android.widget.Toast
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Delete
import com.example.novaaiagent.worker.BackgroundTaskScheduler
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.novaaiagent.ui.components.NovaGlassMenuItem as DropdownMenuItem
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Language
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import com.example.novaaiagent.ui.components.NovaGlassOutlinedButton as OutlinedButton
import com.example.novaaiagent.ui.components.NovaGlassButton as Button
import androidx.compose.material3.ButtonDefaults
import com.example.novaaiagent.domain.model.AgentLifecycleState
import com.example.novaaiagent.ui.theme.NovaRed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import com.example.novaaiagent.ui.components.NovaGlassIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import com.example.novaaiagent.ui.components.NovaGlassDrawerItem as NavigationDrawerItem
import androidx.compose.material3.OutlinedTextField
import com.example.novaaiagent.ui.components.NovaGlassScaffold as Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.novaaiagent.data.NovaStateHolder
import com.example.novaaiagent.core.ai.LocalInferenceProvider
import com.example.novaaiagent.platform.localai.DirectModelCatalog
import com.example.novaaiagent.feature.localmodels.DirectModelControls
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.AutoAwesome
import com.example.novaaiagent.ui.components.NovaWaterAlertDialog as AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.TextButton
import com.example.novaaiagent.domain.model.AgentRolePreset
import com.example.novaaiagent.domain.model.AppLanguage
import com.example.novaaiagent.domain.model.ConversationSummary
import com.example.novaaiagent.domain.model.ChatMessage
import com.example.novaaiagent.domain.model.MessageFeedback
import com.example.novaaiagent.domain.model.MessageReportReason
import com.example.novaaiagent.domain.model.ReplyQuote
import com.example.novaaiagent.domain.model.NovaSettingsState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.example.novaaiagent.ui.components.NovaFloatingActivityPanel
import com.example.novaaiagent.ui.components.miniMonitorPresentation
import com.example.novaaiagent.ui.components.verifiedPreviewUrl
import com.example.novaaiagent.ui.components.NovaFinalReportCard
import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import com.example.novaaiagent.platform.media.MediaHelper
import com.example.novaaiagent.ui.components.ExpandedLiveViewOverlay
import com.example.novaaiagent.ui.components.MarkdownMessageText
import androidx.compose.material.icons.rounded.Tune

import com.example.novaaiagent.ui.components.novaLiquidGlass
import com.example.novaaiagent.ui.components.NovaGlassDropTrail
import com.example.novaaiagent.ui.components.novaGlassBackdropSource
import com.example.novaaiagent.ui.components.novaGlassPanelMaxHeight
import com.example.novaaiagent.ui.components.rememberNovaGlassBackdrop
import androidx.compose.ui.graphics.Color
import com.example.novaaiagent.ui.components.NovaLogoMark
import com.example.novaaiagent.ui.components.StatusPill
import com.example.novaaiagent.ui.theme.NovaAmber
import com.example.novaaiagent.ui.theme.NovaTeal

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    stateHolder: NovaStateHolder,
    settings: NovaSettingsState,
    onOpenAgent: (String) -> Unit,
    onOpenVoice: () -> Unit,
    onOpenLocalModels: () -> Unit,
    onOpenProviders: () -> Unit = {},
    onOpenTools: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenWebView: () -> Unit,
    onOpenConnections: () -> Unit,
    onOpenCustomize: () -> Unit,
    onOpenNotebook: () -> Unit,
    onOpenReportWeb: (String) -> Unit = { onOpenWebView() }
) {
    val waterMotion = rememberNovaWaterMotion()
    val messages by stateHolder.messages.collectAsStateWithLifecycle()
    val replyTarget by stateHolder.replyTarget.collectAsStateWithLifecycle()
    val conversations by stateHolder.conversations.collectAsStateWithLifecycle()
    val history by stateHolder.history.collectAsStateWithLifecycle()
    val agentState by stateHolder.agentState.collectAsStateWithLifecycle()
    val connectionStatus by stateHolder.connectionStatus.collectAsStateWithLifecycle()
    val totalTokensUsed by stateHolder.totalTokensUsed.collectAsStateWithLifecycle()
    val agentMonitor by stateHolder.liveMonitor.collectAsStateWithLifecycle()
    val chatActivity by stateHolder.chatActivity.collectAsStateWithLifecycle()
    val routedTool by stateHolder.chatToolPlan.collectAsStateWithLifecycle()
    val showAgent = agentState.lifecycle in setOf(AgentLifecycleState.PLANNING, AgentLifecycleState.RUNNING,
        AgentLifecycleState.RETRYING, AgentLifecycleState.WAITING_APPROVAL, AgentLifecycleState.WAITING_USER, AgentLifecycleState.PAUSED)
    val chatMonitor = chatActivity.takeUnless { showAgent }
    val liveMonitor = chatMonitor?.copy(isExpanded = agentMonitor.isExpanded) ?: agentMonitor
    val isSending by stateHolder.isSendingMessage.collectAsStateWithLifecycle()
    val localStatus by stateHolder.localEngineStatus.collectAsStateWithLifecycle()
    val voiceAvailability by stateHolder.voiceAvailability.collectAsStateWithLifecycle()
    val capabilities = stateHolder.chatCapabilities(settings, localStatus.loadedModelName != null, voiceAvailability)
    LaunchedEffect(settings.aiProvider, settings.language) {
        while (true) {
            stateHolder.refreshVoiceDiagnostics()
            kotlinx.coroutines.delay(2000)
        }
    }
    val novaWorking = isSending || agentState.lifecycle in setOf(AgentLifecycleState.PLANNING, AgentLifecycleState.RUNNING, AgentLifecycleState.RETRYING)
    // The mini monitor is a persistent overlay, independent of Agent lifecycle.
    // Keep the user's choice through recomposition, keyboard changes and navigation.
    var showLivePreview by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(liveMonitor.previewHtml, liveMonitor.previewImage) {
        if (liveMonitor.previewImage != null || !liveMonitor.previewHtml.isNullOrBlank()) showLivePreview = true
    }
    val explicitWeb = com.example.novaaiagent.agent.AgentOrchestrator.parseExplicitWebCommand(agentState.userRequest)
    LaunchedEffect(showAgent, explicitWeb?.url, routedTool?.choiceId) {
        if (showAgent && (explicitWeb?.url != null || routedTool != null)) showLivePreview = true
    }
    val haptic = LocalHapticFeedback.current
    val ttsContext = LocalContext.current
    var actionMenuMessageId by remember { mutableStateOf<String?>(null) }
    var selectTextMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var reportMessage by remember { mutableStateOf<ChatMessage?>(null) }
    val ttsController = remember(ttsContext.applicationContext) { MessageTtsController(ttsContext.applicationContext) }
    DisposableEffect(ttsController) { onDispose { ttsController.release() } }
    LaunchedEffect(messages) {
        if (actionMenuMessageId != null && messages.none { it.id == actionMenuMessageId }) actionMenuMessageId = null
        if (selectTextMessage != null && messages.none { it.id == selectTextMessage?.id }) selectTextMessage = null
        if (reportMessage != null && messages.none { it.id == reportMessage?.id }) reportMessage = null
        if (ttsController.speakingMessageId != null && messages.none { it.id == ttsController.speakingMessageId }) ttsController.stop()
    }
    val focusManager = LocalFocusManager.current
    val logoInteraction = remember { MutableInteractionSource() }
    var drawerTarget by remember { mutableStateOf(0f) }
    var drawerDrag by remember { mutableStateOf<Float?>(null) }
    var drawerPage by remember { mutableStateOf("main") }
    var drawerSearch by remember { mutableStateOf(false) }
    var drawerQuery by remember { mutableStateOf("") }
    var drawerFilter by remember { mutableStateOf(NovaConversationFilter.RECENT) }
    var drawerFilterOpen by remember { mutableStateOf(false) }
    fun closeDrawer() {
        focusManager.clearFocus()
        drawerDrag = null
        drawerTarget = 0f
        drawerPage = "main"
        drawerSearch = false
        drawerQuery = ""
        drawerFilterOpen = false
    }
    fun openDrawerPage(page: String) {
        if (page != "main") {
            drawerSearch = false
            drawerQuery = ""
            focusManager.clearFocus()
        }
        drawerPage = page
        drawerDrag = null
        drawerTarget = NOVA_DRAWER_EXPANDED
    }
    var composerTopPx by remember { mutableStateOf(Float.POSITIVE_INFINITY) }
    val context = LocalContext.current
    val scheduler = remember(context) { BackgroundTaskScheduler(context) }
    val scheduledTasks by scheduler.observeScheduledTasks().collectAsStateWithLifecycle(initialValue = emptyList())
    val isFa = settings.language == AppLanguage.FA
    var showScheduleDialog by remember { mutableStateOf(false) }
    var scheduledTitle by remember { mutableStateOf("") }
    var scheduledAtMillis by remember { mutableLongStateOf(System.currentTimeMillis() + 60L * 60L * 1000L) }

    fun saveScheduledReminder() {
        runCatching { scheduler.scheduleReminder(scheduledTitle, scheduledAtMillis) }
            .onSuccess {
                showScheduleDialog = false
                Toast.makeText(context, if (isFa) "یادآور زمان‌بندی شد" else "Reminder scheduled", Toast.LENGTH_SHORT).show()
            }
            .onFailure {
                Toast.makeText(context, it.message ?: "Scheduling failed", Toast.LENGTH_LONG).show()
            }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            saveScheduledReminder()
        } else {
            Toast.makeText(
                context,
                if (isFa) "برای دریافت یادآور، مجوز اعلان را از تنظیمات برنامه فعال کنید." else "Enable notifications in app settings to receive reminders.",
                Toast.LENGTH_LONG
            ).show()
        }
    }
    var inputText by rememberSaveable { mutableStateOf("") }
    val stopCommand = com.example.novaaiagent.core.ai.NovaCoreEngine.isStop(inputText)
    // Dictation updates the draft; Live Voice uses the existing real-time conversation route.
    val dictationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val recognized = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (recognized.isNotBlank()) {
                inputText = listOf(inputText.trimEnd(), recognized)
                    .filter { it.isNotBlank() }.joinToString(" ")
            }
        }
    }
    fun openDictation() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (isFa) "fa-IR" else "en-US")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        try {
            dictationLauncher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, if (isFa) "سرویس تبدیل گفتار به متن در دسترس نیست." else "Speech-to-text service unavailable.", Toast.LENGTH_SHORT).show()
        } catch (_: SecurityException) {
            Toast.makeText(context, if (isFa) "دسترسی تشخیص گفتار مجاز نیست." else "Speech recognition access denied.", Toast.LENGTH_SHORT).show()
        }
    }
    var showQuickTools by rememberSaveable { mutableStateOf(false) }
    var showTopMenu by remember { mutableStateOf(false) }
    fun openRightMenu() {
        focusManager.clearFocus()
        showTopMenu = false
        drawerDrag = null
        drawerTarget = NOVA_DRAWER_COMPACT
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    fun openLeftMenu() {
        if (drawerTarget > 0f || drawerDrag != null) closeDrawer()
        focusManager.clearFocus()
        showTopMenu = true
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val miniMonitor = miniMonitorPresentation(liveMonitor, showLivePreview, keyboardVisible)
    var pendingAttachmentUris by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var pendingCameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    fun addAttachments(uris: List<Uri>) {
        val combined = (pendingAttachmentUris + uris.map { it.toString() }).distinct()
        pendingAttachmentUris = ArrayList(combined.take(MAX_DRAFT_ATTACHMENTS))
        if (combined.size > MAX_DRAFT_ATTACHMENTS) {
            Toast.makeText(context, if (isFa) "حداکثر ۱۲ پیوست در هر پیام" else "Up to 12 attachments per message", Toast.LENGTH_SHORT).show()
        }
    }
    val attachmentDetails by produceState<List<DraftAttachment>>(emptyList(), pendingAttachmentUris, isFa) {
        val snapshot = pendingAttachmentUris.toList()
        value = withContext(Dispatchers.IO) {
            snapshot.map { readDraftAttachment(context, it, isFa) }
        }
    }
    val attachmentsReady = attachmentDetails.map { it.uri } == pendingAttachmentUris

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) pendingCameraUri?.let { addAttachments(listOf(it)) }
        pendingCameraUri = null
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val uri = MediaHelper.createCameraCaptureUri(context)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        } else {
            Toast.makeText(context, if (isFa) "مجوز دوربین رد شد" else "Camera permission denied", Toast.LENGTH_SHORT).show()
        }
    }
    var showRoleDialog by remember { mutableStateOf(false) }
    var lastBackPressMillis by remember { mutableLongStateOf(0L) }

    BackHandler(enabled = !keyboardVisible || showQuickTools || showTopMenu || drawerTarget > 0f || drawerDrag != null || (liveMonitor.isVisible && liveMonitor.isExpanded)) {
        when {
            showQuickTools -> showQuickTools = false
            showTopMenu -> showTopMenu = false
            drawerTarget > 0f || drawerDrag != null -> {
                if (drawerPage != "main") drawerPage = "main"
                else if (drawerSearch) { drawerSearch = false; drawerQuery = ""; focusManager.clearFocus() }
                else closeDrawer()
            }
            liveMonitor.isVisible && liveMonitor.isExpanded -> {
                stateHolder.collapseLiveMonitor()
            }
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBackPressMillis <= 2_000L) {
                    (context as? Activity)?.finish()
                } else {
                    lastBackPressMillis = now
                    val msg = if (isFa) {
                        "برای خروج دوباره دکمه برگشت را بزنید"
                    } else {
                        "Press back again to exit"
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> addAttachments(uris) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> addAttachments(uris) }

    val mediaViewer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                val mime = requireNotNull(context.contentResolver.getType(uri))
                require(mime.startsWith("image/") || mime.startsWith("video/"))
                context.startActivity(Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, mime)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                })
            }.onFailure {
                Toast.makeText(context, if (isFa) "نمایش این فایل روی دستگاه ممکن نیست" else "Cannot view this file on the device", Toast.LENGTH_SHORT).show()
            }
        }
    }

    if (agentState.lifecycle == AgentLifecycleState.WAITING_APPROVAL && (routedTool != null || explicitWeb?.url != null)) {
        AlertDialog(
            onDismissRequest = { stateHolder.cancelAgent() },
            title = { Text(if (isFa) "تأیید اجرای ابزار" else "Approve tool execution") },
            text = { Text(routedTool?.let { plan -> (if (isFa) plan.titleFa else plan.titleEn) +
                (plan.input.params["url"]?.let { "\n$it" } ?: "") } ?: explicitWeb?.url.orEmpty()) },
            confirmButton = {
                TextButton(onClick = stateHolder::approveAgentAction) { Text(if (isFa) "اجرا کن" else "Run") }
            },
            dismissButton = {
                TextButton(onClick = stateHolder::cancelAgent) { Text(if (isFa) "لغو" else "Cancel") }
            }
        )
    }

    if (showScheduleDialog) {
        AlertDialog(
            onDismissRequest = { showScheduleDialog = false },
            title = { Text(if (isFa) "زمان‌بندی یادآور" else "Schedule reminder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = scheduledTitle,
                        onValueChange = { scheduledTitle = it },
                        label = { Text(if (isFa) "عنوان یادآور" else "Reminder title") },
                        singleLine = false,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            val initial = Calendar.getInstance().apply { timeInMillis = scheduledAtMillis }
                            DatePickerDialog(
                                context,
                                { _, year, month, day ->
                                    val chosen = Calendar.getInstance().apply {
                                        timeInMillis = scheduledAtMillis
                                        set(Calendar.YEAR, year)
                                        set(Calendar.MONTH, month)
                                        set(Calendar.DAY_OF_MONTH, day)
                                    }
                                    scheduledAtMillis = chosen.timeInMillis
                                    TimePickerDialog(
                                        context,
                                        { _, hour, minute ->
                                            chosen.set(Calendar.HOUR_OF_DAY, hour)
                                            chosen.set(Calendar.MINUTE, minute)
                                            chosen.set(Calendar.SECOND, 0)
                                            chosen.set(Calendar.MILLISECOND, 0)
                                            scheduledAtMillis = chosen.timeInMillis
                                        },
                                        chosen.get(Calendar.HOUR_OF_DAY),
                                        chosen.get(Calendar.MINUTE),
                                        true
                                    ).show()
                                },
                                initial.get(Calendar.YEAR),
                                initial.get(Calendar.MONTH),
                                initial.get(Calendar.DAY_OF_MONTH)
                            ).show()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Alarm, contentDescription = null)
                        Text(SimpleDateFormat("yyyy/MM/dd  HH:mm", Locale.getDefault()).format(Date(scheduledAtMillis)))
                    }
                    Text(
                        text = if (isFa) "این قابلیت یک یادآور سیستمی در زمان انتخاب‌شده ایجاد می‌کند؛ اجرای خودکار مأموریت هوش مصنوعی نیست." else "This creates a system reminder at the selected time; it does not automatically execute an AI task.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = scheduledTitle.isNotBlank() && scheduledAtMillis > System.currentTimeMillis(),
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            saveScheduledReminder()
                        }
                    }
                ) { Text(if (isFa) "ثبت یادآور" else "Schedule") }
            },
            dismissButton = {
                TextButton(onClick = { showScheduleDialog = false }) {
                    Text(if (isFa) "انصراف" else "Cancel")
                }
            }
        )
    }

    val drawerReveal by animateFloatAsState(
        targetValue = drawerDrag ?: drawerTarget,
        animationSpec = if (drawerDrag != null) androidx.compose.animation.core.snap()
            else androidx.compose.animation.core.spring(dampingRatio = 0.82f, stiffness = 380f),
        label = "main menu horizontal stretch"
    )
    val drawerMoving = drawerTarget > 0f || drawerDrag != null || drawerReveal > 0.005f
    val overflowReveal by animateFloatAsState(
        targetValue = if (showTopMenu) 1f else 0f,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.68f, stiffness = 360f),
        label = "liquid overflow stretch"
    )
    val overflowVisible = showTopMenu || overflowReveal > 0.01f
    // Keep the gesture on the main chat lane, not on the composer, modal windows or an open menu.
    val homeSwipeEnabled = !keyboardVisible && !drawerMoving && !overflowVisible &&
        !showQuickTools && !showRoleDialog && !liveMonitor.isExpanded &&
        actionMenuMessageId == null && selectTextMessage == null && reportMessage == null
    val onHomeMenuSwipe by rememberUpdatedState<(NovaHomeMenu) -> Unit> { menu ->
        when (menu) {
            NovaHomeMenu.RIGHT -> openRightMenu()
            NovaHomeMenu.LEFT -> openLeftMenu()
        }
    }
        val headerHeight = 64.dp
        // This is scrollable content padding, not a smaller chat viewport. At the top
        // the first message stays readable, and scrolling can still pass under the overlay.
        val monitorChromeDp = if (verifiedPreviewUrl(liveMonitor) != null) 66 else 48
        var monitorMeasuredHeight by remember { mutableStateOf(0) }
        val monitorDensity = LocalDensity.current
        val measuredInset = with(monitorDensity) { monitorMeasuredHeight.toDp() }
        // The real measured preview (including the handle) rather than its estimated text height.
        // Still part of scrolling padding: the monitor does not shrink the chat viewport.
        val monitorTopPadding = headerHeight + when {
            !miniMonitor.showHandle -> 8.dp
            monitorMeasuredHeight > 0 -> measuredInset + 8.dp
            miniMonitor.showPreview -> (miniMonitor.previewHeightDp + monitorChromeDp + 48).dp
            else -> 48.dp
        }
        val headerLayoutDirection = LocalLayoutDirection.current
        val chatListState = rememberLazyListState()
        val monitorGlassBackdrop = rememberNovaGlassBackdrop()
        // Follow the bottom anchor when the IME/composer changes the measured viewport,
        // and when a new message arrives. A stable viewport still allows free scrolling.
        LaunchedEffect(messages.lastOrNull()?.id, keyboardVisible) {
            if (messages.none { it.id != "msg-welcome" }) return@LaunchedEffect
            snapshotFlow {
                chatListState.layoutInfo.let { it.viewportSize.height to it.totalItemsCount }
            }.collectLatest { (height, count) ->
                if (height > 0 && count > 0) chatListState.scrollToItem(count - 1)
            }
        }
        val hasScrolled by remember { derivedStateOf { chatListState.firstVisibleItemIndex > 0 || chatListState.firstVisibleItemScrollOffset > 0 } }
        val logoTopPadding by animateDpAsState(if (hasScrolled) 0.dp else 3.dp, label = "floating logo position")
        Box(Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.then(if (showTopMenu || drawerTarget > 0f) Modifier.clearAndSetSemantics {} else Modifier),
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                // No Surface or gesture handler on this header: the gaps stay transparent
                // and the chat underneath receives taps and vertical swipes there.
                Box(Modifier.fillMaxWidth().windowInsetsPadding(TopAppBarDefaults.windowInsets).height(headerHeight)) {
                    IconButton(modifier = Modifier.align(AbsoluteAlignment.CenterRight), onClick = { openRightMenu() }) {
                        Icon(Icons.Rounded.Menu, contentDescription = if (isFa) "منو" else "Menu")
                    }
                    NovaLogoMark(
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = logoTopPadding)
                            .clickable(
                                interactionSource = logoInteraction,
                                indication = null,
                                onClickLabel = if (isFa) "نمایش یا جمع کردن فعالیت نوا" else "Toggle NOVA activity"
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showLivePreview = !showLivePreview
                            },
                        animated = true, active = novaWorking, markSize = 58.dp, showWordmark = false
                    )
                    Box(Modifier.align(AbsoluteAlignment.CenterLeft)) {
                        IconButton(onClick = { openLeftMenu() }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = if (isFa) "گزینه‌ها" else "Options")
                        }
                    }
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    // Reserve only safe system insets in the viewport. The header space
                    // belongs to the scrolling list, not to an opaque fixed band.
                    .padding(PaddingValues(
                        start = padding.calculateStartPadding(headerLayoutDirection),
                        end = padding.calculateEndPadding(headerLayoutDirection),
                        top = (padding.calculateTopPadding() - headerHeight).coerceAtLeast(0.dp),
                        bottom = padding.calculateBottomPadding()
                    ))
                    .consumeWindowInsets(padding)
                    .imePadding()
                    .navigationBarsPadding()
            ) {
                Box(modifier = Modifier.weight(1f).pointerInput(homeSwipeEnabled) {
                    if (!homeSwipeEnabled) return@pointerInput
                    val threshold = 56.dp.toPx()
                    var displacement = 0f
                    // Compose's horizontal touch slop arbitrates with the LazyColumn's
                    // vertical scrolling and nested horizontal consumers.
                    detectHorizontalDragGestures(
                        onDragStart = { displacement = 0f },
                        onHorizontalDrag = { change, amount ->
                            change.consume()
                            displacement += amount
                        },
                        onDragCancel = { displacement = 0f },
                        onDragEnd = {
                            novaHomeMenuForSwipe(displacement, threshold)?.let { onHomeMenuSwipe(it) }
                            displacement = 0f
                        }
                    )
                }) {
                LazyColumn(
                    state = chatListState,
                    // Record only the chat content behind the mini monitor; never record the monitor into itself.
                    modifier = Modifier.fillMaxSize().novaGlassBackdropSource(monitorGlassBackdrop, miniMonitor.showPreview),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = monitorTopPadding, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (messages.none { it.id != "msg-welcome" }) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 24.dp, bottom = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // The fixed header is the only crystal in the chat viewport.
                                Text(
                                    text = if (novaWorking) (if (isFa) "نوا در حال فعالیت است" else "NOVA is working") else (if (isFa) "دستیار هوشمند شما آماده‌به‌کار است" else "Your personal AI agent is standing by"),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                StatusPill(
                                    text = if (novaWorking) (if (isFa) "در حال فعالیت" else "Working") else (if (isFa) "آماده‌به‌کار" else "Standing by"),
                                    containerColor = NovaTeal.copy(alpha = 0.14f),
                                    contentColor = NovaTeal
                                )

                            }
                        }
                        item {
                            val active = agentState.lifecycle == AgentLifecycleState.PLANNING ||
                                agentState.lifecycle == AgentLifecycleState.RUNNING ||
                                agentState.lifecycle == AgentLifecycleState.RETRYING ||
                                agentState.lifecycle == AgentLifecycleState.WAITING_APPROVAL ||
                                agentState.lifecycle == AgentLifecycleState.WAITING_USER ||
                                agentState.lifecycle == AgentLifecycleState.PAUSED
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isFa) "فعالیت‌های پیش‌رو" else "Upcoming",
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    text = if (active) (if (isFa) "مأموریت فعال" else "Active task")
                                        else (if (isFa) "وضعیت ایجنت" else "Agent status"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                color = Color.Transparent,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier.fillMaxWidth().novaWaterPanel(seed = 24)
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Psychology,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(28.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(
                                                text = if (active) agentState.userRequest.ifBlank {
                                                    if (isFa) "مأموریت فعال NOVA" else "Active NOVA task"
                                                } else if (isFa) "شروع مأموریت جدید با NOVA" else "Start a new NOVA task",
                                                style = MaterialTheme.typography.titleMedium,
                                                maxLines = 2
                                            )
                                            Text(
                                                text = if (active) {
                                                    if (isFa) "وضعیت: ${agentState.lifecycle.name}" else "Status: ${agentState.lifecycle.name}"
                                                } else if (isFa) "برای تحقیق، بررسی و انجام کارها" else "Research, review, and get tasks done",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (!active) {
                                            IconButton(onClick = { onOpenAgent("") }) {
                                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = if (isFa) "شروع مأموریت" else "Start task")
                                            }
                                        }
                                    }
                                    if (active) {
                                        Text(
                                            text = if (isFa) agentState.statusNoteFa else agentState.statusNoteEn,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (agentState.lifecycle == AgentLifecycleState.PAUSED) {
                                                Button(
                                                    onClick = { stateHolder.resumeAgent() },
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                                    Text(if (isFa) "ادامه" else "Resume")
                                                }
                                            } else {
                                                OutlinedButton(
                                                    onClick = { stateHolder.pauseAgent() },
                                                    enabled = agentState.lifecycle == AgentLifecycleState.RUNNING ||
                                                        agentState.lifecycle == AgentLifecycleState.PLANNING ||
                                                        agentState.lifecycle == AgentLifecycleState.RETRYING,
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Icon(Icons.Rounded.Pause, contentDescription = null)
                                                    Text(if (isFa) "مکث" else "Pause")
                                                }
                                            }
                                            Button(
                                                onClick = { stateHolder.cancelAgent() },
                                                colors = ButtonDefaults.buttonColors(containerColor = NovaRed),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Rounded.Stop, contentDescription = null)
                                                Text(if (isFa) "توقف" else "Stop")
                                            }
                                        }
                                        TextButton(onClick = { onOpenAgent("") }) {
                                            Text(if (isFa) "مشاهده جزئیات مأموریت" else "View task details")
                                        }
                                    } else {
                                        Text(
                                            text = if (isFa) "برای ساخت و اجرای یک مأموریت جدید انتخاب کن." else "Open the agent workspace to create and run a task.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    scheduledTitle = ""
                                    scheduledAtMillis = System.currentTimeMillis() + 60L * 60L * 1000L
                                    showScheduleDialog = true
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Alarm, contentDescription = null)
                                Text(if (isFa) "زمان‌بندی یادآور جدید" else "Schedule a reminder")
                            }
                            if (scheduledTasks.isNotEmpty()) {
                                Text(
                                    text = if (isFa) "یادآورهای زمان‌بندی‌شده" else "Scheduled reminders",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                scheduledTasks.forEach { task ->
                                    Surface(
                                        color = Color.Transparent,
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                        shape = RoundedCornerShape(18.dp),
                                        modifier = Modifier.fillMaxWidth().novaWaterPanel(seed = 18)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(Icons.Rounded.Alarm, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Text(task.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                                                Text(
                                                    SimpleDateFormat("yyyy/MM/dd  HH:mm", Locale.getDefault()).format(Date(task.runAtMillis)),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            IconButton(onClick = {
                                                scheduler.cancelScheduledTask(task.id)
                                                Toast.makeText(context, if (isFa) "یادآور لغو شد" else "Reminder cancelled", Toast.LENGTH_SHORT).show()
                                            }) {
                                                Icon(Icons.Rounded.Delete, contentDescription = if (isFa) "لغو یادآور" else "Cancel reminder")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isFa) "فعالیت‌های قبلی" else "Earlier",
                                    style = MaterialTheme.typography.titleLarge
                                )
                                TextButton(onClick = onOpenHistory) {
                                    Text(if (isFa) "همه" else "View all")
                                }
                            }
                        }
                        if (history.isEmpty()) {
                            item {
                                Text(
                                    text = if (isFa) "هنوز فعالیتی ثبت نشده است. اولین دستور را از کادر پایین وارد کن." else "No activity yet. Start with a prompt below.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 12.dp)
                                )
                            }
                        } else {
                            items(history.take(8), key = { "activity-" + it.id }) { record ->
                                Surface(
                                    color = Color.Transparent,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    shape = RoundedCornerShape(22.dp),
                                    modifier = Modifier
                                        .fillMaxWidth().novaWaterPanel(seed = 22)
                                        .clickable { onOpenHistory() }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 17.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        Icon(
                                            if (record.type.name == "AGENT") Icons.Rounded.Psychology else Icons.Rounded.History,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(25.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(
                                                text = record.title,
                                                style = MaterialTheme.typography.titleMedium,
                                                maxLines = 2
                                            )
                                            Text(
                                                text = record.timestamp + " • " + record.status.name,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Icon(
                                            Icons.AutoMirrored.Rounded.Send,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                    items(items = messages, key = { message: ChatMessage -> message.id }) { message: ChatMessage ->
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ChatBubble(
                                message = message,
                                waterMotion = waterMotion,
                                isFa = isFa,
                                isSpeaking = ttsController.speakingMessageId == message.id,
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    actionMenuMessageId = message.id
                                }
                            )
                            if (!message.isUser &&
                                settings.aiProvider == "local_mediapipe" &&
                                localStatus.loadedModelName == null &&
                                LocalInferenceProvider.hasSetupNotice(message.text)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().absolutePadding(
                                        left = if (isFa) 44.dp else 0.dp,
                                        right = if (isFa) 0.dp else 44.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    DirectModelControls(
                                        stateHolder = stateHolder,
                                        spec = requireNotNull(DirectModelCatalog.find(DirectModelCatalog.RECOMMENDED_ID)),
                                        isFa = isFa,
                                        allowDelete = false,
                                        downloadWaterSurface = Modifier.novaLivingWater(waterMotion, seed = 307)
                                    )
                                    TextButton(onClick = onOpenLocalModels, modifier = Modifier.fillMaxWidth()) {
                                        Text(if (isFa) "مدل‌های آفلاین دیگر" else "Other offline models")
                                    }
                                }
                            }
                            message.reportUrl?.let { url ->
                                NovaFinalReportCard(url, message.reportHtml, message.reportImage, isFa, onOpenBrowser = { onOpenReportWeb(url) })
                            }
                        }
                    }
                    // A separate end anchor also works when the last answer is taller than the viewport.
                    item(key = "nova-chat-end-anchor") { Spacer(Modifier.height(1.dp)) }
                }
                if (miniMonitor.showHandle) {
                    NovaFloatingActivityPanel(
                        monitor = liveMonitor,
                        isFa = isFa,
                        previewExpanded = miniMonitor.showPreview,
                        previewHeight = miniMonitor.previewHeightDp.dp,
                        processingMessage = isSending && !showAgent,
                        onOpenPage = onOpenReportWeb,
                        backdrop = monitorGlassBackdrop,
                        statusWaterSurface = Modifier.novaLivingWater(waterMotion, seed = 311),
                        onToggle = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showLivePreview = !showLivePreview
                        },
                        onDetails = {
                            focusManager.clearFocus()
                            stateHolder.openLiveMonitor()
                            stateHolder.toggleLiveMonitorExpanded()
                        },
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = headerHeight)
                            .onSizeChanged { monitorMeasuredHeight = it.height }
                    )
                }
                }

                if (!capabilities.text || (settings.aiProvider == "local_mediapipe" && localStatus.loadedModelName == null)) {
                    Text(
                        text = if (!capabilities.text) {
                            if (isFa) "ایجنت انتخاب‌شده آماده نیست؛ تنظیمات اتصال را بررسی کنید." else "Selected agent unavailable; check connection settings."
                        } else {
                            if (isFa) "نوا کور آفلاین • حالت پایه: باتری، دستگاه، شبکه" else "Offline NOVA Core • Basic: battery, device, network"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 2.dp)
                            .novaLivingWater(waterMotion, seed = 91).padding(horizontal = 13.dp, vertical = 9.dp)
                    )
                }
                replyTarget?.let { target ->
                    ReplyQuoteComposerChip(target, isFa, waterMotion, { stateHolder.clearReplyTarget() },
                        Modifier.padding(horizontal = if (keyboardVisible) 10.dp else 24.dp, vertical = 2.dp))
                }
                NovaChatComposer(
                    waterMotion = waterMotion,
                    modifier = Modifier.onGloballyPositioned { composerTopPx = it.positionInRoot().y },
                    inputText = inputText,
                    onInputChange = { inputText = it },
                    keyboardVisible = keyboardVisible,
                    attachmentUris = pendingAttachmentUris,
                    attachments = attachmentDetails,
                    attachmentsReady = attachmentsReady,
                    textEnabled = capabilities.text && (!isSending || stopCommand),
                    dictationEnabled = capabilities.dictation,
                    liveVoiceEnabled = capabilities.liveVoice && !isSending,
                    isFa = isFa,
                    onAdd = { showQuickTools = true },
                    onRemove = { uri ->
                        pendingAttachmentUris = ArrayList(pendingAttachmentUris.filterNot { it == uri })
                    },
                    onDictation = { openDictation() },
                    onLiveVoice = onOpenVoice,
                    onSend = {
                        if (capabilities.text && (!isSending || stopCommand) && attachmentsReady && inputText.isNotBlank() && pendingAttachmentUris.isEmpty()) {
                            val label = attachmentDetails.takeIf { it.isNotEmpty() }?.joinToString(" • ") { it.name }
                            stateHolder.sendUserMessage(inputText, label)
                            inputText = ""
                            pendingAttachmentUris = arrayListOf()
                        }
                    }
                )
            }
        }
        // Both menus keep the same Compose overlay and use the resting liquid material.
        if (overflowVisible) {
            val reveal = overflowReveal.coerceIn(0f, 1.05f)
            val density = LocalDensity.current
            var overflowTopPx by remember { mutableStateOf(0f) }
            val dismissInteraction = remember { MutableInteractionSource() }
            Box(
                Modifier.fillMaxSize().clickable(
                    interactionSource = dismissInteraction, indication = null,
                    onClickLabel = if (isFa) "بستن گزینه‌ها" else "Close options",
                    onClick = { showTopMenu = false }
                )
            )
            BoxWithConstraints(
                Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 10.dp)
                    .onGloballyPositioned { overflowTopPx = it.positionInRoot().y }
            ) {
                val topGap = (maxHeight * 0.12f).coerceAtMost(76.dp)
                val composerTop = with(density) { (composerTopPx - overflowTopPx).toDp().value }
                // The focused search is a modal drawer: reserve the full safe height
                // instead of shrinking its result list above the inactive chat composer.
                val panelHeight = if (drawerSearch && drawerPage == "main")
                    (maxHeight - topGap - 10.dp).coerceAtLeast(0.dp)
                else novaGlassPanelMaxHeight(maxHeight.value, topGap.value, composerTop, 12f).dp
                val menuTitle = if (isFa) "گزینه‌های نوا" else "NOVA options"
                NovaGlassDropTrail(reveal, Modifier.align(AbsoluteAlignment.TopLeft)
                    .absolutePadding(left = 16.dp, top = (topGap - 18.dp).coerceAtLeast(0.dp)))
                Column(
                    Modifier.align(AbsoluteAlignment.TopLeft).padding(top = topGap)
                        .widthIn(max = 320.dp).fillMaxWidth(0.68f).heightIn(max = panelHeight)
                        .graphicsLayer {
                            scaleX = 0.30f + 0.70f * reveal
                            scaleY = 0.10f + 0.90f * reveal
                            alpha = (reveal * 1.7f).coerceIn(0f, 1f)
                            transformOrigin = TransformOrigin(0f, 0f)
                        }
                        .novaWaterPanel(seed = 319, contrast = true)
                        .semantics { paneTitle = menuTitle }
                        .padding(horizontal = 14.dp, vertical = 16.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    DropdownMenuItem(text = { Text(if (isFa) "مرورگر داخلی" else "WebView") },
                        leadingIcon = { Icon(Icons.Rounded.Language, contentDescription = null) },
                        onClick = { showTopMenu = false; onOpenWebView() })
                    DropdownMenuItem(text = { Text(if (isFa) "فضای Agent" else "Agent Work") },
                        leadingIcon = { Icon(Icons.Rounded.Psychology, contentDescription = null) },
                        onClick = { showTopMenu = false; onOpenAgent("") })
                    DropdownMenuItem(text = { Text(if (isFa) "اتصالات" else "Connections") },
                        leadingIcon = { Icon(Icons.Rounded.Tune, contentDescription = null) },
                        onClick = { showTopMenu = false; onOpenConnections() })
                    DropdownMenuItem(text = { Text(if (isFa) "نقش Agent" else "Agent role") },
                        leadingIcon = { Icon(Icons.Rounded.Psychology, contentDescription = null) },
                        onClick = { showTopMenu = false; showRoleDialog = true })
                    DropdownMenuItem(text = { Text(if (isFa) "تنظیمات" else "Settings") },
                        leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                        onClick = { showTopMenu = false; onOpenSettings() })
                    HorizontalDivider(modifier = Modifier.padding(vertical = 3.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    DropdownMenuItem(
                        text = { Text("${settings.selectedModel} • ${totalTokensUsed} tok",
                            style = MaterialTheme.typography.bodySmall) },
                        onClick = { showTopMenu = false; onOpenProviders() }
                    )
                    DropdownMenuItem(text = { Text(if (isFa) connectionStatus.labelFa else connectionStatus.labelEn,
                        style = MaterialTheme.typography.labelMedium) },
                        onClick = { showTopMenu = false; onOpenProviders() })
                }
            }
        }
        // The main navigation alone has three anchors: closed, icon rail and expanded.
        // Horizontal drag belongs to the glass panel; vertical scrolling remains independent.
        if (drawerMoving) {
            val dismissInteraction = remember { MutableInteractionSource() }
            Box(Modifier.fillMaxSize().clickable(
                interactionSource = dismissInteraction, indication = null,
                onClickLabel = if (isFa) "بستن منو" else "Close menu",
                onClick = { closeDrawer() }
            ))
            val density = LocalDensity.current
            var paneTopPx by remember { mutableStateOf(0f) }
            val scroll = rememberScrollState()
            LaunchedEffect(drawerPage, drawerSearch) { scroll.scrollTo(0) }
            val thumbColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.33f)
            BoxWithConstraints(
                Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
                    .onGloballyPositioned { paneTopPx = it.positionInRoot().y }
            ) {
                val topGap = (maxHeight * 0.12f).coerceAtMost(76.dp)
                val composerTop = with(density) { (composerTopPx - paneTopPx).toDp().value }
                val panelHeight = novaGlassPanelMaxHeight(maxHeight.value, topGap.value, composerTop, 12f).dp
                // Retain the former 400 dp tablet bound and 10 dp edge clearance.
                val dragExtent = minOf(maxWidth, (maxWidth - 10.dp).coerceAtLeast(0.dp) / NOVA_DRAWER_EXPANDED,
                    400.dp / NOVA_DRAWER_EXPANDED)
                val dragExtentPx = with(density) { dragExtent.toPx() }.coerceAtLeast(1f)
                val reveal = drawerReveal.coerceIn(0f, NOVA_DRAWER_EXPANDED)
                val animatedReveal by rememberUpdatedState(reveal)
                val width = (dragExtent * reveal).coerceAtLeast(if (drawerDrag != null) 1.dp else 0.dp)
                val labelAlpha = ((reveal - NOVA_DRAWER_COMPACT) / 0.32f).coerceIn(0f, 1f)
                val panelTitle = if (isFa) "منوی اصلی نوا" else "NOVA navigation"
                val expandLabel = if (isFa) "باز کردن کامل منو" else "Expand menu"
                val collapseLabel = if (isFa) "جمع کردن منو" else "Collapse menu"
                NovaGlassDropTrail((reveal / NOVA_DRAWER_COMPACT).coerceIn(0f, 1f), Modifier.align(AbsoluteAlignment.TopRight)
                    .absolutePadding(right = 16.dp, top = (topGap - 18.dp).coerceAtLeast(0.dp)))
                if (width > 0.dp && panelHeight > 0.dp) {
                    // The marked compact rail gets the same water material as chat.
                    // Expanded navigation uses the same water optics with a readable resting body.
                    val compactRail = labelAlpha < 0.9f
                    val drawerMaterial = if (compactRail) Modifier.novaLivingWater(waterMotion, seed = 317)
                        else Modifier.novaWaterPanel(seed = 317, contrast = true)
                    Column(
                        modifier = Modifier.align(AbsoluteAlignment.TopRight).absolutePadding(right = 10.dp, top = topGap)
                            .width(width).height(panelHeight)
                            .then(drawerMaterial)
                            .semantics {
                                paneTitle = panelTitle
                                customActions = listOf(
                                    CustomAccessibilityAction(expandLabel) {
                                        drawerDrag = null
                                        drawerTarget = NOVA_DRAWER_EXPANDED
                                        true
                                    },
                                    CustomAccessibilityAction(collapseLabel) {
                                        drawerDrag = null
                                        drawerTarget = NOVA_DRAWER_COMPACT
                                        true
                                    }
                                )
                            }
                            .pointerInput(dragExtentPx) {
                                detectHorizontalDragGestures(
                                    onDragStart = { drawerDrag = animatedReveal },
                                    onHorizontalDrag = { change, amount ->
                                        change.consume()
                                        drawerDrag = ((drawerDrag ?: animatedReveal) -
                                            amount / dragExtentPx)
                                            .coerceIn(0f, NOVA_DRAWER_EXPANDED)
                                    },
                                    onDragEnd = {
                                        val next = novaDrawerSettle(drawerDrag ?: animatedReveal)
                                        if (next != drawerTarget) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (next == 0f) closeDrawer() else {
                                            drawerTarget = next
                                            drawerDrag = null
                                        }
                                    },
                                    onDragCancel = { drawerDrag = null }
                                )
                            }
                            .padding(horizontal = if (compactRail) 0.dp else 8.dp,
                                vertical = if (compactRail) 14.dp else 16.dp)
                            .drawWithContent {
                                drawContent()
                                // Short inward-edge grip; when expanded, it becomes the existing scroll indicator.
                                val lineWidth = 2.dp.toPx()
                                val x = (if (compactRail) 8.dp else 2.dp).toPx()
                                val thumbHeight = if (labelAlpha >= 0.99f && scroll.maxValue > 0 && scroll.maxValue != Int.MAX_VALUE) {
                                    (size.height * size.height / (size.height + scroll.maxValue.toFloat()))
                                        .coerceIn(minOf(20.dp.toPx(), size.height), size.height)
                                } else minOf(28.dp.toPx(), size.height)
                                val y = if (labelAlpha >= 0.99f && scroll.maxValue > 0 && scroll.maxValue != Int.MAX_VALUE) {
                                    (size.height - thumbHeight) * scroll.value.toFloat() / scroll.maxValue.toFloat()
                                } else (size.height - thumbHeight) / 2f
                                if (size.width > x + lineWidth + 2.dp.toPx() && size.height > 0f) {
                                    drawRoundRect(thumbColor, topLeft = Offset(x, y), size = Size(lineWidth, thumbHeight), cornerRadius = CornerRadius(lineWidth))
                                }
                            },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val full = labelAlpha >= 0.9f
                        if (full) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (drawerPage != "main") {
                                    IconButton(onClick = { drawerPage = "main"; focusManager.clearFocus() }) {
                                        Icon(Icons.Rounded.ArrowBack, if (isFa) "بازگشت" else "Back")
                                    }
                                }
                                Text(if (drawerPage == "main") "NOVA" else when (drawerPage) {
                                    "legacy" -> if (isFa) "امکانات پیشین" else "Previous features"
                                    "library" -> if (isFa) "کتابخانه" else "Library"
                                    "images" -> if (isFa) "تصاویر" else "Images"
                                    "videos" -> if (isFa) "ویدئوها" else "Videos"
                                    else -> if (isFa) "زمان‌بندی" else "Scheduled"
                                }, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (drawerPage == "main") {
                                    IconButton(onClick = {
                                        drawerSearch = !drawerSearch
                                        drawerFilterOpen = false
                                        if (!drawerSearch) { drawerQuery = ""; focusManager.clearFocus() }
                                    }) { Icon(Icons.Rounded.Search, if (isFa) "جستجوی گفتگوها" else "Search chats") }
                                }
                                IconButton(onClick = { closeDrawer() }) { Icon(Icons.Rounded.Close, if (isFa) "بستن منو" else "Close menu") }
                            }
                        } else {
                            NovaCompactDrawerButton(Icons.Rounded.Search,
                                if (isFa) "جستجوی گفتگوها" else "Search chats") {
                                openDrawerPage("main"); drawerSearch = true; drawerFilterOpen = false
                            }
                        }
                        val searchingDrawer = full && drawerPage == "main" && drawerSearch
                        if (searchingDrawer) {
                            val searchFocus = remember { FocusRequester() }
                            val keyboard = LocalSoftwareKeyboardController.current
                            OutlinedTextField(
                                drawerQuery, { drawerQuery = it.take(500) }, singleLine = true,
                                label = { Text(if (isFa) "جستجو در گفتگوها" else "Search conversations") },
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)
                                    .focusRequester(searchFocus),
                                trailingIcon = {
                                    if (drawerQuery.isNotEmpty()) IconButton(onClick = { drawerQuery = "" }) {
                                        Icon(Icons.Rounded.Close, if (isFa) "پاک کردن جستجو" else "Clear search")
                                    }
                                }
                            )
                            LaunchedEffect(searchFocus) {
                                searchFocus.requestFocus()
                                keyboard?.show()
                            }
                        }
                        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll)) {
                            if (searchingDrawer) {
                                val term = drawerQuery.trim()
                                val matchState by produceState<Pair<String, Set<String>>?>(null, term) {
                                    value = null
                                    if (term.isNotEmpty()) {
                                        kotlinx.coroutines.delay(180)
                                        try {
                                            stateHolder.observeConversationMessageMatches(term).collect { ids ->
                                                value = term to ids.toSet()
                                            }
                                        } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                            throw cancelled
                                        } catch (_: Exception) {
                                            // Keep title/preview search usable if local message search is unavailable.
                                            value = term to emptySet()
                                        }
                                    }
                                }
                                val messageIds = matchState?.takeIf { it.first == term }?.second.orEmpty()
                                val filtered = remember(conversations, term, messageIds) {
                                    novaDrawerFilterConversations(conversations, term,
                                        NovaConversationFilter.RECENT, messageIds)
                                }
                                if (term.isNotEmpty() && matchState?.first != term) {
                                    Text(if (isFa) "در حال جستجو…" else "Searching…", Modifier.padding(12.dp),
                                        style = MaterialTheme.typography.bodySmall)
                                } else if (filtered.isEmpty()) {
                                    Text(if (isFa) "گفتگویی یافت نشد" else "No conversations found", Modifier.padding(12.dp))
                                }
                                filtered.forEach { conv ->
                                    NavigationDrawerItem(
                                        label = { Text(conv.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        selected = false,
                                        onClick = { closeDrawer(); stateHolder.selectConversation(conv.id) }
                                    )
                                }
                            } else when (drawerPage) {
                                "legacy" -> {
                                    NovaSlidingDrawerItem(
                                        label = if (isFa) "مکالمه صوتی زنده" else "Live Voice",
                                        icon = Icons.Rounded.GraphicEq,
                                        labelAlpha = labelAlpha,
                                        onClick = {
                                            if (capabilities.liveVoice) {
                                                closeDrawer()
                                                onOpenVoice()
                                            } else {
                                                Toast.makeText(context, if (isFa) "مکالمه صوتی برای مدل فعلی در دسترس نیست." else "Live voice is unavailable for this model.", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    )
                                    NovaSlidingDrawerItem(
                                        label = if (isFa) "ابزارها" else "Tools",
                                        icon = Icons.Rounded.Build,
                                        labelAlpha = labelAlpha,
                                        onClick = {
                                            closeDrawer()
                                            onOpenTools()
                                        }
                                    )
                                    NovaSlidingDrawerItem(
                                        label = if (isFa) "حافظه" else "Memory",
                                        icon = Icons.Rounded.Memory,
                                        labelAlpha = labelAlpha,
                                        onClick = {
                                            closeDrawer()
                                            onOpenMemory()
                                        }
                                    )
                                    NovaSlidingDrawerItem(
                                        label = if (isFa) "تاریخچه فعالیت‌ها" else "Activity History",
                                        icon = Icons.Rounded.History,
                                        labelAlpha = labelAlpha,
                                        onClick = {
                                            closeDrawer()
                                            onOpenHistory()
                                        }
                                    )
                                    NovaSlidingDrawerItem(
                                        label = if (isFa) "مدل‌های آفلاین" else "Offline Models",
                                        icon = Icons.Rounded.CloudOff,
                                        labelAlpha = labelAlpha,
                                        onClick = {
                                            closeDrawer()
                                            onOpenLocalModels()
                                        }
                                    )
                                    NovaSlidingDrawerItem(
                                        icon = Icons.Rounded.Tune,
                                        label = if (isFa) "ارائه‌دهندگان (${com.example.novaaiagent.core.ai.ProviderCatalog.entries.size} سرویس)" else "Providers (${com.example.novaaiagent.core.ai.ProviderCatalog.entries.size})",
                                        labelAlpha = labelAlpha,
                                        onClick = {
                                            closeDrawer()
                                            onOpenProviders()
                                        }
                                    )
                                    NovaSlidingDrawerItem(
                                        label = if (isFa) "مرورگر داخلی" else "WebView",
                                        icon = Icons.Rounded.Language,
                                        labelAlpha = labelAlpha,
                                        onClick = { closeDrawer(); onOpenWebView() }
                                    )
                                    NovaSlidingDrawerItem(
                                        label = if (isFa) "اتصالات" else "Connections",
                                        icon = Icons.Rounded.Tune,
                                        labelAlpha = labelAlpha,
                                        onClick = { closeDrawer(); onOpenConnections() }
                                    )
            
                                }
                                "library" -> {
                                    NovaSlidingDrawerItem(if (isFa) "مدل‌های آفلاین" else "Offline models", Icons.Rounded.CloudOff, labelAlpha) { closeDrawer(); onOpenLocalModels() }
                                    NovaSlidingDrawerItem(if (isFa) "حافظه" else "Memory", Icons.Rounded.Memory, labelAlpha) { closeDrawer(); onOpenMemory() }
                                    NovaSlidingDrawerItem(if (isFa) "تاریخچه فعالیت‌ها" else "Activity history", Icons.Rounded.History, labelAlpha) { closeDrawer(); onOpenHistory() }
                                    NovaSlidingDrawerItem(if (isFa) "تصاویر" else "Images", Icons.Rounded.Image, labelAlpha) { openDrawerPage("images") }
                                    NovaSlidingDrawerItem(if (isFa) "ویدئوها" else "Videos", Icons.Rounded.Videocam, labelAlpha) { openDrawerPage("videos") }
                                    if (capabilities.fileInput) {
                                        NovaSlidingDrawerItem(if (isFa) "انتخاب فایل برای چت" else "Choose file for chat", Icons.Rounded.AttachFile, labelAlpha) { closeDrawer(); filePicker.launch(arrayOf("*/*")) }
                                    }
                                }
                                "images", "videos" -> {
                                    val images = drawerPage == "images"
                                    NovaSlidingDrawerItem(
                                        if (images) { if (isFa) "نمایش تصویر از گوشی" else "View device image" }
                                        else { if (isFa) "پخش ویدئو از گوشی" else "Play device video" },
                                        if (images) Icons.Rounded.Image else Icons.Rounded.Videocam, labelAlpha
                                    ) { closeDrawer(); mediaViewer.launch(arrayOf(if (images) "image/*" else "video/*")) }
                                    if (images && capabilities.imageInput) {
                                        NovaSlidingDrawerItem(if (isFa) "افزودن تصویر به چت" else "Attach image to chat", Icons.Rounded.AttachFile, labelAlpha) { closeDrawer(); imagePicker.launch(arrayOf("image/*")) }
                                    }
                                    if (full) Text(
                                        if (isFa) "ساخت رسانه به موتور اختصاصی سازگار نیاز دارد." else "Media creation requires a compatible dedicated engine.",
                                        Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall
                                    )
                                    NovaSlidingDrawerItem(if (isFa) "تنظیم ارائه‌دهندگان" else "Configure providers", Icons.Rounded.Tune, labelAlpha) { closeDrawer(); onOpenProviders() }
                                }
                                "scheduled" -> {
                                    NovaSlidingDrawerItem(if (isFa) "یادآور جدید" else "New reminder", Icons.Rounded.Add, labelAlpha) { closeDrawer(); scheduledTitle = ""; scheduledAtMillis = System.currentTimeMillis() + 3600000L; showScheduleDialog = true }
                                    if (full) {
                                        if (scheduledTasks.isEmpty()) Text(if (isFa) "یادآوری ثبت نشده" else "No scheduled reminders", Modifier.padding(12.dp))
                                        scheduledTasks.forEach { task ->
                                            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
                                                Text(task.title, style = MaterialTheme.typography.bodyMedium)
                                                Text(SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault()).format(Date(task.runAtMillis)), style = MaterialTheme.typography.bodySmall)
                                                TextButton(onClick = { scheduler.cancelScheduledTask(task.id) }) {
                                                    Text(if (isFa) "لغو یادآور" else "Cancel reminder")
                                                }
                                            }
                                        }
                                    }
                                }
                                else -> {
                                    NovaSlidingDrawerItem(if (isFa) "فضای کاری Agent" else "Agent workspace", Icons.Rounded.Psychology, labelAlpha) { closeDrawer(); onOpenAgent(inputText) }
                                    NovaSlidingDrawerItem(if (isFa) "کتابخانه" else "Library", Icons.Rounded.Folder, labelAlpha) { openDrawerPage("library") }
                                    NovaSlidingDrawerItem(if (isFa) "تصاویر" else "Images", Icons.Rounded.Image, labelAlpha) { openDrawerPage("images") }
                                    NovaSlidingDrawerItem(if (isFa) "زمان‌بندی" else "Scheduled", Icons.Rounded.Alarm, labelAlpha) { openDrawerPage("scheduled") }
                                    NovaSlidingDrawerItem(if (isFa) "شخصی‌سازی" else "Customize", Icons.Rounded.Tune, labelAlpha) { closeDrawer(); onOpenCustomize() }
                                    NovaSlidingDrawerItem(if (isFa) "ویدئوها" else "Videos", Icons.Rounded.Videocam, labelAlpha) { openDrawerPage("videos") }
                                    NovaSlidingDrawerItem(if (isFa) "امکانات پیشین NOVA" else "Previous NOVA features", Icons.Rounded.Build, labelAlpha) { openDrawerPage("legacy") }
                                    if (full) {
                                        HorizontalDivider(Modifier.padding(vertical = 8.dp))
                                        Text(if (isFa) "دفترچه" else "Notebook", Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.labelMedium)
                                    }
                                    NovaSlidingDrawerItem(if (isFa) "دفترچه جدید" else "New notebook", Icons.Rounded.Edit, labelAlpha) { closeDrawer(); onOpenNotebook() }
                                    if (full) {
                                        HorizontalDivider(Modifier.padding(vertical = 8.dp))
                                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text(if (isFa) "گفتگوها" else "Conversations", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                                            IconButton(onClick = { drawerFilterOpen = !drawerFilterOpen }) {
                                                Icon(Icons.Rounded.FilterList, if (isFa) "فیلتر گفتگوها" else "Filter conversations")
                                            }
                                        }
                                        if (drawerFilterOpen) {
                                            NovaConversationFilter.entries.forEach { option ->
                                                TextButton(onClick = { drawerFilter = option; drawerFilterOpen = false }) {
                                                    Text((if (drawerFilter == option) "✓ " else "") + when (option) {
                                                        NovaConversationFilter.RECENT -> if (isFa) "همه (جدیدترین)" else "All (recent)"
                                                        NovaConversationFilter.ALPHABETICAL -> if (isFa) "ترتیب الفبایی" else "Alphabetical"
                                                        NovaConversationFilter.WITH_PREVIEW -> if (isFa) "دارای پیش‌نمایش" else "With preview"
                                                    })
                                                }
                                            }
                                        }
                                        val filtered = remember(conversations, drawerQuery, drawerFilter) {
                                            novaDrawerFilterConversations(conversations, drawerQuery, drawerFilter)
                                        }
                                        if (filtered.isEmpty()) Text(if (isFa) "گفتگویی یافت نشد" else "No conversations found", Modifier.padding(12.dp))
                                        filtered.forEach { conv ->
                                            NavigationDrawerItem(label = { Text(conv.title, maxLines = 1, overflow = TextOverflow.Ellipsis) }, selected = false,
                                                onClick = { closeDrawer(); stateHolder.selectConversation(conv.id) })
                                        }
                                    }
                                }
                            }
                        }
                        if (full && !searchingDrawer) {
                            HorizontalDivider(Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { closeDrawer(); onOpenSettings() }) {
                                        Icon(Icons.Rounded.Settings, if (isFa) "تنظیمات" else "Settings")
                                    }
                                    Spacer(Modifier.weight(1f))
                                    Button(onClick = { stateHolder.startNewConversation(); closeDrawer() }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (isFa) "چت جدید" else "New chat", maxLines = 1)
                                    }
                                }
                            }
                        } else if (!full) {
                            NovaCompactDrawerButton(Icons.Rounded.Settings,
                                if (isFa) "تنظیمات" else "Settings") { closeDrawer(); onOpenSettings() }
                            NovaCompactDrawerButton(Icons.Rounded.Add,
                                if (isFa) "چت جدید" else "New chat") { stateHolder.startNewConversation(); closeDrawer() }
                        }
                    }
                }
            }
        }
        }

    if (showQuickTools) {
        fun mediaNotice() {
            showQuickTools = false
            Toast.makeText(context, if (isFa) "تولید رسانه هنوز به سرویس اختصاصی نیاز دارد." else "Media generation requires a dedicated integration.", Toast.LENGTH_LONG).show()
            onOpenProviders()
        }
        NovaQuickTools(
            isFa = isFa, memoryEnabled = settings.memoryEnabled, capabilities = capabilities,
            onDismiss = { showQuickTools = false },
            onPhoto = { showQuickTools = false; imagePicker.launch(arrayOf("image/*")) },
            onCamera = {
                showQuickTools = false
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                    val uri = MediaHelper.createCameraCaptureUri(context)
                    pendingCameraUri = uri
                    cameraLauncher.launch(uri)
                } else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            },
            onFile = { showQuickTools = false; filePicker.launch(arrayOf("*/*")) },
            onImage = { mediaNotice() },
            onVideo = { mediaNotice() },
            onMusic = { mediaNotice() },
            onWorkspace = { showQuickTools = false; stateHolder.setAgentRole(AgentRolePreset.CODING); onOpenAgent("") },
            onResearch = { showQuickTools = false; stateHolder.setAgentRole(AgentRolePreset.ANALYST); onOpenAgent(inputText) },
            onLearning = {
                showQuickTools = false
                if (inputText.isBlank()) inputText = if (isFa) "گام‌به‌گام به من آموزش بده: " else "Teach me step by step: "
            },
            onMemory = { stateHolder.toggleMemoryEnabled() },
            onAgent = { showQuickTools = false; onOpenAgent(inputText) },
            onConnections = { showQuickTools = false; onOpenConnections() },
            onTools = { showQuickTools = false; onOpenTools() }
        )
    }

    if (showRoleDialog) {
        AlertDialog(
            onDismissRequest = { showRoleDialog = false },
            title = { Text(if (isFa) "انتخاب نقش و حالت Agent" else "Select Agent Role Preset") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AgentRolePreset.entries.forEach { role ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    stateHolder.setAgentRole(role)
                                    showRoleDialog = false
                                }
                                .padding(vertical = 4.dp)
                        ) {
                            RadioButton(
                                selected = settings.activeRole == role,
                                onClick = {
                                    stateHolder.setAgentRole(role)
                                    showRoleDialog = false
                                }
                            )
                            Column {
                                Text(
                                    text = if (isFa) role.labelFa else role.labelEn,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = if (isFa) role.descriptionFa else role.descriptionEn,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (role.requiresExternalMediaApi) {
                                    Text(
                                        text = if (isFa) role.suggestedHintFa else role.suggestedHintEn,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NovaAmber
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRoleDialog = false }) {
                    Text(if (isFa) "بستن" else "Close")
                }
            }
        )
    }

    actionMenuMessageId?.let { id -> messages.firstOrNull { it.id == id } }?.let { selected ->
        MessageActionMenuDialog(
            message = selected,
            waterMotion = waterMotion,
            isFa = isFa,
            isSpeaking = ttsController.speakingMessageId == selected.id,
            onDismiss = { actionMenuMessageId = null },
            onFeedback = { stateHolder.setMessageFeedback(selected.id, it) },
            onReply = { stateHolder.startReplyToMessage(selected); actionMenuMessageId = null },
            onCopy = { copyTextToClipboard(context, selected.text, isFa); actionMenuMessageId = null },
            onShare = { shareMessageText(context, selected.text, isFa); actionMenuMessageId = null },
            onSelectText = { selectTextMessage = selected; actionMenuMessageId = null },
            onToggleListen = {
                ttsController.toggleSpeak(selected.id, selected.text, settings.language) {
                    Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
                }
                actionMenuMessageId = null
            },
            onReport = { reportMessage = selected; actionMenuMessageId = null }
        )
    }
    selectTextMessage?.let { selected ->
        SelectMessageTextDialog(
            message = selected,
            isFa = isFa,
            onCopySelected = { excerpt ->
                copyTextToClipboard(context, excerpt, isFa)
                selectTextMessage = null
            },
            onDismiss = { selectTextMessage = null }
        )
    }
    reportMessage?.let { selected ->
        ReportMessageDialog(selected, isFa, { reportMessage = null }) { reason, note ->
            stateHolder.submitMessageReport(selected, reason, note) { success ->
                if (success) reportMessage = null
                Toast.makeText(context, if (isFa) {
                    if (success) "گزارش به‌صورت محلی ثبت شد." else "ثبت گزارش ناموفق بود."
                } else {
                    if (success) "Report saved locally." else "Report could not be saved."
                }, Toast.LENGTH_SHORT).show()
            }
        }
    }
    ExpandedLiveViewOverlay(
        monitor = liveMonitor,
        language = settings.language,
        onClose = { stateHolder.collapseLiveMonitor() },
        onCancelAgent = { if (chatMonitor != null) stateHolder.stopReply() else stateHolder.cancelAgent() }
    )
}

/** Physical bubble side follows the app language, independent of the system layout direction. */
internal fun novaChatMessageOnRight(isFa: Boolean, isUser: Boolean): Boolean = isFa == isUser

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatBubble(
    message: ChatMessage,
    waterMotion: State<NovaWaterFrame>,
    isFa: Boolean = true,
    isSpeaking: Boolean = false,
    onLongClick: () -> Unit = {}
) {
    val seed = message.id.hashCode()
    val colors = MaterialTheme.colorScheme
    val onRight = novaChatMessageOnRight(isFa, message.isUser)
    val messageDirection = if (isFa) LayoutDirection.Rtl else LayoutDirection.Ltr
    // Reverse only row placement; the text and metadata retain their normal writing direction.
    CompositionLocalProvider(LocalLayoutDirection provides if (isFa) LayoutDirection.Ltr else LayoutDirection.Rtl) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (message.isUser) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.Top
        ) {
            if (!message.isUser) {
                Surface(color = colors.primaryContainer, shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = "NOVA", tint = colors.primary,
                        modifier = Modifier.padding(7.dp).size(18.dp))
                }
                Spacer(Modifier.width(10.dp))
            }
            // Message and metadata each measure their actual contents, not the entire chat width.
            CompositionLocalProvider(LocalLayoutDirection provides messageDirection) {
                Column(
                    modifier = Modifier.widthIn(max = 720.dp)
                        .combinedClickable(onClick = {}, onLongClick = onLongClick),
                    horizontalAlignment = if (onRight) AbsoluteAlignment.Right else AbsoluteAlignment.Left,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Column(
                        Modifier.novaLivingWater(waterMotion, seed = seed, accent = message.isUser)
                            .padding(horizontal = 17.dp, vertical = 13.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        message.replyToPreview?.takeIf { it.isNotBlank() }?.let { preview ->
                            Row(
                                Modifier.novaLivingWater(waterMotion, seed = seed + 17, contrast = true)
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Reply, if (isFa) "پاسخ به" else "Replying to",
                                    tint = colors.primary, modifier = Modifier.size(14.dp))
                                Text(preview, style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        message.attachmentLabel?.let {
                            Text(it, style = MaterialTheme.typography.labelMedium, color = colors.primary)
                        }
                        if (message.isUser) {
                            Text(message.text, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
                        } else {
                            MarkdownMessageText(markdown = message.text, textColor = colors.onSurface)
                        }
                    }
                    Row(
                        modifier = Modifier.novaLivingWater(waterMotion, seed = seed + 41)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!message.isUser && !message.modelUsed.isNullOrBlank()) {
                            val failoverTag = if (message.failoverAttempts > 0) " • ↻${message.failoverAttempts}" else ""
                            Text("${message.modelUsed}$failoverTag",
                                style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 145.dp))
                        }
                        if (isSpeaking) Icon(Icons.Rounded.VolumeUp, if (isFa) "در حال پخش" else "Speaking",
                            tint = colors.primary, modifier = Modifier.size(14.dp))
                        MessageFeedback.fromStorage(message.feedback)?.let { fb ->
                            Text(if (fb == MessageFeedback.UP) "👍" else "👎", style = MaterialTheme.typography.labelSmall)
                        }
                        Text(message.timestampLabel, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}


private const val MAX_DRAFT_ATTACHMENTS = 12

private data class DraftAttachment(val uri: String, val name: String, val isImage: Boolean)

private fun readDraftAttachment(context: Context, uriString: String, isFa: Boolean): DraftAttachment {
    val uri = Uri.parse(uriString)
    val resolver = context.contentResolver
    val mime = runCatching { resolver.getType(uri) }.getOrNull()
    val name = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()?.takeIf { it.isNotBlank() }
    val isImage = mime?.startsWith("image/") == true ||
        ((mime == null || mime == "application/octet-stream") &&
            name?.substringAfterLast('.')?.lowercase() in setOf("jpg", "jpeg", "png", "webp", "gif", "heic"))
    return DraftAttachment(uriString, name ?: if (isImage) {
        if (isFa) "تصویر" else "Image"
    } else {
        if (isFa) "فایل" else "File"
    }, isImage)
}

// Only a small, sampled local preview is decoded. No media is uploaded by this function.
private fun decodeDraftThumbnail(context: Context, uriString: String): Bitmap? = runCatching {
    val uri = Uri.parse(uriString)
    val resolver = context.contentResolver
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val thumbnail = runCatching { resolver.loadThumbnail(uri, android.util.Size(320, 320), null) }.getOrNull()
        if (thumbnail != null) return@runCatching thumbnail
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
    var sample = 1
    while (bounds.outWidth / sample > 320 || bounds.outHeight / sample > 320) sample *= 2
    resolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}.getOrNull()

@Composable
private fun NovaChatComposer(
    waterMotion: State<NovaWaterFrame>,
    modifier: Modifier = Modifier,
    inputText: String,
    onInputChange: (String) -> Unit,
    keyboardVisible: Boolean,
    attachmentUris: List<String>,
    attachments: List<DraftAttachment>,
    attachmentsReady: Boolean,
    textEnabled: Boolean,
    dictationEnabled: Boolean,
    liveVoiceEnabled: Boolean,
    isFa: Boolean,
    onAdd: () -> Unit,
    onRemove: (String) -> Unit,
    onDictation: () -> Unit,
    onLiveVoice: () -> Unit,
    onSend: () -> Unit
) {
    val sideMargin by animateDpAsState(if (keyboardVisible) 10.dp else 24.dp, label = "composerMargin")
    val verticalPadding by animateDpAsState(if (keyboardVisible) 7.dp else 3.dp, label = "composerPadding")
    val radius by animateDpAsState(if (attachmentUris.isNotEmpty()) 20.dp else 26.dp, label = "composerShape")
    val colors = MaterialTheme.colorScheme
    val hasDraft = inputText.isNotBlank() || attachmentUris.isNotEmpty()
    val canSend = textEnabled && attachmentsReady && inputText.isNotBlank() && attachmentUris.isEmpty()
    val textLayoutDirection = if (isFa) LayoutDirection.Rtl else LayoutDirection.Ltr
    Surface(
        color = Color.Transparent,
        contentColor = colors.onSurface,
        modifier = modifier.fillMaxWidth()
    ) {
        Surface(
            color = Color.Transparent,
            contentColor = colors.onSurface,
            shape = RoundedCornerShape(radius),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            modifier = Modifier.fillMaxWidth().padding(horizontal = sideMargin, vertical = 7.dp)
                .novaLivingWater(waterMotion, seed = 67)
        ) {
            Column(modifier = Modifier.padding(horizontal = 9.dp, vertical = verticalPadding + 5.dp)) {
                if (attachmentUris.isNotEmpty()) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(attachmentUris, key = { it }) { uri ->
                            val detail = attachments.firstOrNull { it.uri == uri }
                            DraftAttachmentCard(
                                uri = uri,
                                detail = detail,
                                expanded = keyboardVisible,
                                isFa = isFa,
                                onRemove = { onRemove(uri) }
                            )
                        }
                    }
                    Text(
                        text = if (isFa) "پیوست پشتیبانی نمی‌شود؛ برای ارسال متن، پیوست را بردارید." else "Attachments are unsupported; remove them to send text.",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
                    )
                }
                // Controls keep their physical positions in both RTL and LTR app languages.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        IconButton(onClick = onAdd, integrated = true) {
                            Icon(Icons.Rounded.Add, contentDescription = if (isFa) "افزودن" else "Add", tint = colors.primary)
                        }
                        // Restore the language direction only for the editable text and placeholder.
                        CompositionLocalProvider(LocalLayoutDirection provides textLayoutDirection) {
                            BasicTextField(
                                value = inputText,
                                onValueChange = onInputChange,
                                modifier = Modifier.weight(1f).padding(vertical = 5.dp),
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = colors.onSurface,
                                    textDirection = if (isFa) TextDirection.ContentOrRtl else TextDirection.ContentOrLtr
                                ),
                                cursorBrush = SolidColor(colors.primary),
                                maxLines = 4,
                                decorationBox = { inner ->
                                    Box(modifier = Modifier.heightIn(min = 28.dp), contentAlignment = Alignment.CenterStart) {
                                        if (inputText.isEmpty()) {
                                            Text(
                                                if (isFa) "پیام به نوا…" else "Message NOVA…",
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = colors.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        inner()
                                    }
                                }
                            )
                        }
                        IconButton(onClick = onDictation, enabled = dictationEnabled, integrated = true) {
                            Icon(Icons.Rounded.Mic, contentDescription = if (isFa) "تبدیل گفتار به متن" else "Dictate message")
                        }
                        IconButton(
                            accent = true,
                            integrated = true,
                            onClick = if (hasDraft) onSend else onLiveVoice,
                            enabled = if (hasDraft) canSend else liveVoiceEnabled
                        ) {
                            Icon(
                                if (hasDraft) Icons.Rounded.ArrowUpward else Icons.Rounded.GraphicEq,
                                contentDescription = if (hasDraft) {
                                    if (isFa) "ارسال پیام" else "Send message"
                                } else {
                                    if (isFa) "مکالمه صوتی زنده" else "Live voice"
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DraftAttachmentCard(
    uri: String,
    detail: DraftAttachment?,
    expanded: Boolean,
    isFa: Boolean,
    onRemove: () -> Unit
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val name = detail?.name ?: if (isFa) "در حال آماده‌سازی…" else "Preparing…"
    val height = if (expanded) 100.dp else 64.dp
    val thumbnail by produceState<Bitmap?>(null, uri, detail?.isImage) {
        value = if (detail?.isImage == true) withContext(Dispatchers.IO) {
            decodeDraftThumbnail(context, uri)
        } else null
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceVariant,
        modifier = Modifier.width(if (detail?.isImage == true) height else 152.dp).height(height)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val bitmap = thumbnail
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp))
                )
            } else {
                Column(
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 9.dp, end = 32.dp, bottom = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(if (detail?.isImage == true) Icons.Rounded.Image else Icons.Rounded.AttachFile,
                        contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
                    Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                }
            }
            Surface(
                color = colors.surface.copy(alpha = 0.94f),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.align(Alignment.TopEnd).padding(2.dp).size(40.dp)
            ) {
                IconButton(onClick = onRemove) {
                    Icon(Icons.Rounded.Close, contentDescription = if (isFa) "حذف $name" else "Remove $name", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

internal enum class NovaHomeMenu { RIGHT, LEFT }

/** Physical screen directions, independent of the current text layout direction. */
internal fun novaHomeMenuForSwipe(displacement: Float, threshold: Float): NovaHomeMenu? {
    if (!displacement.isFinite() || !threshold.isFinite() || threshold <= 0f) return null
    return when {
        displacement <= -threshold -> NovaHomeMenu.RIGHT
        displacement >= threshold -> NovaHomeMenu.LEFT
        else -> null
    }
}

private const val NOVA_DRAWER_COMPACT = 0.15f
private const val NOVA_DRAWER_EXPANDED = 0.72f

/** Nearest anchor; a short outward drag from the icon rail closes it. */
internal fun novaDrawerSettle(fraction: Float): Float = when {
    fraction < NOVA_DRAWER_COMPACT / 2f -> 0f
    fraction < (NOVA_DRAWER_COMPACT + NOVA_DRAWER_EXPANDED) / 2f -> NOVA_DRAWER_COMPACT
    else -> NOVA_DRAWER_EXPANDED
}

internal enum class NovaConversationFilter { RECENT, ALPHABETICAL, WITH_PREVIEW }

internal fun novaDrawerFilterConversations(
    conversations: List<ConversationSummary>,
    query: String,
    filter: NovaConversationFilter,
    matchingMessageIds: Set<String> = emptySet()
): List<ConversationSummary> {
    val term = query.trim()
    val matching = conversations.filter {
        (term.isEmpty() || it.title.contains(term, ignoreCase = true) || it.preview.contains(term, ignoreCase = true) || it.id in matchingMessageIds) &&
            (filter != NovaConversationFilter.WITH_PREVIEW || it.preview.isNotBlank())
    }
    return if (filter == NovaConversationFilter.ALPHABETICAL) matching.sortedBy { it.title.lowercase(Locale.ROOT) } else matching
}

/** The common rail is already a water body; avoid a second, misaligned circle.
 * Keep the native Material touch target, ripple and accessibility description. */
@Composable
private fun NovaCompactDrawerButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    androidx.compose.material3.IconButton(
        onClick = onClick,
        modifier = Modifier.widthIn(max = 48.dp).fillMaxWidth().height(48.dp)
    ) {
        Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun NovaSlidingDrawerItem(
    label: String,
    icon: ImageVector,
    labelAlpha: Float,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, label = "main menu row press")
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(if (pressed && labelAlpha > 0f) Modifier.novaLiquidGlass(24.dp, accent = true) else Modifier)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box((if (labelAlpha > 0f) Modifier.width(54.dp) else Modifier.fillMaxWidth()).height(48.dp),
            contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
        }
        if (labelAlpha > 0f) {
            Text(label, modifier = Modifier.weight(1f).padding(end = 12.dp)
                .graphicsLayer { alpha = labelAlpha }.clearAndSetSemantics {},
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}


private class MessageTtsController(context: Context) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ready = false
    private var activeUtteranceId: String? = null
    private var released = false
    var speakingMessageId by mutableStateOf<String?>(null)
        private set

    init { tts = runCatching { TextToSpeech(appContext, this) }.getOrNull() }

    override fun onInit(status: Int) {
        mainHandler.post {
            if (!released) {
                ready = status == TextToSpeech.SUCCESS
                if (ready) tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit
                    override fun onDone(utteranceId: String?) = finish(utteranceId)
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) = finish(utteranceId)
                    override fun onStop(utteranceId: String?, interrupted: Boolean) = finish(utteranceId)
                })
            }
        }
    }

    private fun finish(utteranceId: String?) {
        mainHandler.post {
            if (utteranceId != null && activeUtteranceId == utteranceId) {
                activeUtteranceId = null
                speakingMessageId = null
            }
        }
    }

    fun toggleSpeak(messageId: String, rawText: String, language: AppLanguage, onUnavailable: (String) -> Unit) {
        if (speakingMessageId == messageId) { stop(); return }
        val isFa = language == AppLanguage.FA
        val cleaned = MessageActionLogic.prepareTtsText(rawText)
        if (cleaned.isEmpty()) {
            onUnavailable(if (isFa) "متنی برای خواندن وجود ندارد." else "No text to read aloud.")
            return
        }
        val engine = tts
        if (!ready || engine == null) {
            onUnavailable(if (isFa) "موتور تبدیل متن به گفتار روی دستگاه آماده نیست." else "Text-to-speech engine is not ready on this device.")
            return
        }
        val locale = if (isFa) Locale("fa", "IR") else Locale.US
        // Never send private chat text through a network-only TTS voice.
        val offlineVoice = runCatching {
            engine.voices.orEmpty().filter { !it.isNetworkConnectionRequired && it.locale.language == locale.language }
                .sortedByDescending { it.locale == locale }.firstOrNull()
        }.getOrNull()
        if (offlineVoice == null || engine.setVoice(offlineVoice) != TextToSpeech.SUCCESS) {
            onUnavailable(if (isFa) "صدای آفلاین فارسی روی این دستگاه آماده نیست." else "An offline voice pack for this language is not available.")
            return
        }
        val utteranceId = UUID.randomUUID().toString()
        activeUtteranceId = utteranceId
        if (engine.speak(cleaned, TextToSpeech.QUEUE_FLUSH, null, utteranceId) == TextToSpeech.SUCCESS) {
            speakingMessageId = messageId
        } else {
            stop()
            onUnavailable(if (isFa) "پخش صوتی پیام ناموفق بود." else "Unable to speak this message.")
        }
    }

    fun stop() {
        activeUtteranceId = null
        speakingMessageId = null
        runCatching { tts?.stop() }
    }

    fun release() {
        released = true
        stop()
        runCatching { tts?.shutdown() }
        tts = null
        ready = false
    }
}

private fun copyTextToClipboard(context: Context, text: String, isFa: Boolean) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    if (cm == null) {
        Toast.makeText(context, if (isFa) "دسترسی به کلیپ‌بورد ممکن نیست." else "Clipboard unavailable.", Toast.LENGTH_SHORT).show()
        return
    }
    cm.setPrimaryClip(ClipData.newPlainText("NOVA message", text))
    Toast.makeText(context, if (isFa) "کپی شد." else "Copied.", Toast.LENGTH_SHORT).show()
}

private fun shareMessageText(context: Context, text: String, isFa: Boolean) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    try {
        context.startActivity(Intent.createChooser(sendIntent, if (isFa) "اشتراک‌گذاری پیام" else "Share message"))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, if (isFa) "برنامه‌ای برای اشتراک‌گذاری یافت نشد." else "No app available to share text.", Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun ReplyQuoteComposerChip(reply: ReplyQuote, isFa: Boolean, waterMotion: State<NovaWaterFrame>, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Surface(color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(16.dp), modifier = modifier.fillMaxWidth().novaLivingWater(waterMotion, seed = 77)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.AutoMirrored.Rounded.Reply, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
            Column(Modifier.weight(1f)) {
                Text(if (isFa) { if (reply.isUser) "در پاسخ به پیام شما" else "در پاسخ به NOVA" }
                    else { if (reply.isUser) "Replying to you" else "Replying to NOVA" },
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                Text(reply.preview, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onDismiss, integrated = true) {
                Icon(Icons.Rounded.Close, if (isFa) "لغو پاسخ" else "Dismiss reply", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun MessageActionRow(
    label: String, icon: ImageVector?, tint: Color, contentColor: Color,
    waterMotion: State<NovaWaterFrame>, onClick: () -> Unit
) {
    // Real Material3 clickable Surface, independent of the decorative draw-only water.
    Surface(
        onClick = onClick, color = Color.Transparent, contentColor = contentColor,
        shape = RoundedCornerShape(28.dp),
        modifier = Modifier.widthIn(max = 260.dp).heightIn(min = 48.dp)
            .novaLivingWater(waterMotion, seed = label.hashCode(), contrast = true)
    ) {
        Row(
            Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (icon == null) {
                // Text-range icon: two open square brackets, not a select-all dotted box.
                Canvas(Modifier.size(19.dp)) {
                    val stroke = 1.8.dp.toPx()
                    val left = size.width * 0.16f
                    val right = size.width * 0.84f
                    val top = size.height * 0.15f
                    val bottom = size.height * 0.85f
                    val arm = size.width * 0.20f
                    drawLine(tint, Offset(left + arm, top), Offset(left, top), stroke, StrokeCap.Round)
                    drawLine(tint, Offset(left, top), Offset(left, bottom), stroke, StrokeCap.Round)
                    drawLine(tint, Offset(left, bottom), Offset(left + arm, bottom), stroke, StrokeCap.Round)
                    drawLine(tint, Offset(right - arm, top), Offset(right, top), stroke, StrokeCap.Round)
                    drawLine(tint, Offset(right, top), Offset(right, bottom), stroke, StrokeCap.Round)
                    drawLine(tint, Offset(right, bottom), Offset(right - arm, bottom), stroke, StrokeCap.Round)
                }
            } else {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
            }
            Text(label, style = MaterialTheme.typography.bodyMedium, color = contentColor,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun MessageActionMenuDialog(
    message: ChatMessage, waterMotion: State<NovaWaterFrame>, isFa: Boolean, isSpeaking: Boolean, onDismiss: () -> Unit,
    onFeedback: (MessageFeedback) -> Unit, onReply: () -> Unit, onCopy: () -> Unit, onShare: () -> Unit,
    onSelectText: () -> Unit, onToggleListen: () -> Unit, onReport: () -> Unit
) {
    val activeFeedback = MessageFeedback.fromStorage(message.feedback)
    val layoutDir = if (isFa) LayoutDirection.Rtl else LayoutDirection.Ltr
    val colors = MaterialTheme.colorScheme
    val isDark = colors.background.luminance() < 0.35f
    val seed = message.id.hashCode()
    val layerAlign = if (message.isUser) Alignment.End else Alignment.Start
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true, usePlatformDefaultWidth = false)
    ) {
        // Keep the native modal from build 191. No clickable scrim or gesture capture over the controls.
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { dialogWindow?.setDimAmount(if (isDark) 0.80f else 0.65f) }
        CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
            Box(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), contentAlignment = Alignment.Center) {
                Column(
                    modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth().verticalScroll(rememberScrollState()),
                    horizontalAlignment = layerAlign, verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        Modifier.novaLivingWater(waterMotion, seed = seed + 3, contrast = true)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(MessageFeedback.UP, MessageFeedback.DOWN).forEach { feedback ->
                            val up = feedback == MessageFeedback.UP
                            val label = if (up) { if (isFa) "پسندیدم" else "Thumbs up" }
                                else { if (isFa) "نپسندیدم" else "Thumbs down" }
                            IconToggleButton(
                                checked = activeFeedback == feedback,
                                onCheckedChange = { onFeedback(feedback) },
                                modifier = Modifier.size(48.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (activeFeedback == feedback)
                                        (if (up) colors.primary else NovaRed).copy(alpha = if (isDark) 0.28f else 0.16f)
                                        else Color.Transparent)
                                    .semantics { contentDescription = label }
                            ) {
                                Text(if (up) "👍" else "👎", style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.clearAndSetSemantics {})
                            }
                        }
                    }
                    Column(
                        Modifier.widthIn(max = 360.dp).heightIn(max = 220.dp)
                            .novaLivingWater(waterMotion, seed = seed + 13, accent = message.isUser, contrast = true)
                            .padding(horizontal = 17.dp, vertical = 13.dp).verticalScroll(rememberScrollState())
                    ) {
                        if (message.isUser) Text(message.text, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
                        else MarkdownMessageText(markdown = message.text, textColor = colors.onSurface)
                    }
                    // No single large panel: each action is its own content-sized water mass.
                    Column(horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        MessageActionRow(if (isFa) "پاسخ" else "Reply", Icons.AutoMirrored.Rounded.Reply,
                            colors.onSurface, colors.onSurface, waterMotion, onReply)
                        MessageActionRow(if (isFa) "کپی" else "Copy", Icons.Rounded.ContentCopy,
                            colors.onSurface, colors.onSurface, waterMotion, onCopy)
                        MessageActionRow(if (isFa) "اشتراک‌گذاری" else "Share", Icons.Rounded.Share,
                            colors.onSurface, colors.onSurface, waterMotion, onShare)
                        MessageActionRow(if (isFa) "انتخاب متن" else "Select text", null,
                            colors.onSurface, colors.onSurface, waterMotion, onSelectText)
                        MessageActionRow(
                            if (isSpeaking) { if (isFa) "توقف پخش" else "Stop" } else { if (isFa) "شنیدن" else "Listen" },
                            if (isSpeaking) Icons.Rounded.Stop else Icons.Rounded.VolumeUp,
                            if (isSpeaking) colors.primary else colors.onSurface,
                            if (isSpeaking) colors.primary else colors.onSurface, waterMotion, onToggleListen)
                        MessageActionRow(if (isFa) "گزارش" else "Report", Icons.Rounded.Flag, NovaRed, NovaRed, waterMotion, onReport)
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectMessageTextDialog(
    message: ChatMessage,
    isFa: Boolean,
    onCopySelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    // Read-only text field exposes actual selection offsets (including reversed RTL ranges),
    // unlike the previous SelectionContainer, whose only explicit copy action copied everything.
    var field by remember(message.id, message.text) {
        mutableStateOf(TextFieldValue(message.text, selection = TextRange.Zero))
    }
    val excerpt = MessageActionLogic.selectedText(message.text, field.selection.start, field.selection.end)
    val colors = MaterialTheme.colorScheme
    CompositionLocalProvider(LocalLayoutDirection provides if (isFa) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(if (isFa) "انتخاب بخش متن" else "Select part of message") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (isFa) "روی واژه نگه دارید و دسته‌های انتخاب را جابه‌جا کنید."
                        else "Touch and hold a word, then drag the selection handles.",
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant
                    )
                    BasicTextField(
                        value = field,
                        onValueChange = { next ->
                            // Only selection may change. The original message is never modified.
                            field = field.copy(selection = next.selection, composition = null)
                        },
                        readOnly = true,
                        enabled = true,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp)
                            .background(colors.surfaceVariant.copy(alpha = 0.56f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = colors.onSurface,
                            textDirection = if (isFa) TextDirection.ContentOrRtl else TextDirection.ContentOrLtr
                        ),
                        cursorBrush = SolidColor(colors.primary)
                    )
                    if (excerpt != null) {
                        Text(
                            if (isFa) "${excerpt.length} نویسه انتخاب شده" else "${excerpt.length} characters selected",
                            style = MaterialTheme.typography.labelSmall, color = colors.primary
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = excerpt != null,
                    onClick = { excerpt?.let(onCopySelected) }
                ) {
                    Text(if (isFa) "کپی بخش انتخاب‌شده" else "Copy selection")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text(if (isFa) "بستن" else "Close") }
            }
        )
    }
}

@Composable
private fun ReportMessageDialog(message: ChatMessage, isFa: Boolean, onDismiss: () -> Unit, onSubmit: (MessageReportReason, String) -> Unit) {
    var selectedReason by remember { mutableStateOf(MessageReportReason.INACCURATE) }
    var note by remember { mutableStateOf("") }
    val canSubmit = MessageActionLogic.isValidReport(selectedReason.id, note)
    CompositionLocalProvider(LocalLayoutDirection provides if (isFa) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        AlertDialog(onDismissRequest = onDismiss, title = { Text(if (isFa) "گزارش پیام (محلی)" else "Report message (local)") },
            text = {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(MessageActionLogic.buildReplyPreview(message.text, maxChars = 80), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    MessageReportReason.entries.forEach { reason ->
                        Row(Modifier.fillMaxWidth().clickable { selectedReason = reason }.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = selectedReason == reason, onClick = { selectedReason = reason })
                            Text(if (isFa) reason.labelFa else reason.labelEn, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    OutlinedTextField(value = note, onValueChange = { note = it.take(MessageActionLogic.MAX_REPORT_NOTE_LENGTH) },
                        label = { Text(if (isFa) { if (selectedReason == MessageReportReason.OTHER) "توضیح (الزامی)" else "توضیح اختیاری" }
                            else { if (selectedReason == MessageReportReason.OTHER) "Note (required)" else "Optional note" }) },
                        maxLines = 3, modifier = Modifier.fillMaxWidth())
                    Text(if (isFa) "این گزارش فقط روی دستگاه ذخیره می‌شود و به سرور بیرونی ارسال نمی‌گردد."
                        else "Saved locally on this device only. No external network call is made.",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = { TextButton(enabled = canSubmit, onClick = { onSubmit(selectedReason, note) }) { Text(if (isFa) "ثبت گزارش" else "Submit") } },
            dismissButton = { TextButton(onClick = onDismiss) { Text(if (isFa) "انصراف" else "Cancel") } })
    }
}
