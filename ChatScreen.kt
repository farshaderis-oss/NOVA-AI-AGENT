package com.example.novaaiagent.feature.chat

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.TextButton
import com.example.novaaiagent.domain.model.AgentRolePreset
import com.example.novaaiagent.domain.model.AppLanguage
import com.example.novaaiagent.domain.model.ChatMessage
import com.example.novaaiagent.domain.model.NovaSettingsState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.platform.LocalContext
import com.example.novaaiagent.ui.components.AgentLiveMonitorCard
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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import com.example.novaaiagent.ui.theme.NovaRadii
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
    onOpenSettings: () -> Unit
) {
    val messages by stateHolder.messages.collectAsStateWithLifecycle()
    val conversations by stateHolder.conversations.collectAsStateWithLifecycle()
    val connectionStatus by stateHolder.connectionStatus.collectAsStateWithLifecycle()
    val totalTokensUsed by stateHolder.totalTokensUsed.collectAsStateWithLifecycle()
    val liveMonitor by stateHolder.liveMonitor.collectAsStateWithLifecycle()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val isFa = settings.language == AppLanguage.FA
    var inputText by remember { mutableStateOf("") }
    var pendingAttachment by remember { mutableStateOf<String?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success && pendingCameraUri != null) {
            pendingAttachment = if (isFa) "عکس دوربین پیوست شد" else "Camera photo attached"
        }
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val uri = MediaHelper.createCameraCaptureUri(context)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        } else {
            pendingAttachment = if (isFa) "مجوز دوربین رد شد" else "Camera permission denied"
        }
    }
    var showRoleDialog by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showComposerTools by remember { mutableStateOf(false) }
    var lastBackPressMillis by remember { mutableLongStateOf(0L) }

    BackHandler(enabled = true) {
        when {
            drawerState.isOpen -> {
                scope.launch { drawerState.close() }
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
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            pendingAttachment = if (isFa) "تصویر پیوست شد" else "Image attached"
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingAttachment = if (isFa) "فایل پیوست شد" else "File attached"
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(modifier = Modifier.widthIn(max = 300.dp)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    NovaLogoMark()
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
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Rounded.Menu, contentDescription = "Menu")
                        }
                    },
                    title = {
                        Column {
                            NovaLogoMark()
                            Text(
                                text = "${settings.selectedModel} • ${totalTokensUsed} tok",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    actions = {
                        StatusPill(
                            text = if (isFa) connectionStatus.labelFa else connectionStatus.labelEn,
                            containerColor = if (settings.apiConfigured) {
                                NovaTeal.copy(alpha = 0.16f)
                            } else {
                                NovaAmber.copy(alpha = 0.18f)
                            },
                            contentColor = if (settings.apiConfigured) NovaTeal else NovaAmber
                        )
                        Box {
                            IconButton(onClick = { showOverflowMenu = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "More")
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(if (isFa) "نقش Agent (${settings.activeRole.labelFa})" else "Role (${settings.activeRole.labelEn})") },
                                    leadingIcon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        showRoleDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isFa) "آزادسازی حافظه مدل" else "Release Model Memory") },
                                    leadingIcon = { Icon(Icons.Rounded.Memory, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        stateHolder.performGlobalRamKill()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isFa) "ارائه‌دهندگان (۳۲ سرویس)" else "Providers (32+)") },
                                    leadingIcon = { Icon(Icons.Rounded.Tune, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        onOpenProviders()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isFa) "تنظیمات" else "Settings") },
                                    leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        onOpenSettings()
                                    }
                                )
                            }
                        }
                    }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(padding)
                    .imePadding()
                    .navigationBarsPadding()
            ) {
                Box(modifier = Modifier.weight(1f)) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                Text(
                                    text = if (isFa) "سلام، امروز چه کاری انجام دهیم؟" else "Hi, what should we build or solve today?",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = if (isFa) {
                                        "دستیار هوشمند محلی و قابل‌ممیزی برای گفتگو، اجرای Agent و مدیریت ابزارها."
                                    } else {
                                        "A transparent, auditable assistant for chat, Agent workflows, and tool control."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Surface(
                                        onClick = { onOpenAgent(inputText) },
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(Icons.Rounded.Psychology, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Text(if (isFa) "شروع Agent" else "Start Agent", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                    Surface(
                                        onClick = onOpenVoice,
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Text(if (isFa) "مکالمه زنده" else "Live Voice", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                    Surface(
                                        onClick = { showRoleDialog = true },
                                        color = MaterialTheme.colorScheme.tertiaryContainer,
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Text(
                                                text = if (isFa) settings.activeRole.labelFa else settings.activeRole.labelEn,
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    items(messages, key = { it.id }) { msg ->
                        ChatBubble(message = msg)
                    }
                }

                if (liveMonitor.isVisible) {
                    AgentLiveMonitorCard(
                        monitor = liveMonitor,
                        language = settings.language,
                        onToggleExpand = { stateHolder.toggleLiveMonitorExpanded() },
                        onCollapse = { stateHolder.collapseLiveMonitor() },
                        onDismiss = { stateHolder.dismissLiveMonitor() },
                        onCancelAgent = { stateHolder.cancelAgent() },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 8.dp, start = 16.dp, end = 16.dp)
                    )
                }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    shadowElevation = 6.dp,
                    shape = RoundedCornerShape(NovaRadii.composer),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        pendingAttachment?.let { label ->
                            StatusPill(
                                text = label,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(start = 6.dp, bottom = 6.dp)
                            )
                        }
                        AnimatedVisibility(
                            visible = showComposerTools,
                            enter = expandVertically(),
                            exit = shrinkVertically()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 6.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = {
                                    showComposerTools = false
                                    imagePicker.launch("image/*")
                                }) {
                                    Icon(Icons.Rounded.Image, contentDescription = "Pick image")
                                }
                                IconButton(onClick = {
                                    showComposerTools = false
                                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        val uri = MediaHelper.createCameraCaptureUri(context)
                                        pendingCameraUri = uri
                                        cameraLauncher.launch(uri)
                                    } else {
                                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                }) {
                                    Icon(Icons.Rounded.PhotoCamera, contentDescription = "Camera")
                                }
                                IconButton(onClick = {
                                    showComposerTools = false
                                    filePicker.launch(arrayOf("*/*"))
                                }) {
                                    Icon(Icons.Rounded.AttachFile, contentDescription = "Attach file")
                                }
                                IconButton(onClick = {
                                    showComposerTools = false
                                    onOpenAgent(inputText)
                                }) {
                                    Icon(
                                        Icons.Rounded.Psychology,
                                        contentDescription = "Launch Agent",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            IconButton(onClick = { showComposerTools = !showComposerTools }) {
                                Icon(
                                    imageVector = if (showComposerTools) Icons.Rounded.Close else Icons.Rounded.Add,
                                    contentDescription = if (isFa) "ابزارها" else "Attachments"
                                )
                            }
                            OutlinedTextField(
                                value = inputText,
                                onValueChange = { inputText = it },
                                placeholder = {
                                    Text(if (isFa) "از NOVA بپرسید…" else "Ask NOVA anything…")
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(NovaRadii.chip),
                                maxLines = 4
                            )
                            IconButton(onClick = onOpenVoice) {
                                Icon(Icons.Rounded.Mic, contentDescription = "Voice")
                            }
                            IconButton(
                                onClick = {
                                    stateHolder.sendUserMessage(inputText, pendingAttachment)
                                    inputText = ""
                                    pendingAttachment = null
                                    showComposerTools = false
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Send",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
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
        monitor = liveMonitor,
        language = settings.language,
        onClose = { stateHolder.collapseLiveMonitor() },
        onCancelAgent = { stateHolder.cancelAgent() }
    )
}

@Composable
private fun ChatBubble(message: ChatMessage) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = if (message.isUser) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            },
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.widthIn(max = 310.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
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
                        color = MaterialTheme.colorScheme.onSurface
                    )
                } else {
                    MarkdownMessageText(
                        markdown = message.text,
                        textColor = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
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
                        Spacer(modifier = Modifier.height(0.dp))
                    }
                    Text(
                        text = message.timestampLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
