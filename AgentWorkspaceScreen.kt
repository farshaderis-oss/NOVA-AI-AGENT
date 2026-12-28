package com.example.novaaiagent.feature.agent

import androidx.activity.compose.BackHandler
import com.example.novaaiagent.ui.components.AgentGraphStatusCard
import com.example.novaaiagent.ui.components.AgentLiveMonitorCard
import com.example.novaaiagent.ui.components.DeviceStatusGaugesCard
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.novaaiagent.data.NovaStateHolder
import com.example.novaaiagent.domain.model.AgentLifecycleState
import com.example.novaaiagent.domain.model.AppLanguage
import com.example.novaaiagent.ui.components.AgentStateBadge
import com.example.novaaiagent.ui.components.RiskBadge
import com.example.novaaiagent.ui.theme.NovaAmber
import com.example.novaaiagent.ui.theme.NovaRed
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgentWorkspaceScreen(
    stateHolder: NovaStateHolder,
    language: AppLanguage,
    onBack: () -> Unit
) {
    val state by stateHolder.agentState.collectAsStateWithLifecycle()
    val liveMonitor by stateHolder.liveMonitor.collectAsStateWithLifecycle()
    val settings by stateHolder.settings.collectAsStateWithLifecycle()
    val lastFailoverPath by stateHolder.lastFailoverPath.collectAsStateWithLifecycle()
    val connSummary = stateHolder.activeConnectionSummary()
    val isFa = language == AppLanguage.FA
    var showDiagnostics by remember { mutableStateOf(false) }
    val startTimeText = state.startedAtMillis?.let {
        SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(it))
    } ?: "--:--:--"

    BackHandler { onBack() }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text(if (isFa) "فضای کاری Agent" else "Agent Workspace") },
                actions = {
                    AgentStateBadge(state = state.lifecycle, language = language)
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            item {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isFa) {
                            "نقش فعال Agent: ${settings.activeRole.labelFa} — ${settings.activeRole.suggestedHintFa}"
                        } else {
                            "Active Role: ${settings.activeRole.labelEn} — ${settings.activeRole.suggestedHintEn}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
            if (liveMonitor.isVisible) {
                item {
                    AgentLiveMonitorCard(
                        monitor = liveMonitor,
                        language = language,
                        onToggleExpand = { stateHolder.toggleLiveMonitorExpanded() },
                        onCollapse = { stateHolder.collapseLiveMonitor() },
                        onDismiss = { stateHolder.dismissLiveMonitor() },
                        onCancelAgent = { stateHolder.cancelAgent() },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = if (isFa) state.taskTitleFa else state.taskTitleEn,
                            style = MaterialTheme.typography.titleLarge
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = state.userRequest.ifEmpty {
                                if (isFa) "درخواستی ثبت نشده است." else "No request submitted."
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = (if (isFa) "شروع: " else "Started: ") + startTimeText,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = (if (isFa) "مدت: " else "Elapsed: ") + "${state.elapsedSeconds}s",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (isFa) state.statusNoteFa else state.statusNoteEn,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (state.lifecycle == AgentLifecycleState.WAITING_APPROVAL ||
                state.lifecycle == AgentLifecycleState.WAITING_USER
            ) {
                item {
                    Surface(
                        color = NovaAmber.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = if (isFa) "تأیید امنیتی موردنیاز است" else "Security Approval Required",
                                style = MaterialTheme.typography.titleMedium,
                                color = NovaAmber
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = (if (isFa) state.pendingApprovalReasonFa else state.pendingApprovalReasonEn).orEmpty(),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { stateHolder.approveAgentAction() }) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                                    Text(if (isFa) " تأیید و ادامه" else " Approve & Run")
                                }
                                OutlinedButton(onClick = { stateHolder.cancelAgent() }) {
                                    Text(if (isFa) "لغو" else "Cancel")
                                }
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (state.lifecycle == AgentLifecycleState.PAUSED) {
                        Button(
                            onClick = { stateHolder.resumeAgent() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Text(if (isFa) " ادامه" else " Resume")
                        }
                    } else {
                        OutlinedButton(
                            onClick = { stateHolder.pauseAgent() },
                            enabled = state.lifecycle == AgentLifecycleState.RUNNING ||
                                state.lifecycle == AgentLifecycleState.PLANNING,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Pause, contentDescription = null)
                            Text(if (isFa) " مکث" else " Pause")
                        }
                    }
                    Button(
                        onClick = { stateHolder.cancelAgent() },
                        colors = ButtonDefaults.buttonColors(containerColor = NovaRed),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = null)
                        Text(if (isFa) " توقف فوری" else " Kill Switch")
                    }
                }
            }

            item {
                Button(
                    onClick = {
                        stateHolder.startAgentTask(
                            if (isFa) "بررسی وضعیت و اجرای چرخه جدید" else "Run a new verified workflow"
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Text(if (isFa) " شروع اجرای جدید Agent" else " Start New Agent Run")
                }
            }

            items(state.steps, key = { it.index }) { step ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${step.index}. " + if (isFa) step.titleFa else step.titleEn,
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f)
                            )
                            AgentStateBadge(state = step.status, language = language)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RiskBadge(risk = step.riskLevel, language = language)
                            Text(
                                text = "tool: ${step.toolName}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        step.output?.let { output ->
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = output,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showDiagnostics = !showDiagnostics }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isFa) "نمودار و منابع سیستم" else "Diagnostics & Graph",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Icon(
                                imageVector = if (showDiagnostics) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = "Toggle diagnostics"
                            )
                        }
                        AnimatedVisibility(visible = showDiagnostics) {
                            Column(
                                modifier = Modifier.padding(top = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                DeviceStatusGaugesCard(language = language)
                                AgentGraphStatusCard(
                                    providerLabel = connSummary.first,
                                    maskedKey = connSummary.second,
                                    activeModel = connSummary.third,
                                    failoverPath = lastFailoverPath,
                                    lifecycle = state.lifecycle,
                                    userRequest = state.userRequest,
                                    steps = state.steps,
                                    finalSummary = if (isFa) state.statusNoteFa else state.statusNoteEn,
                                    language = language
                                )
                            }
                        }
                    }
                }
            }

            state.lastToolOutput?.let { out ->
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = if (isFa) "آخرین خروجی ابزار" else "Latest Tool Output",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(text = out, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}
