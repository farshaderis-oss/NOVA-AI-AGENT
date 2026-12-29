package com.example.novaaiagent.feature.chat

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovaQuickTools(
    isFa: Boolean,
    memoryEnabled: Boolean,
    onDismiss: () -> Unit,
    onPhoto: () -> Unit,
    onCamera: () -> Unit,
    onFile: () -> Unit,
    onImage: () -> Unit,
    onVideo: () -> Unit,
    onMusic: () -> Unit,
    onWorkspace: () -> Unit,
    onResearch: () -> Unit,
    onLearning: () -> Unit,
    onMemory: () -> Unit,
    onAgent: () -> Unit,
    onConnections: () -> Unit,
    onTools: () -> Unit,
    activitiesOnly: Boolean = false,
    onVoice: (() -> Unit)? = null,
    onChat: (() -> Unit)? = null,
    onCoding: (() -> Unit)? = null,
    onScripting: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)) {
        Column(
            Modifier.fillMaxWidth().fillMaxHeight(0.88f)
                .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(if (activitiesOnly) (if (isFa) "فعالیت‌ها" else "Activities") else (if (isFa) "افزودن به گفتگو" else "Add to chat"), style = MaterialTheme.typography.titleLarge)
            if (!activitiesOnly) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickTile(Modifier.weight(1f), Icons.Rounded.Image, if (isFa) "تصاویر" else "Photos", onPhoto)
                QuickTile(Modifier.weight(1f), Icons.Rounded.PhotoCamera, if (isFa) "دوربین" else "Camera", onCamera)
                QuickTile(Modifier.weight(1f), Icons.Rounded.AttachFile, if (isFa) "فایل‌ها" else "Files", onFile)
            }
            if (onChat != null) QuickRow(Icons.Rounded.ChatBubbleOutline, if (isFa) "گفتگوی عادی" else "Chat", if (isFa) "پرسش و پاسخ روزمره" else "Everyday conversation", onChat)
            if (onVoice != null) QuickRow(Icons.Rounded.GraphicEq, if (isFa) "مکالمه صوتی" else "Voice conversation", if (isFa) "گفتگوی زنده" else "Live voice", onVoice)
            Text(if (isFa) "ساخت محتوا" else "Create", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            QuickRow(Icons.Rounded.Image, if (isFa) "ساخت تصویر" else "Create images", if (isFa) "نیازمند سرویس تصویری" else "Requires a media provider", onImage)
            QuickRow(Icons.Rounded.Videocam, if (isFa) "ساخت ویدیو" else "Create videos", if (isFa) "نیازمند سرویس ویدیو" else "Requires a video provider", onVideo)
            QuickRow(Icons.Rounded.MusicNote, if (isFa) "ساخت موسیقی" else "Create music", if (isFa) "نیازمند سرویس صوتی" else "Requires an audio provider", onMusic)
            HorizontalDivider()
            Text(if (isFa) "کار و یادگیری" else "Work & research", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            if (onCoding != null) QuickRow(Icons.Rounded.Code, if (isFa) "برنامه‌نویسی" else "Programming", if (isFa) "طراحی، نوشتن کد و رفع خطا" else "Design, code and debug", onCoding)
            if (onScripting != null) QuickRow(Icons.Rounded.Terminal, if (isFa) "اسکریپت‌نویسی" else "Scripting", if (isFa) "پایتون، Bash، PowerShell و اتوماسیون" else "Python, Bash, PowerShell and automation", onScripting)
            QuickRow(Icons.Rounded.Edit, if (isFa) "محیط کاری" else "Workspace", if (isFa) "نوشتن و کدنویسی" else "Write and code", onWorkspace)
            QuickRow(Icons.Rounded.Search, if (isFa) "تحقیقات عمیق" else "Deep research", if (isFa) "حالت تحلیلگر" else "Analyst mode", onResearch)
            QuickRow(Icons.Rounded.School, if (isFa) "یادگیری هدایت‌شده" else "Guided learning", if (isFa) "راهنمای گام‌به‌گام" else "Step-by-step chat", onLearning)
            HorizontalDivider()
            Text(if (isFa) "نووای شما" else "Your NOVA", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.Memory, contentDescription = null)
                Column(Modifier.weight(1f)) {
                    Text(if (isFa) "حافظه شخصی" else "Personal memory")
                    Text(if (isFa) "ذخیره ترجیحات" else "Remember your preferences", style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = memoryEnabled, onCheckedChange = { onMemory() })
            }
            QuickRow(Icons.Rounded.Psychology, if (isFa) "فضای Agent" else "Agent Work", if (isFa) "اجرای مأموریت‌ها" else "Run and monitor tasks", onAgent)
            QuickRow(Icons.Rounded.Link, if (isFa) "اتصالات" else "Connections", if (isFa) "سرویس‌ها و مرورگر" else "Services and browser", onConnections)
            QuickRow(Icons.Rounded.Build, if (isFa) "همه ابزارها" else "All tools", if (isFa) "ابزارهای دستگاه" else "Device tools", onTools)
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun QuickTile(modifier: Modifier, icon: ImageVector, label: String, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant) {
        Column(Modifier.padding(vertical = 22.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(26.dp))
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun QuickRow(icon: ImageVector, label: String, detail: String, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(26.dp), tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleMedium)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
