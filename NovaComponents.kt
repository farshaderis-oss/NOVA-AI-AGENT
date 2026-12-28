package com.example.novaaiagent.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.novaaiagent.domain.model.AgentLifecycleState
import com.example.novaaiagent.domain.model.AppLanguage
import com.example.novaaiagent.domain.model.RiskLevel
import com.example.novaaiagent.ui.theme.NovaAmber
import com.example.novaaiagent.ui.theme.NovaBlue
import com.example.novaaiagent.ui.theme.NovaRed
import com.example.novaaiagent.ui.theme.NovaTeal
import com.example.novaaiagent.ui.theme.NovaViolet

@Composable
fun NovaLogoMark(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(NovaBlue, NovaViolet))),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = "NOVA Logo",
                tint = Color.White,
                modifier = Modifier.size(17.dp)
            )
        }
        Text(
            text = "NOVA",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

@Composable
fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(999.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun RiskBadge(risk: RiskLevel, language: AppLanguage) {
    val label = if (language == AppLanguage.FA) risk.labelFa else risk.labelEn
    val (bg, fg) = when (risk) {
        RiskLevel.LOW -> NovaTeal.copy(alpha = 0.16f) to NovaTeal
        RiskLevel.MEDIUM -> NovaBlue.copy(alpha = 0.16f) to NovaBlue
        RiskLevel.HIGH -> NovaAmber.copy(alpha = 0.18f) to NovaAmber
        RiskLevel.CRITICAL -> NovaRed.copy(alpha = 0.18f) to NovaRed
    }
    StatusPill(text = label, containerColor = bg, contentColor = fg)
}

@Composable
fun AgentStateBadge(state: AgentLifecycleState, language: AppLanguage) {
    val label = if (language == AppLanguage.FA) state.labelFa else state.labelEn
    val (bg, fg) = when (state) {
        AgentLifecycleState.IDLE -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        AgentLifecycleState.PLANNING,
        AgentLifecycleState.RUNNING,
        AgentLifecycleState.RETRYING -> NovaBlue.copy(alpha = 0.18f) to NovaBlue
        AgentLifecycleState.WAITING_APPROVAL,
        AgentLifecycleState.WAITING_USER,
        AgentLifecycleState.PAUSED -> NovaAmber.copy(alpha = 0.2f) to NovaAmber
        AgentLifecycleState.COMPLETED -> NovaTeal.copy(alpha = 0.18f) to NovaTeal
        AgentLifecycleState.FAILED -> NovaRed.copy(alpha = 0.18f) to NovaRed
        AgentLifecycleState.CANCELLED -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    StatusPill(text = label, containerColor = bg, contentColor = fg)
}


@Composable
fun NovaPageIntro(
    title: String,
    description: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
