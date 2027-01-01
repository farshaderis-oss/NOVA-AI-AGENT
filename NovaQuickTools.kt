package com.example.novaaiagent.feature.chat

import com.example.novaaiagent.ui.components.novaWaterPanel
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
import androidx.compose.ui.graphics.Color

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovaQuickTools(
    isFa: Boolean,
    memoryEnabled: Boolean,
    capabilities: com.example.novaaiagent.core.ai.ChatCapabilities,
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
    onTools: () -> Unit
) {
    val unavailable = if (isFa) "در مدل فعلی در دسترس نیست" else "Unavailable for this model"
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState,
        // Independent sheet windows cannot sample the live main Compose backdrop.
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.12f),
        modifier = Modifier.novaWaterPanel(seed = 32, contrast = true),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)) {
        Column(
            Modifier.fillMaxWidth().fillMaxHeight(0.88f)
                .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(if (isFa) "افزودن به گفتگو" else "Add to chat", style = MaterialTheme.typography.titleLarge)
            // Keep the approved menu geometry stable when the selected model changes.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickTile(Modifier.weight(1f), Icons.Rounded.Image, if (isFa) "تصاویر" else "Photos", onPhoto, enabled = capabilities.imageInput)
                QuickTile(Modifier.weight(1f), Icons.Rounded.PhotoCamera, if (isFa) "دوربین" else "Camera", onCamera, enabled = capabilities.imageInput)
                QuickTile(Modifier.weight(1f), Icons.Rounded.AttachFile, if (isFa) "فایل‌ها" else "Files", onFile, enabled = capabilities.fileInput)
            }
            Text(if (isFa) "ساخت محتوا" else "Create", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            QuickRow(Icons.Rounded.Image, if (isFa) "ساخت تصویر" else "Create images", if (isFa) "نیازمند سرویس تصویری" else "Requires a media provider", onImage)
            QuickRow(Icons.Rounded.Videocam, if (isFa) "ساخت ویدیو" else "Create videos", if (isFa) "نیازمند سرویس ویدیو" else "Requires a video provider", onVideo)
            QuickRow(Icons.Rounded.MusicNote, if (isFa) "ساخت موسیقی" else "Create music", if (isFa) "نیازمند سرویس صوتی" else "Requires an audio provider", onMusic)
            HorizontalDivider()
            Text(if (isFa) "کار و یادگیری" else "Work & research", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            QuickRow(Icons.Rounded.Edit, if (isFa) "محیط کاری" else "Workspace", if (!capabilities.advancedWork) unavailable else if (isFa) "نوشتن و کدنویسی" else "Write and code", onWorkspace, enabled = capabilities.advancedWork)
            QuickRow(Icons.Rounded.Search, if (isFa) "تحقیقات عمیق" else "Deep research", if (!capabilities.advancedWork) unavailable else if (isFa) "حالت تحلیلگر" else "Analyst mode", onResearch, enabled = capabilities.advancedWork)
            QuickRow(Icons.Rounded.School, if (isFa) "یادگیری هدایت‌شده" else "Guided learning", if (!capabilities.advancedWork) unavailable else if (isFa) "راهنمای گام‌به‌گام" else "Step-by-step chat", onLearning, enabled = capabilities.advancedWork)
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
private fun QuickTile(modifier: Modifier, icon: ImageVector, label: String, onClick: () -> Unit, enabled: Boolean = true) {
    val contentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.38f)
    Surface(onClick = onClick, enabled = enabled, modifier = modifier.novaWaterPanel(seed = 20), contentColor = contentColor, shape = RoundedCornerShape(20.dp),
        color = Color.Transparent) {
        Column(Modifier.padding(vertical = 22.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(26.dp))
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun QuickRow(icon: ImageVector, label: String, detail: String, onClick: () -> Unit, enabled: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    val contentColor = colors.onSurface.copy(alpha = if (enabled) 1f else 0.38f)
    Surface(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().novaWaterPanel(seed = 20), color = Color.Transparent, contentColor = contentColor, shape = RoundedCornerShape(20.dp)) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(26.dp), tint = colors.primary.copy(alpha = if (enabled) 1f else 0.38f))
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleMedium)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.38f))
            }
        }
    }
}
