package com.example.novaaiagent.feature.chat

import android.app.Activity
import android.content.Context
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.provider.OpenableColumns
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.runtime.produceState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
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
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Language
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import com.example.novaaiagent.domain.model.AgentLifecycleState
import com.example.novaaiagent.ui.theme.NovaRed
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.novaaiagent.data.NovaStateHolder
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Slider
import kotlin.math.roundToInt
import com.example.novaaiagent.domain.model.AgentRolePreset
import com.example.novaaiagent.domain.model.AppLanguage
import com.example.novaaiagent.domain.model.ChatMessage
import com.example.novaaiagent.domain.model.NovaSettingsState
import com.example.novaaiagent.domain.model.OfflineResponseProfile
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.platform.LocalContext
import com.example.novaaiagent.ui.components.NovaLiveMonitorContent
import com.example.novaaiagent.domain.model.LiveMonitorState
import com.example.novaaiagent.ui.components.NovaFinalReportCard
import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import com.example.novaaiagent.platform.media.MediaHelper
import com.example.novaaiagent.ui.components.ExpandedLiveViewOverlay
import com.example.novaaiagent.ui.components.MarkdownMessageText
import androidx.compose.material.icons.rounded.Tune

import com.example.novaaiagent.ui.components.NovaLogoMark
import com.example.novaaiagent.ui.components.StatusPill
import com.example.novaaiagent.ui.theme.NovaAmber
import com.example.novaaiagent.ui.theme.NovaTeal
import kotlinx.coroutines.launch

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
    onOpenReportWeb: (String) -> Unit = { onOpenWebView() }
) {
    val messages by stateHolder.messages.collectAsStateWithLifecycle()
    val conversations by stateHolder.conversations.collectAsStateWithLifecycle()
    val history by stateHolder.history.collectAsStateWithLifecycle()
    val agentState by stateHolder.agentState.collectAsStateWithLifecycle()
    val connectionStatus by stateHolder.connectionStatus.collectAsStateWithLifecycle()
    val totalTokensUsed by stateHolder.totalTokensUsed.collectAsStateWithLifecycle()
    val liveMonitor by stateHolder.liveMonitor.collectAsStateWithLifecycle()
    val isSending by stateHolder.isSendingMessage.collectAsStateWithLifecycle()
    val localEngineStatus by stateHolder.localEngineStatus.collectAsStateWithLifecycle()
    val novaWorking = isSending || agentState.lifecycle in setOf(AgentLifecycleState.PLANNING, AgentLifecycleState.RUNNING, AgentLifecycleState.RETRYING)
    val showLiveStatus = liveMonitor.isVisible && agentState.lifecycle in setOf(AgentLifecycleState.PLANNING, AgentLifecycleState.RUNNING, AgentLifecycleState.RETRYING, AgentLifecycleState.WAITING_APPROVAL, AgentLifecycleState.WAITING_USER, AgentLifecycleState.PAUSED)
    var showLivePreview by rememberSaveable { mutableStateOf(false) }
    var showFullMonitor by rememberSaveable { mutableStateOf(false) }
    val fullMonitorVisible = showFullMonitor || liveMonitor.isExpanded
    fun closeFullMonitor() {
        showFullMonitor = false
        if (liveMonitor.isExpanded) stateHolder.collapseLiveMonitor()
        showLivePreview = true
    }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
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
    var quickToolsActivitiesOnly by rememberSaveable { mutableStateOf(false) }
    var showTopMenu by remember { mutableStateOf(false) }
    val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val logoTopPadding by animateDpAsState(if (keyboardVisible) 1.dp else 6.dp, tween(220), label = "floatingLogoTop")
    val initialChatInset by animateDpAsState(if (keyboardVisible) 88.dp else 102.dp, tween(220), label = "floatingLogoInitialInset")
    // Ordinary chat requests do not emit tool events; report only the real sending state.
    val displayedMonitor = if (isSending && !showLiveStatus) LiveMonitorState(
        isVisible = true,
        statusFa = "در حال پردازش پیام…",
        statusEn = "Processing message…"
    ) else liveMonitor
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

    BackHandler(enabled = !keyboardVisible || showQuickTools || drawerState.isOpen || fullMonitorVisible) {
        when {
            showQuickTools -> showQuickTools = false
            drawerState.isOpen -> {
                scope.launch { drawerState.close() }
            }
            fullMonitorVisible -> closeFullMonitor()
            showLivePreview && !keyboardVisible -> showLivePreview = false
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

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = drawerState.isOpen,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier.widthIn(max = 320.dp),
                drawerContainerColor = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 18.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            NovaLogoMark()
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (isFa) "دستیار هوشمند شما" else "Your AI workspace",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    NavigationDrawerItem(
                        label = { Text(if (isFa) "مکالمه جدید" else "New Chat") },
                        icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                        selected = false,
                        onClick = {
                            stateHolder.startNewConversation()
                            scope.launch { drawerState.close() }
                        }
                    )
                    NavigationDrawerItem(
                        label = { Text(if (isFa) "فضای کاری Agent" else "Agent Workspace") },
                        icon = { Icon(Icons.Rounded.Psychology, contentDescription = null) },
                        selected = false,
                        onClick = {
                            scope.launch { drawerState.close() }
                            onOpenAgent(inputText)
                        }
                    )
                    NavigationDrawerItem(
                        label = { Text(if (isFa) "مکالمه صوتی زنده" else "Live Voice") },
                        icon = { Icon(Icons.Rounded.GraphicEq, contentDescription = null) },
                        selected = false,
                        onClick = {
                            scope.launch { drawerState.close() }
                            onOpenVoice()
                        }
                    )
                    NavigationDrawerItem(
                        label = { Text(if (isFa) "ابزارها" else "Tools") },
                        icon = { Icon(Icons.Rounded.Build, contentDescription = null) },
                        selected = false,
                        onClick = {
                            scope.launch { drawerState.close() }
                            onOpenTools()
                        }
                    )
                    NavigationDrawerItem(
                        label = { Text(if (isFa) "حافظه" else "Memory") },
                        icon = { Icon(Icons.Rounded.Memory, contentDescription = null) },
                        selected = false,
                        onClick = {
                            scope.launch { drawerState.close() }
                            onOpenMemory()
                        }
                    )
                    NavigationDrawerItem(
                        label = { Text(if (isFa) "تاریخچه فعالیت‌ها" else "Activity History") },
                        icon = { Icon(Icons.Rounded.History, contentDescription = null) },
                        selected = false,
                        onClick = {
                            scope.launch { drawerState.close() }
                            onOpenHistory()
                        }
                    )
                    NavigationDrawerItem(
                        label = { Text(if (isFa) "مدل‌های آفلاین" else "Offline Models") },
                        icon = { Icon(Icons.Rounded.CloudOff, contentDescription = null) },
                        selected = false,
                        onClick = {
                            scope.launch { drawerState.close() }
                            onOpenLocalModels()
                        }
                    )
                    NavigationDrawerItem(
                        icon = { Icon(Icons.Rounded.Tune, contentDescription = null) },
                        label = { Text(if (isFa) "ارائه‌دهندگان (۳۲ سرویس)" else "Providers (32+)") },
                        selected = false,
                        onClick = {
                            scope.launch { drawerState.close() }
                            onOpenProviders()
                        }
                    )
                    NavigationDrawerItem(
                        label = { Text(if (isFa) "مرورگر داخلی" else "WebView") },
                        icon = { Icon(Icons.Rounded.Language, contentDescription = null) },
                        selected = false,
                        onClick = { scope.launch { drawerState.close() }; onOpenWebView() }
                    )
                    NavigationDrawerItem(
                        label = { Text(if (isFa) "اتصالات" else "Connections") },
                        icon = { Icon(Icons.Rounded.Tune, contentDescription = null) },
                        selected = false,
                        onClick = { scope.launch { drawerState.close() }; onOpenConnections() }
                    )
                    NavigationDrawerItem(
                        label = { Text(if (isFa) "تنظیمات" else "Settings") },
                        icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                        selected = false,
                        onClick = {
                            scope.launch { drawerState.close() }
                            onOpenSettings()
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                    Text(
                        text = if (isFa) "مکالمات اخیر" else "Recent Chats",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                    conversations.forEach { conv ->
                        NavigationDrawerItem(
                            label = { Text(conv.title, maxLines = 1) },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                stateHolder.selectConversation(conv.id)
                            }
                        )
                    }
                }
            }
        }
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(padding)
                    .consumeWindowInsets(padding)
                    .imePadding()
                    .navigationBarsPadding()
            ) {
                Box(modifier = Modifier.weight(1f).pointerInput(drawerState.isOpen, fullMonitorVisible, showQuickTools) {
                    var distance = 0f
                    val threshold = 96.dp.toPx()
                    if (!drawerState.isOpen && !fullMonitorVisible && !showQuickTools) {
                        detectHorizontalDragGestures(
                            onDragStart = { distance = 0f },
                            onDragCancel = { distance = 0f },
                            onDragEnd = { if (distance >= threshold) onOpenWebView() },
                            onHorizontalDrag = { change, amount -> change.consume(); distance += amount }
                        )
                    }
                }) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = initialChatInset, bottom = 16.dp),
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
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(24.dp),
                                tonalElevation = 1.dp,
                                modifier = Modifier.fillMaxWidth()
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
                                        color = MaterialTheme.colorScheme.surface,
                                        shape = RoundedCornerShape(18.dp),
                                        tonalElevation = 1.dp,
                                        modifier = Modifier.fillMaxWidth()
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
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(22.dp),
                                    tonalElevation = 1.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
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
                            ChatBubble(message = message)
                            message.reportUrl?.let { url ->
                                NovaFinalReportCard(url, message.reportHtml, message.reportImage, isFa, onOpenBrowser = { onOpenReportWeb(url) })
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().height(48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = { scope.launch { drawerState.open() } }) {
                        Icon(Icons.Rounded.Menu, contentDescription = if (isFa) "منو" else "Menu")
                    }
                        Box {
                            IconButton(onClick = { showTopMenu = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = if (isFa) "گزینه‌ها" else "Options")
                            }
                            DropdownMenu(expanded = showTopMenu, onDismissRequest = { showTopMenu = false }) {
                                DropdownMenuItem(text = { Text(if (isFa) "مرورگر داخلی" else "WebView") }, onClick = { showTopMenu = false; onOpenWebView() })
                                DropdownMenuItem(text = { Text(if (isFa) "فضای Agent" else "Agent Work") }, onClick = { showTopMenu = false; onOpenAgent("") })
                                DropdownMenuItem(text = { Text(if (isFa) "اتصالات" else "Connections") }, onClick = { showTopMenu = false; onOpenConnections() })
                                DropdownMenuItem(text = { Text(if (isFa) "نقش Agent" else "Agent role") }, onClick = { showTopMenu = false; showRoleDialog = true })
                                DropdownMenuItem(text = { Text(if (isFa) "تنظیمات" else "Settings") }, onClick = { showTopMenu = false; onOpenSettings() })
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("${settings.selectedModel} • ${totalTokensUsed} tok") },
                                    onClick = { showTopMenu = false; onOpenProviders() }
                                )
                                DropdownMenuItem(text = { Text(if (isFa) connectionStatus.labelFa else connectionStatus.labelEn) },
                                    onClick = { showTopMenu = false; onOpenProviders() })
                            }
                        }
                }
                // Floating sibling of the message list: only actual controls receive touches.
                NovaChatLiveMonitor(
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = logoTopPadding),
                    monitor = displayedMonitor,
                    isFa = isFa,
                    active = novaWorking,
                    showArrow = showLiveStatus || novaWorking || showLivePreview || displayedMonitor.events.isNotEmpty(),
                    previewExpanded = showLivePreview,
                    keyboardVisible = keyboardVisible,
                    onToggle = { showLivePreview = !showLivePreview },
                    onExpand = { showFullMonitor = true }
                )
                }

                NovaChatComposer(
                    inputText = inputText,
                    onInputChange = { inputText = it },
                    keyboardVisible = keyboardVisible,
                    attachmentUris = pendingAttachmentUris,
                    attachments = attachmentDetails,
                    attachmentsReady = attachmentsReady,
                    isFa = isFa,
                    responseProfile = settings.responseProfileFor(if (settings.aiProvider == "local_mediapipe") localEngineStatus.loadedModelPath ?: settings.selectedModel else settings.selectedModel),
                    responseModelLabel = if (settings.aiProvider == "local_mediapipe") localEngineStatus.loadedModelName ?: (if (isFa) "مدلی بارگذاری نشده" else "No model loaded") else settings.selectedModel,
                    responseRoleLabel = if (isFa) settings.activeRole.labelFa else settings.activeRole.labelEn,
                    onProfileChange = stateHolder::setResponseProfile,
                    onActivities = { quickToolsActivitiesOnly = true; showQuickTools = true },
                    onAdd = { quickToolsActivitiesOnly = false; showQuickTools = true },
                    onRemove = { uri ->
                        pendingAttachmentUris = ArrayList(pendingAttachmentUris.filterNot { it == uri })
                    },
                    onDictation = { openDictation() },
                    onLiveVoice = onOpenVoice,
                    onSend = {
                        if (attachmentsReady && (inputText.isNotBlank() || pendingAttachmentUris.isNotEmpty())) {
                            val label = attachmentDetails.takeIf { it.isNotEmpty() }?.joinToString(" • ") { it.name }
                            stateHolder.sendUserMessage(inputText, label)
                            inputText = ""
                            pendingAttachmentUris = arrayListOf()
                        }
                    }
                )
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
            isFa = isFa, memoryEnabled = settings.memoryEnabled,
            activitiesOnly = quickToolsActivitiesOnly,
            onVoice = { showQuickTools = false; onOpenVoice() },
            onChat = { showQuickTools = false; stateHolder.setAgentRole(AgentRolePreset.ALL_MODELS) },
            onCoding = { showQuickTools = false; stateHolder.setAgentRole(AgentRolePreset.CODING) },
            onScripting = { showQuickTools = false; stateHolder.setAgentRole(AgentRolePreset.SCRIPTING) },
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

    ExpandedLiveViewOverlay(
        monitor = displayedMonitor.copy(isExpanded = fullMonitorVisible),
        language = settings.language,
        onClose = { closeFullMonitor() },
        onCancelAgent = { stateHolder.cancelAgent() }
    )
}

@Composable
private fun NovaChatLiveMonitor(
    monitor: LiveMonitorState,
    isFa: Boolean,
    active: Boolean,
    showArrow: Boolean,
    previewExpanded: Boolean,
    keyboardVisible: Boolean,
    onToggle: () -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentExpand by androidx.compose.runtime.rememberUpdatedState(onExpand)
    val crystalSize by animateDpAsState(if (keyboardVisible) 48.dp else 58.dp, tween(220), label = "crystalSize")
    val previewHeight by animateDpAsState(if (keyboardVisible) 84.dp else 116.dp, tween(220), label = "previewHeight")
    val toggleLabel = if (previewExpanded) {
        if (isFa) "جمع کردن مانیتور" else "Collapse monitor"
    } else {
        if (isFa) "باز کردن مانیتور" else "Open monitor"
    }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        NovaLogoMark(
            animated = true,
            active = active,
            markSize = crystalSize,
            showWordmark = false,
            onClickLabel = toggleLabel,
            onClick = onToggle
        )
        AnimatedVisibility(
            visible = previewExpanded,
            enter = expandVertically(tween(320, easing = FastOutSlowInEasing), expandFrom = Alignment.Top) + fadeIn(tween(220)),
            exit = shrinkVertically(tween(300, easing = FastOutSlowInEasing), shrinkTowards = Alignment.Top) + fadeOut(tween(180))
        ) {
            Surface(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                    .widthIn(max = 254.dp)
                    .fillMaxWidth()
                    .semantics {
                        customActions = listOf(CustomAccessibilityAction(
                            if (isFa) "نمای تمام صفحه" else "Full-screen monitor"
                        ) { currentExpand(); true })
                    }
                    .pointerInput(Unit) {
                        var distance = 0f
                        val threshold = 48.dp.toPx()
                        detectVerticalDragGestures(
                            onDragStart = { distance = 0f },
                            onDragCancel = { distance = 0f },
                            onVerticalDrag = { change, amount -> change.consume(); distance += amount },
                            onDragEnd = { if (distance >= threshold) currentExpand() }
                        )
                    },
                shape = RoundedCornerShape(18.dp),
                tonalElevation = 2.dp,
                shadowElevation = 4.dp
            ) {
                Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    NovaLiveMonitorContent(
                        monitor, isFa, Modifier.fillMaxWidth().height(previewHeight),
                        maxOperations = if (keyboardVisible) 2 else 3
                    )
                    if (monitor.hasVisualPreview) Text(
                        text = if (isFa) monitor.statusFa else monitor.statusEn,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = showArrow || previewExpanded,
            enter = fadeIn(tween(180)) + expandVertically(tween(220)),
            exit = fadeOut(tween(150)) + shrinkVertically(tween(220))
        ) {
            IconButton(onClick = onToggle, modifier = Modifier.size(40.dp, 32.dp)) {
                Icon(
                    imageVector = if (previewExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = toggleLabel,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun ChatBubble(message: ChatMessage) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isUser) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        if (!message.isUser) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = "NOVA",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(7.dp).size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
        }
        Surface(
            color = if (message.isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.background,
            shape = if (message.isUser) RoundedCornerShape(22.dp) else RoundedCornerShape(8.dp),
            modifier = Modifier.widthIn(max = 720.dp)
        ) {
            Column(modifier = Modifier.padding(if (message.isUser) 14.dp else 2.dp)) {
                message.attachmentLabel?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }
                if (message.isUser) {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                } else {
                    MarkdownMessageText(
                        markdown = message.text,
                        textColor = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!message.isUser && !message.modelUsed.isNullOrBlank()) {
                        val failoverTag = if (message.failoverAttempts > 0) " • ↻${message.failoverAttempts}" else ""
                        Text(
                            text = "${message.modelUsed}$failoverTag",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                            maxLines = 1
                        )
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }
                    Text(
                        text = message.timestampLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
    inputText: String,
    onInputChange: (String) -> Unit,
    keyboardVisible: Boolean,
    attachmentUris: List<String>,
    attachments: List<DraftAttachment>,
    attachmentsReady: Boolean,
    isFa: Boolean,
    responseProfile: OfflineResponseProfile,
    responseModelLabel: String,
    responseRoleLabel: String,
    onProfileChange: (OfflineResponseProfile) -> Unit,
    onActivities: () -> Unit,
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
    val canSend = attachmentsReady && hasDraft
    val textLayoutDirection = if (isFa) LayoutDirection.Rtl else LayoutDirection.Ltr
    var showProfileMenu by remember(responseModelLabel, responseRoleLabel) { mutableStateOf(false) }
    var profileSlider by remember(responseProfile, responseModelLabel, responseRoleLabel) { mutableStateOf(responseProfile.ordinal.toFloat()) }
    Surface(
        color = colors.background,
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            color = colors.surface,
            shape = RoundedCornerShape(radius),
            tonalElevation = 2.dp,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth().padding(horizontal = sideMargin, vertical = 7.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 5.dp, vertical = verticalPadding)) {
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
                        text = if (isFa) "پیش‌نمایش محلی است؛ فعلاً محتوای فایل به مدل ارسال نمی‌شود." else "Local preview; file contents are not sent to the model yet.",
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
                        IconButton(onClick = onAdd) {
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
                        IconButton(onClick = onDictation) {
                            Icon(Icons.Rounded.Mic, contentDescription = if (isFa) "تبدیل گفتار به متن" else "Dictate message")
                        }
                        androidx.compose.material3.FilledIconButton(
                            onClick = if (hasDraft) onSend else onLiveVoice,
                            enabled = !hasDraft || canSend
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
                // Independent compact controls; do not alter the crystal or live monitor.
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f, fill = false)) {
                        TextButton(
                            onClick = { profileSlider = responseProfile.ordinal.toFloat(); showProfileMenu = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = if (isFa) "سطح · ${responseProfile.labelFa}" else "Level · ${responseProfile.labelEn}",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        DropdownMenu(expanded = showProfileMenu, onDismissRequest = {
                            showProfileMenu = false
                            profileSlider = responseProfile.ordinal.toFloat()
                        }) {
                            val levels = OfflineResponseProfile.entries
                            val selected = levels[profileSlider.roundToInt().coerceIn(0, levels.lastIndex)]
                            Column(
                                modifier = Modifier.widthIn(min = 240.dp, max = 300.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(responseModelLabel, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(responseRoleLabel, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                                HorizontalDivider()
                                Text(if (isFa) selected.labelFa else selected.labelEn, style = MaterialTheme.typography.titleMedium, color = colors.primary)
                                Text(if (isFa) selected.detailFa else selected.detailEn, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                Slider(
                                    value = profileSlider,
                                    onValueChange = { profileSlider = it },
                                    onValueChangeFinished = { onProfileChange(levels[profileSlider.roundToInt().coerceIn(0, levels.lastIndex)]) },
                                    valueRange = 0f..levels.lastIndex.toFloat(),
                                    steps = levels.size - 2,
                                    modifier = Modifier.fillMaxWidth().semantics {
                                        contentDescription = if (isFa) "سطح پردازش مدل" else "Model response level"
                                    }
                                )
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(if (isFa) "خیلی کم" else "Very low", style = MaterialTheme.typography.labelSmall)
                                    Text(if (isFa) "خیلی زیاد" else "Very high", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                    TextButton(
                        onClick = onActivities,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Icon(Icons.Rounded.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(if (isFa) "فعالیت‌ها" else "Activities", style = MaterialTheme.typography.labelMedium)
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
