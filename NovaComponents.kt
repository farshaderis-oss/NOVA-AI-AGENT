package com.example.novaaiagent.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.getValue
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
fun NovaLogoMark(modifier: Modifier = Modifier, animated: Boolean = false) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val shift = if (animated) {
            val transition = rememberInfiniteTransition(label = "nova crystal")
            val x by transition.animateFloat(
                initialValue = -2f, targetValue = 2f,
                animationSpec = infiniteRepeatable(tween(1900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "crystal sway"
            )
            x
        } else 0f
        Canvas(Modifier.offset(x = shift.dp).size(36.dp)) {
            fun facet(color: Color, vararg points: Pair<Float, Float>) {
                val path = Path().apply {
                    moveTo(points[0].first * size.width, points[0].second * size.height)
                    points.drop(1).forEach { lineTo(it.first * size.width, it.second * size.height) }
                    close()
                }
                drawPath(path, color)
            }
            facet(Color(0xFF3C4BBA), 0.06f to 0.95f, 0.12f to 0.25f, 0.36f to 0.08f, 0.69f to 0.50f, 0.87f to 0.04f, 0.94f to 0.68f, 0.70f to 0.94f, 0.35f to 0.47f)
            facet(Color(0xFF8FA7FF), 0.12f to 0.25f, 0.36f to 0.08f, 0.35f to 0.47f)
            facet(Color(0xFF5C69DA), 0.06f to 0.95f, 0.12f to 0.25f, 0.35f to 0.47f)
            facet(Color(0xFFB8C6FF), 0.36f to 0.08f, 0.69f to 0.50f, 0.35f to 0.47f)
            facet(Color(0xFF7763D8), 0.35f to 0.47f, 0.69f to 0.50f, 0.70f to 0.94f)
            facet(Color(0xFFA68DFB), 0.69f to 0.50f, 0.87f to 0.04f, 0.94f to 0.68f)
            facet(Color(0xFF4537A7), 0.69f to 0.50f, 0.94f to 0.68f, 0.70f to 0.94f)
        }
        Text("NOVA", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground)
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
