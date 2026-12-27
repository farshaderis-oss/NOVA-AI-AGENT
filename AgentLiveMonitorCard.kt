package com.example.novaaiagent.ui.components

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
    val pulse = rememberInfiniteTransition(label = "novaPiPPulse")
    val cursorProgress by pulse.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Reverse),
        label = "cursor"
    )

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

            // Mini live viewport thumbnail inside PiP card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
                contentAlignment = Alignment.Center
            ) {
                MiniToolPreviewCanvas(
                    cursorProgress = cursorProgress,
                    accentColor = statusColor,
                    isActive = monitor.activeKind != AgentActionKind.COMPLETED && monitor.activeKind != AgentActionKind.ERROR
                )
                Text(
                    text = monitor.activeToolName
                        ?: (if (isFa) monitor.statusFa else monitor.statusEn),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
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
        enter = fadeIn(tween(220)),
        exit = fadeOut(tween(180)),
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
                    itemsIndexed(eventsToShow, key = { _, e -> e.id }) { idx, event ->
                        val isWeb = !event.url.isNullOrBlank() || event.kind == AgentActionKind.BROWSING
                        val isReplaying = replayingEventId == event.id
                        LiveActivityCard21838(
                            event = event,
                            isWeb = isWeb,
                            isFa = isFa,
                            isLatest = idx == 0,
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
    val pulse = rememberInfiniteTransition(label = "cardCursor")
    val progress by pulse.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Reverse),
        label = "p"
    )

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

            // Rounded live preview viewport (WebView for https:// URLs or animated preview canvas)
            if (isWeb || isLatest || isReplaying) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(152.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                ) {
                    val safeUrl = event.url?.takeIf { it.startsWith("https://") }
                    if (safeUrl != null) {
                        SafeLiveWebPreview(url = safeUrl, modifier = Modifier.fillMaxSize())
                    } else {
                        MiniToolPreviewCanvas(
                            cursorProgress = if (isReplaying) (replayPhase / 3f).coerceIn(0f, 1f) else progress,
                            accentColor = accent,
                            isActive = isLatest || isReplaying
                        )
                    }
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
private fun MiniToolPreviewCanvas(
    cursorProgress: Float,
    accentColor: Color,
    isActive: Boolean
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val pad = 16.dp.toPx()
        // Simulated clean skeleton document lines
        val barWidths = listOf(0.55f, 0.85f, 0.70f, 0.45f)
        barWidths.forEachIndexed { idx, wFrac ->
            val y = pad + idx * 14.dp.toPx()
            if (y < size.height - 20.dp.toPx()) {
                drawLine(
                    color = accentColor.copy(alpha = if (idx == 0) 0.35f else 0.16f),
                    start = Offset(pad, y),
                    end = Offset(pad + (size.width - pad * 2) * wFrac, y),
                    strokeWidth = 6.dp.toPx()
                )
            }
        }
        // Virtual pointer + subtle click ripple
        if (isActive) {
            val px = pad + (size.width - pad * 2) * (0.2f + 0.6f * cursorProgress)
            val py = pad + (size.height - pad * 2) * (0.3f + 0.4f * (1f - cursorProgress))
            drawCircle(
                color = accentColor.copy(alpha = 0.22f),
                radius = 12.dp.toPx(),
                center = Offset(px, py)
            )
            drawCircle(
                color = accentColor,
                radius = 4.dp.toPx(),
                center = Offset(px, py)
            )
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SafeLiveWebPreview(url: String, modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = false
                settings.domStorageEnabled = false
                webViewClient = WebViewClient()
                loadUrl(url)
            }
        },
        update = { wv ->
            if (wv.url != url) wv.loadUrl(url)
        }
    )
}
