package com.example.novaaiagent.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.view.MotionEvent
import androidx.compose.foundation.Image
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HighlightOff
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.novaaiagent.domain.model.AgentActionEvent
import com.example.novaaiagent.domain.model.AgentActionKind
import com.example.novaaiagent.domain.model.AppLanguage
import com.example.novaaiagent.domain.model.LiveMonitorState
import com.example.novaaiagent.ui.theme.NovaBlue
import com.example.novaaiagent.ui.theme.NovaGreen
import com.example.novaaiagent.ui.theme.NovaPurple
import com.example.novaaiagent.ui.theme.NovaRed
import com.example.novaaiagent.ui.theme.NovaYellow
import kotlinx.coroutines.delay

/** Show real retrieved visuals when available, otherwise the recorded operation feed. */
@Composable
fun NovaLiveMonitorContent(
    monitor: LiveMonitorState,
    isFa: Boolean,
    modifier: Modifier = Modifier,
    maxOperations: Int = 3
) {
    if (monitor.hasVisualPreview) {
        NovaReportPreview(monitor.previewHtml, monitor.previewImage, isFa, modifier)
        return
    }

    val operations = monitor.recentOperations(maxOperations)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = if (isFa) monitor.statusFa else monitor.statusEn,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        operations.forEachIndexed { index, event ->
            val accent = when (event.kind) {
                AgentActionKind.ERROR -> NovaRed
                AgentActionKind.COMPLETED -> NovaGreen
                AgentActionKind.WAITING_APPROVAL -> NovaYellow
                else -> if (index == 0) NovaPurple else MaterialTheme.colorScheme.onSurfaceVariant
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = when (event.kind) {
                        AgentActionKind.BROWSING -> Icons.Rounded.Language
                        AgentActionKind.ERROR -> Icons.Rounded.HighlightOff
                        else -> Icons.Rounded.Terminal
                    },
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = if (isFa) event.titleFa else event.titleEn,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (index == 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        if (operations.isEmpty()) {
            val summary = if (isFa) monitor.thinkingSummaryFa else monitor.thinkingSummaryEn
            if (summary.isNotBlank()) {
                Text(summary, style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun AgentLiveMonitorCard(
    monitor: LiveMonitorState,
    language: AppLanguage,
    onToggleExpand: () -> Unit,
    onCollapse: () -> Unit,
    onDismiss: () -> Unit,
    onCancelAgent: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isFa = language == AppLanguage.FA
    if (!monitor.isVisible) return

    val statusColor = when (monitor.activeKind) {
        AgentActionKind.COMPLETED -> NovaGreen
        AgentActionKind.ERROR -> NovaRed
        AgentActionKind.WAITING_APPROVAL -> NovaYellow
        AgentActionKind.BROWSING -> NovaBlue
        else -> NovaPurple
    }

    // Compact floating PiP preview card centered near the top of ChatScreen (matching 21623.jpg)
    Surface(
        modifier = modifier
            .shadow(10.dp, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .border(1.dp, statusColor.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
            .clickable(onClick = onToggleExpand),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        shape = RoundedCornerShape(22.dp)
    ) {
        Column(
            modifier = Modifier
                .width(236.dp)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Text(
                        text = if (isFa) monitor.activeKind.labelFa else monitor.activeKind.labelEn,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Expand",
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            NovaLiveMonitorContent(
                monitor = monitor,
                isFa = isFa,
                modifier = Modifier.fillMaxWidth().height(118.dp)
            )
            if (monitor.hasVisualPreview) Text(
                text = if (isFa) monitor.statusFa else monitor.statusEn,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Full-screen expanded Live View / Activity Center matching screenshot 21838.jpg exactly:
 * - Top header: circular X close button, centered glowing NOVA emblem + title + live subtitle.
 * - Clean scrollable stack of soft rounded cards (1 card per active or recent step/event).
 * - Leading icon (terminal >_ or globe), bold title, rounded live preview viewport (WebView or animated canvas),
 *   Persian detail text, bold current action line, and bottom Undo/Replay + Cancel/Dismiss icons.
 */
@Composable
fun ExpandedLiveViewOverlay(
    monitor: LiveMonitorState,
    language: AppLanguage,
    onClose: () -> Unit,
    onCancelAgent: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isFa = language == AppLanguage.FA
    BackHandler(enabled = monitor.isExpanded) { onClose() }

    val dismissedIds = remember { mutableStateListOf<String>() }
    var replayingEventId by remember { mutableStateOf<String?>(null) }
    var replayIndex by remember { mutableIntStateOf(0) }

    val eventsToShow = if (monitor.events.isNotEmpty()) {
        monitor.events.filterNot { it.id in dismissedIds }
    } else {
        listOf(
            AgentActionEvent(
                id = "live-current",
                kind = monitor.activeKind,
                titleFa = monitor.activeToolName ?: monitor.statusFa,
                titleEn = monitor.activeToolName ?: monitor.statusEn,
                detail = if (isFa) monitor.thinkingSummaryFa.ifBlank { monitor.statusFa } else monitor.thinkingSummaryEn.ifBlank { monitor.statusEn },
                url = monitor.activeUrl,
                timestampLabel = ""
            )
        )
    }

    LaunchedEffect(replayingEventId) {
        if (replayingEventId != null) {
            replayIndex = 1
            delay(650)
            replayIndex = 2
            delay(650)
            replayIndex = 3
            delay(750)
            replayingEventId = null
        }
    }

    AnimatedVisibility(
        visible = monitor.isExpanded,
        enter = scaleIn(tween(340, easing = FastOutSlowInEasing), initialScale = 0.82f, transformOrigin = TransformOrigin(0.5f, 0f)) + fadeIn(tween(240)),
        exit = scaleOut(tween(300, easing = FastOutSlowInEasing), targetScale = 0.82f, transformOrigin = TransformOrigin(0.5f, 0f)) + fadeOut(tween(200)),
        modifier = modifier
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header with circular X button
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 6.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 3.dp,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(42.dp)
                            .clickable(onClick = onClose)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close Live View",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    // Centered glowing NOVA emblem
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(56.dp)
                            .background(
                                Brush.linearGradient(listOf(NovaBlue, NovaPurple, NovaGreen)),
                                shape = RoundedCornerShape(18.dp)
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "NOVA",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                Text(
                    text = "NOVA",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isFa) monitor.activeKind.labelFa else monitor.activeKind.labelEn,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(14.dp))

                // Scrollable stack of soft rounded cards (21838.jpg)
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (monitor.hasVisualPreview) {
                        item(key = "latest-real-preview") {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(if (isFa) "آخرین پیش‌نمایش دریافت‌شده" else "Latest retrieved preview", style = MaterialTheme.typography.labelMedium)
                                NovaReportPreview(monitor.previewHtml, monitor.previewImage, isFa, Modifier.fillMaxWidth().height(180.dp))
                            }
                        }
                    }
                    itemsIndexed(eventsToShow, key = { _, e -> e.id }) { idx, event ->
                        val isWeb = !event.url.isNullOrBlank() || event.kind == AgentActionKind.BROWSING
                        val isReplaying = replayingEventId == event.id
                        LiveActivityCard21838(
                            event = event,
                            isWeb = isWeb,
                            isFa = isFa,
                            isLatest = idx == eventsToShow.lastIndex,
                            isReplaying = isReplaying,
                            replayPhase = if (isReplaying) replayIndex else 0,
                            onReplay = { replayingEventId = event.id },
                            onDismissOrStop = {
                                if (monitor.activeKind == AgentActionKind.TOOL_CALL ||
                                    monitor.activeKind == AgentActionKind.BROWSING ||
                                    monitor.activeKind == AgentActionKind.THINKING
                                ) {
                                    onCancelAgent()
                                } else {
                                    dismissedIds.add(event.id)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveActivityCard21838(
    event: AgentActionEvent,
    isWeb: Boolean,
    isFa: Boolean,
    isLatest: Boolean,
    isReplaying: Boolean,
    replayPhase: Int,
    onReplay: () -> Unit,
    onDismissOrStop: () -> Unit
) {
    val accent = when (event.kind) {
        AgentActionKind.COMPLETED -> NovaGreen
        AgentActionKind.ERROR -> NovaRed
        AgentActionKind.BROWSING -> NovaBlue
        else -> NovaPurple
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top row: crisp leading icon (>_ terminal or globe) + bold title
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (isWeb) Icons.Rounded.Language else Icons.Rounded.Terminal,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = if (isFa) event.titleFa else event.titleEn,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isReplaying) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Replaying",
                        tint = NovaBlue,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Live description text below preview
            if (event.detail.isNotBlank()) {
                Text(
                    text = event.detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Bold current action line right below
            val actionLine = if (isReplaying) {
                if (isFa) "بازپخش مرحله ($replayPhase/3)…" else "Replaying step ($replayPhase/3)…"
            } else {
                when (event.kind) {
                    AgentActionKind.BROWSING -> if (isFa) "در حال باز کردن صفحه وب…" else "Opening web page…"
                    AgentActionKind.TOOL_CALL -> if (isFa) "در حال اجرای ابزار داخلی…" else "Executing internal tool…"
                    AgentActionKind.COMPLETED -> if (isFa) "مرحله با موفقیت ثبت شد" else "Step recorded successfully"
                    AgentActionKind.ERROR -> if (isFa) "خطا در اجرای این مرحله" else "Step encountered an error"
                    else -> if (isFa) event.kind.labelFa else event.kind.labelEn
                }
            }
            Text(
                text = actionLine,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Bottom corner action buttons: Undo/Replay + Stop/Cancel/Dismiss
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onReplay) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = if (isFa) "بازپخش مرحله" else "Replay step",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(onClick = onDismissOrStop) {
                    Icon(
                        imageVector = Icons.Rounded.HighlightOff,
                        contentDescription = if (isFa) "توقف یا بستن کارت" else "Stop or dismiss",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun NovaActivityImage(
    imageBytes: ByteArray?,
    isFa: Boolean,
    modifier: Modifier = Modifier
) {
    val bitmap by produceState<Bitmap?>(null, imageBytes) {
        value = withContext(Dispatchers.IO) {
            val bytes = imageBytes ?: return@withContext null
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
                var sample = 1
                while (bounds.outWidth / sample > 640 || bounds.outHeight / sample > 640) sample *= 2
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            }.getOrNull()
        }
    }
    Box(
        modifier = modifier.clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center
    ) {
        val frame = bitmap
        if (imageBytes != null && frame != null) {
            Image(
                bitmap = frame.asImageBitmap(),
                contentDescription = if (isFa) "تصویر واقعی دریافت‌شده از صفحه" else "Actual retrieved page image",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(20.dp))
                Text(
                    if (imageBytes == null) {
                        if (isFa) "هنوز تصویری دریافت نشده" else "No image received yet"
                    } else {
                        if (isFa) "در حال آماده‌سازی تصویر یا پیش‌نمایش ناموجود" else "Preparing image or preview unavailable"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
        }
    }
}


/** Read-only, network-disabled rendering of the actual fetched HTML excerpt.
 * It is a static preview, not a remote browser session or a screenshot of another app.
 */
@Composable
fun NovaReportPreview(html: String?, imageBytes: ByteArray?, isFa: Boolean, modifier: Modifier = Modifier) {
    if (html.isNullOrBlank()) {
        NovaActivityImage(imageBytes, isFa, modifier)
        return
    }
    key(html) {
        AndroidView(
            modifier = modifier.clip(RoundedCornerShape(14.dp))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
            factory = { context ->
                object : WebView(context) {
                    // The surrounding chat list, not this read-only preview, handles scrolling.
                    override fun onTouchEvent(event: MotionEvent): Boolean = false
                }.apply {
                    settings.javaScriptEnabled = false
                    settings.domStorageEnabled = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.blockNetworkLoads = true
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    settings.setSupportMultipleWindows(false)
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    isFocusable = false
                    contentDescription = if (isFa) "پیش‌نمایش ایستای صفحه دریافت‌شده" else "Static preview of retrieved page"
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true
                    }
                    loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
                }
            },
            onReset = null,
            onRelease = { view -> view.stopLoading(); view.destroy() }
        )
    }
}

@Composable
fun NovaFloatingActivityPanel(
    monitor: LiveMonitorState,
    isFa: Boolean,
    previewExpanded: Boolean,
    onToggle: () -> Unit,
    onDetails: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.widthIn(max = 254.dp),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 6.dp,
        tonalElevation = 2.dp
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                modifier = Modifier.clickable(onClick = onToggle).padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isFa) monitor.activeKind.labelFa else monitor.activeKind.labelEn,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = if (isFa) "باز یا بسته کردن پیش‌نمایش" else "Toggle preview")
            }
            if (previewExpanded) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp)) {
                    NovaLiveMonitorContent(monitor, isFa, Modifier.fillMaxWidth().height(124.dp))
                    TextButton(onClick = onDetails, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Text(if (isFa) "جزئیات فعالیت" else "Activity details")
                    }
                }
            }
        }
    }
}

@Composable
fun NovaFinalReportCard(
    url: String,
    html: String?,
    imageBytes: ByteArray?,
    isFa: Boolean,
    onOpenBrowser: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text(if (isFa) "پیش‌نمایش وب در گزارش" else "Web preview in report", style = MaterialTheme.typography.titleSmall)
            if (html != null || imageBytes != null) {
                NovaReportPreview(html, imageBytes, isFa, Modifier.fillMaxWidth().height(220.dp))
                Text(if (html != null) (if (isFa) "نسخهٔ ایستای محتوای دریافت‌شده" else "Static rendering of retrieved content") else (if (isFa) "تصویر دریافت‌شده از صفحه" else "Image retrieved from the page"), style = MaterialTheme.typography.labelSmall)
            }
            Text(url, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = onOpenBrowser, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isFa) "مشاهده مرورگر" else "View browser")
            }
        }
    }
}
