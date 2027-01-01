package com.example.novaaiagent.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.novaaiagent.domain.model.AgentLifecycleState
import com.example.novaaiagent.domain.model.AgentStep
import com.example.novaaiagent.domain.model.AppLanguage
import com.example.novaaiagent.ui.theme.NovaAmber
import com.example.novaaiagent.ui.theme.NovaBlue
import com.example.novaaiagent.ui.theme.NovaRed
import com.example.novaaiagent.ui.theme.NovaTeal

private data class GraphNodeData(
    val id: Int,
    val label: String,
    val status: AgentLifecycleState,
    val detail: String,
    val durationMs: Long
)

@Composable
fun AgentGraphStatusCard(
    providerLabel: String,
    maskedKey: String,
    activeModel: String,
    failoverPath: String?,
    lifecycle: AgentLifecycleState,
    userRequest: String,
    steps: List<AgentStep>,
    finalSummary: String,
    language: AppLanguage,
    modifier: Modifier = Modifier
) {
    val isFa = language == AppLanguage.FA
    val nodes = remember(steps, lifecycle, userRequest, finalSummary, isFa) {
        buildList {
            add(
                GraphNodeData(
                    id = 0,
                    label = if (isFa) "ورودی" else "Prompt",
                    status = if (userRequest.isNotBlank()) AgentLifecycleState.COMPLETED else AgentLifecycleState.IDLE,
                    detail = userRequest.ifBlank { if (isFa) "درخواستی ثبت نشده" else "No prompt yet" },
                    durationMs = 0L
                )
            )
            add(
                GraphNodeData(
                    id = 1,
                    label = if (isFa) "برنامه‌ریزی" else "Plan",
                    status = if (steps.isNotEmpty()) AgentLifecycleState.COMPLETED else lifecycle,
                    detail = if (isFa) "تحلیل هدف و انتخاب ${steps.size} ابزار" else "Intent analysis & ${steps.size} tool(s)",
                    durationMs = 0L
                )
            )
            steps.forEach { step ->
                add(
                    GraphNodeData(
                        id = step.index + 1,
                        label = step.toolName.take(10),
                        status = step.status,
                        detail = step.output ?: (if (isFa) step.titleFa else step.titleEn),
                        durationMs = step.durationMs
                    )
                )
            }
            add(
                GraphNodeData(
                    id = steps.size + 2,
                    label = if (isFa) "خلاصه" else "Summary",
                    status = when (lifecycle) {
                        AgentLifecycleState.COMPLETED -> AgentLifecycleState.COMPLETED
                        AgentLifecycleState.FAILED, AgentLifecycleState.CANCELLED -> lifecycle
                        else -> AgentLifecycleState.IDLE
                    },
                    detail = finalSummary,
                    durationMs = 0L
                )
            )
        }
    }

    var selectedNodeId by remember(nodes.size) { mutableIntStateOf(nodes.lastOrNull()?.id ?: 0) }
    val selectedNode = nodes.find { it.id == selectedNodeId } ?: nodes.first()

    val pulseTransition = rememberInfiniteTransition(label = "node_pulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(750),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Surface(
        color = androidx.compose.ui.graphics.Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(24.dp),
        modifier = modifier.fillMaxWidth().novaWaterPanel(seed = 23)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Active Connection Header
            Surface(
                color = androidx.compose.ui.graphics.Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().novaWaterPanel(seed = 23)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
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
                            Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp), tint = NovaTeal)
                            Text(
                                text = "$providerLabel • $maskedKey",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    Text(
                        text = (if (isFa) "مدل فعال: " else "Active model: ") + activeModel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!failoverPath.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(14.dp), tint = NovaAmber)
                            Text(
                                text = "Failover: $failoverPath",
                                style = MaterialTheme.typography.labelSmall,
                                color = NovaAmber,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Text(
                text = if (isFa) "نمودار اجرای Agent (برای جزئیات روی گره بزنید)" else "Execution Pipeline (tap a node for details)",
                style = MaterialTheme.typography.titleSmall
            )

            // Interactive Horizontal Pipeline Graph
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically
            ) {
                nodes.forEachIndexed { idx, node ->
                    val nodeColor = when (node.status) {
                        AgentLifecycleState.COMPLETED -> NovaTeal
                        AgentLifecycleState.RUNNING,
                        AgentLifecycleState.PLANNING,
                        AgentLifecycleState.RETRYING -> NovaBlue
                        AgentLifecycleState.WAITING_APPROVAL,
                        AgentLifecycleState.PAUSED -> NovaAmber
                        AgentLifecycleState.FAILED,
                        AgentLifecycleState.CANCELLED -> NovaRed
                        else -> MaterialTheme.colorScheme.outline
                    }
                    val isActiveNode = node.status == AgentLifecycleState.RUNNING ||
                        node.status == AgentLifecycleState.PLANNING
                    val isSelected = node.id == selectedNodeId

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(72.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isSelected) nodeColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface
                            )
                            .clickable { selectedNodeId = node.id }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .alpha(if (isActiveNode) pulse else 1f)
                                .clip(CircleShape)
                                .background(nodeColor.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(nodeColor)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = node.label,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (node.durationMs > 0L) {
                            Text(
                                text = "${node.durationMs}ms",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (idx < nodes.lastIndex) {
                        val lineColor = if (node.status == AgentLifecycleState.COMPLETED) NovaTeal else MaterialTheme.colorScheme.outline
                        Canvas(
                            modifier = Modifier
                                .width(22.dp)
                                .height(16.dp)
                        ) {
                            val cy = size.height / 2f
                            drawLine(
                                color = lineColor,
                                start = Offset(0f, cy),
                                end = Offset(size.width, cy),
                                strokeWidth = 5f,
                                cap = StrokeCap.Round
                            )
                        }
                    }
                }
            }

            // Selected Node Detail Panel
            Surface(
                color = androidx.compose.ui.graphics.Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().novaWaterPanel(seed = 23)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "${selectedNode.label} • ${if (isFa) selectedNode.status.labelFa else selectedNode.status.labelEn}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = selectedNode.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Duration Bar Chart
            val timedSteps = steps.filter { it.durationMs > 0L }
            if (timedSteps.isNotEmpty()) {
                HorizontalDivider()
                Text(
                    text = if (isFa) "نمودار زمان اجرای مراحل (ms)" else "Step Duration Chart (ms)",
                    style = MaterialTheme.typography.labelMedium
                )
                val maxMs = timedSteps.maxOf { it.durationMs }.coerceAtLeast(1L).toFloat()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    timedSteps.forEach { step ->
                        val ratio = (step.durationMs.toFloat() / maxMs).coerceIn(0.06f, 1f)
                        val barColor = if (step.status == AgentLifecycleState.COMPLETED) NovaTeal else NovaRed
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = step.toolName.take(14),
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.width(88.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Canvas(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(10.dp)
                            ) {
                                drawLine(
                                    color = barColor.copy(alpha = 0.2f),
                                    start = Offset(0f, size.height / 2f),
                                    end = Offset(size.width, size.height / 2f),
                                    strokeWidth = size.height,
                                    cap = StrokeCap.Round
                                )
                                drawLine(
                                    color = barColor,
                                    start = Offset(0f, size.height / 2f),
                                    end = Offset(size.width * ratio, size.height / 2f),
                                    strokeWidth = size.height,
                                    cap = StrokeCap.Round
                                )
                            }
                            Text(
                                text = "${step.durationMs}ms",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
