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
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import com.example.novaaiagent.ui.components.NovaGlassIconButton as IconButton
import com.example.novaaiagent.ui.components.NovaGlassOutlinedButton as OutlinedButton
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.input.pointer.pointerInput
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
            .novaLiquidGlass(25.dp, panel = true)
            .clickable(onClick = onToggleExpand),
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(25.dp)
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

            NovaReportPreview(
                html = monitor.previewHtml,
                imageBytes = monitor.previewImage,
                isFa = isFa,
                modifier = Modifier.fillMaxWidth().height(if (monitor.previewImage != null || monitor.previewHtml != null) 118.dp else 58.dp)
            )
            Text(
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

    val eventsToShow = monitor.events.filterNot { it.id in dismissedIds }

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
        enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.96f, animationSpec = tween(280)),
        exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.97f, animationSpec = tween(220)),
        modifier = modifier
    ) {
        Surface(
            modifier = Modifier.fillMaxSize().novaGlassBackground(),
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface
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
                    IconButton(onClick = onClose, modifier = Modifier.align(Alignment.CenterEnd).size(48.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = if (isFa) "بستن نمای فعالیت" else "Close Live View",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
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
                            .novaLiquidGlass(18.dp, panel = true)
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
                    text = if (isFa) monitor.statusFa else monitor.statusEn,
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
                    if (monitor.previewImage != null || monitor.previewHtml != null) {
                        item(key = "latest-real-preview") {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(if (isFa) "آخرین پیش‌نمایش دریافت‌شده" else "Latest retrieved preview", style = MaterialTheme.typography.labelMedium)
                                NovaReportPreview(monitor.previewHtml, monitor.previewImage, isFa, Modifier.fillMaxWidth().height(180.dp))
                            }
                        }
                    }
                    if (eventsToShow.isEmpty() && monitor.previewImage == null && monitor.previewHtml == null) {
                        item(key = "no-live-events") {
                            Text(
                                if (isFa) "هنوز فعالیتی برای نمایش وجود ندارد." else "No activity to display yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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
        modifier = Modifier.fillMaxWidth().novaLiquidGlass(25.dp, panel = true),
        shape = RoundedCornerShape(25.dp),
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface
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
        modifier = modifier.novaLiquidGlass(16.dp, panel = true).padding(3.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f)),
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
            modifier = modifier.novaLiquidGlass(16.dp, panel = true).padding(3.dp)
                .clip(RoundedCornerShape(13.dp)),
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

// Keep presentation policy separate from the task lifecycle. The collapsed handle
// is always available, and IME visibility only reduces preview height.
internal data class MiniMonitorPresentation(
    val showHandle: Boolean,
    val showPreview: Boolean,
    val previewHeightDp: Int
)

internal fun miniMonitorPresentation(
    monitor: LiveMonitorState,
    previewRequested: Boolean,
    keyboardVisible: Boolean
): MiniMonitorPresentation = MiniMonitorPresentation(
    showHandle = !monitor.isExpanded,
    showPreview = !monitor.isExpanded && previewRequested,
    previewHeightDp = if (keyboardVisible) 76 else 118
)

internal fun verifiedPreviewUrl(monitor: LiveMonitorState): String? {
    if (monitor.previewImage == null && monitor.previewHtml.isNullOrBlank()) return null
    return monitor.activeUrl?.takeIf { value ->
        runCatching {
            val uri = java.net.URI(value)
            uri.scheme.equals("https", true) && !uri.host.isNullOrBlank() && uri.userInfo == null
        }.getOrDefault(false)
    }
}

@Composable
fun NovaFloatingActivityPanel(
    monitor: LiveMonitorState,
    isFa: Boolean,
    previewExpanded: Boolean,
    onToggle: () -> Unit,
    onDetails: () -> Unit,
    modifier: Modifier = Modifier,
    previewHeight: Dp = 118.dp,
    processingMessage: Boolean = false,
    onOpenPage: (String) -> Unit = {},
    backdrop: NovaGlassBackdrop? = null,
    statusWaterSurface: Modifier? = null
) {
    val page = verifiedPreviewUrl(monitor)
    val visualPreview = monitor.previewImage != null || !monitor.previewHtml.isNullOrBlank()
    val compactStatus = !visualPreview && monitor.events.isEmpty()
    // Capsule for status, broad rounded drop for event text, wider glass frame for visuals.
    val contour = if (visualPreview) 25.dp else if (compactStatus) 42.dp else 36.dp
    val monitorWidth = if (compactStatus) 208.dp else 236.dp
    val latestOnDetails by rememberUpdatedState(onDetails)
    // The mini monitor samples only the chat lane beneath it, never itself.
    val base = MaterialTheme.colorScheme.background
    val sky = if (base.luminance() < 0.35f) Color(0xFF263B59) else Color(0xFFC9DFF3)
    val lensBase = lerp(base, sky, 0.32f)
    val statusColor = when (monitor.activeKind) {
        AgentActionKind.COMPLETED -> NovaGreen
        AgentActionKind.ERROR -> NovaRed
        AgentActionKind.WAITING_APPROVAL -> NovaYellow
        AgentActionKind.BROWSING -> NovaBlue
        else -> NovaPurple
    }
    // Only the actual preview and its small arrow have a surface/input target.
    // The rest of the overlay is transparent to the scrollable chat underneath.
    Column(
        modifier = modifier.widthIn(max = monitorWidth).fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AnimatedVisibility(
            visible = previewExpanded,
            enter = fadeIn(tween(180)) + expandVertically(animationSpec = tween(280), expandFrom = Alignment.Top) +
                scaleIn(initialScale = 0.88f, transformOrigin = TransformOrigin(0.5f, 0f), animationSpec = tween(280)),
            exit = fadeOut(tween(180)) + shrinkVertically(animationSpec = tween(240), shrinkTowards = Alignment.Top) +
                scaleOut(targetScale = 0.92f, transformOrigin = TransformOrigin(0.5f, 0f), animationSpec = tween(240))
        ) {
            val lens = if (backdrop != null) Modifier.novaGlassLens(backdrop, contour, previewExpanded, backdropBase = lensBase)
                else Modifier.background(lensBase.copy(alpha = 0.72f), RoundedCornerShape(contour))
            // Only the text/activity monitor uses the water material; web/image previews
            // retain their existing glass lens and image clipping.
            val statusWater = statusWaterSurface != null && !visualPreview
            val material = if (statusWater) requireNotNull(statusWaterSurface)
                else lens.novaLiquidGlass(contour, panel = true)
            Surface(
                modifier = Modifier.fillMaxWidth().then(material).clickable(enabled = page != null,
                    onClickLabel = if (isFa) "باز کردن صفحه دریافت‌شده" else "Open retrieved page"
                ) { page?.let(onOpenPage) }.pointerInput(page) {
                    var distance = 0f
                    val threshold = 64.dp.toPx()
                    detectVerticalDragGestures(
                        onDragStart = { distance = 0f },
                        onDragCancel = { distance = 0f },
                        onDragEnd = { if (distance >= threshold) {
                            if (page != null) onOpenPage(page) else latestOnDetails()
                        } },
                        onVerticalDrag = { change, amount ->
                            change.consume()
                            distance += amount
                        }
                    )
                },
                shape = RoundedCornerShape(contour),
                color = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Column(
                    Modifier.padding(horizontal = if (visualPreview) 10.dp else 15.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(statusColor))
                        Text(
                            text = if (processingMessage && monitor.events.isEmpty()) {
                                if (isFa) "در حال پردازش پیام…" else "Processing message…"
                            } else {
                                if (isFa) monitor.statusFa else monitor.statusEn
                            },
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(
                            onClick = { if (page != null) onOpenPage(page) else latestOnDetails() },
                            modifier = Modifier.size(36.dp), integrated = true
                        ) {
                            Icon(Icons.Rounded.OpenInFull,
                                if (isFa) "گسترش مانیتور" else "Expand monitor",
                                modifier = Modifier.size(18.dp))
                        }
                    }
                    if (monitor.previewImage != null || !monitor.previewHtml.isNullOrBlank()) {
                        NovaReportPreview(monitor.previewHtml, monitor.previewImage, isFa,
                            Modifier.fillMaxWidth().height(previewHeight))
                        if (page != null) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Rounded.Lock, contentDescription = null,
                                    modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(page, modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    } else {
                        val latest = monitor.events.lastOrNull()
                        val busy = processingMessage || (latest != null && monitor.activeKind in
                            setOf(AgentActionKind.THINKING, AgentActionKind.BROWSING, AgentActionKind.TOOL_CALL))
                        if (busy) androidx.compose.material3.LinearProgressIndicator(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)))
                        monitor.events.takeLast(2).forEach { event ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val eventColor = when (event.kind) {
                                    AgentActionKind.COMPLETED -> NovaGreen
                                    AgentActionKind.ERROR -> NovaRed
                                    AgentActionKind.BROWSING -> NovaBlue
                                    AgentActionKind.WAITING_APPROVAL -> NovaYellow
                                    else -> NovaPurple
                                }
                                Box(Modifier.size(6.dp).clip(CircleShape).background(eventColor))
                                Text(if (isFa) event.titleFa else event.titleEn,
                                    modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(event.timestampLabel, style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                        val detail = latest?.detail.orEmpty()
                        if (detail.isNotBlank() || monitor.events.isEmpty()) {
                            Text(
                                detail.ifBlank {
                                    if (isFa) "آماده‌ام. با شروع گفتگو یا کار، مراحل را اینجا می‌بینی."
                                    else "Ready. Chat and task progress will appear here."
                                },
                                modifier = Modifier.fillMaxWidth()
                                    .then(if (statusWater) Modifier else Modifier.novaLiquidGlass(14.dp))
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = if (previewHeight < 110.dp) 2 else 4,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
        // The small arrow is directly below the preview (or logo when collapsed).
        // Keep the existing swipe and reopen handle, with the shared glass touch feedback.
        IconButton(onClick = onToggle, modifier = Modifier.size(40.dp), integrated = true) {
            Icon(
                imageVector = if (previewExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = if (previewExpanded) {
                    if (isFa) "جمع کردن مانیتور" else "Collapse monitor"
                } else {
                    if (isFa) "باز کردن مانیتور" else "Open monitor"
                },
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
    val shape = RoundedCornerShape(26.dp)
    Surface(
        modifier = modifier.fillMaxWidth().novaLiquidGlass(26.dp, panel = true),
        shape = shape,
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(if (isFa) "پیش‌نمایش وب در گزارش" else "NOVA Web Monitor",
                    style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                IconButton(onClick = onOpenBrowser) {
                    Icon(Icons.Rounded.OpenInFull, if (isFa) "باز کردن مرورگر" else "Expand browser")
                }
            }
            if (!html.isNullOrBlank() || imageBytes != null) {
                // A fetched image is not a screenshot. Prefer it when available; keep HTML offline otherwise.
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onOpenBrowser)) {
                    NovaReportPreview(if (imageBytes == null) html else null, imageBytes, isFa,
                        Modifier.fillMaxWidth().height(220.dp))
                }
                Text(if (imageBytes != null) (if (isFa) "تصویر دریافت‌شده از سایت • پیش‌نمایش گزارش" else "Retrieved website image • report preview")
                    else (if (isFa) "پیش‌نمایش ایستای گزارش" else "Static report preview"),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Surface(modifier = Modifier.fillMaxWidth().novaLiquidGlass(20.dp),
                shape = RoundedCornerShape(20.dp), color = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurface) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Lock, if (isFa) "آدرس HTTPS" else "HTTPS address", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(url, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            OutlinedButton(onClick = onOpenBrowser, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
                Icon(Icons.Rounded.OpenInFull, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isFa) "باز کردن مرورگر زنده" else "Open live browser")
            }
        }
    }
}
