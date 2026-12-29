package com.example.novaaiagent.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import kotlin.math.sin
import kotlin.math.cos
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
fun NovaLogoMark(
    modifier: Modifier = Modifier,
    animated: Boolean = false,
    active: Boolean = false,
    markSize: Dp = 36.dp,
    showWordmark: Boolean = true
) {
    val energy by animateFloatAsState(
        targetValue = if (active) 1f else 0.30f,
        animationSpec = tween(650),
        label = "NOVA activity energy"
    )
    val phase = if (animated) {
        val transition = rememberInfiniteTransition(label = "NOVA crystal")
        val angle by transition.animateFloat(
            initialValue = 0f, targetValue = (2 * Math.PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(if (active) 3400 else 6200, easing = LinearEasing), RepeatMode.Restart),
            label = "crystal orbit"
        )
        angle
    } else 0f
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier.size(markSize),
            contentAlignment = Alignment.Center
        ) {
            // The stationary, soft reflection makes the crystal feel suspended.
            Canvas(Modifier.size(markSize)) {
                val center = Offset(size.width * 0.52f, size.height * 0.90f)
                drawOval(
                    brush = Brush.radialGradient(
                        colors = listOf(NovaViolet.copy(alpha = 0.24f), Color.Transparent),
                        center = center, radius = size.width * 0.36f
                    ),
                    topLeft = Offset(size.width * 0.12f, size.height * 0.80f),
                    size = Size(size.width * 0.80f, size.height * 0.18f)
                )
            }
            Canvas(
                Modifier.size(markSize * 0.83f).graphicsLayer {
                    if (animated) {
                        translationY = sin(phase) * markSize.toPx() * (0.025f + 0.038f * energy)
                        rotationY = sin(phase) * (9f + 17f * energy)
                        rotationX = cos(phase) * (3f + 8f * energy)
                        rotationZ = sin(phase + 0.8f) * (2f + 5f * energy)
                    }
                    cameraDistance = 13f * density
                }
            ) {
                fun polygon(vararg points: Pair<Float, Float>): Path = Path().apply {
                    moveTo(points[0].first * size.width, points[0].second * size.height)
                    points.drop(1).forEach { lineTo(it.first * size.width, it.second * size.height) }
                    close()
                }
                val outline = polygon(0.06f to 0.95f, 0.12f to 0.25f, 0.36f to 0.08f, 0.69f to 0.50f, 0.87f to 0.04f, 0.94f to 0.68f, 0.70f to 0.94f, 0.35f to 0.47f)
                translate(size.width * 0.035f, size.height * 0.035f) {
                    drawPath(outline, Brush.linearGradient(listOf(Color(0xFF322B75), Color(0xFF7763D8))))
                }
                drawPath(outline, Brush.linearGradient(listOf(Color(0xFFB7C7FF), Color(0xFF6554C0), Color(0xFF362C88))))
                fun facet(light: Color, dark: Color, vararg points: Pair<Float, Float>) {
                    val path = polygon(*points)
                    drawPath(path, Brush.linearGradient(listOf(light, dark)))
                    drawPath(path, Color.White.copy(alpha = 0.24f), style = Stroke(size.width * 0.009f))
                }
                facet(Color(0xFFF0F7FF), Color(0xFF8DAAFF), 0.12f to 0.25f, 0.36f to 0.08f, 0.35f to 0.47f)
                facet(Color(0xFF8DAAFF), Color(0xFF3D479F), 0.06f to 0.95f, 0.12f to 0.25f, 0.35f to 0.47f)
                facet(Color(0xFFEAF2FF), Color(0xFFA8B5F8), 0.36f to 0.08f, 0.69f to 0.50f, 0.35f to 0.47f)
                facet(Color(0xFFB0A1FA), Color(0xFF6655BA), 0.35f to 0.47f, 0.69f to 0.50f, 0.70f to 0.94f)
                facet(Color(0xFFE8DAFF), Color(0xFF9378E8), 0.69f to 0.50f, 0.87f to 0.04f, 0.94f to 0.68f)
                facet(Color(0xFF9B88E7), Color(0xFF40317E), 0.69f to 0.50f, 0.94f to 0.68f, 0.70f to 0.94f)
                drawPath(outline, Color(0xFFE7EEFF).copy(alpha = 0.72f), style = Stroke(size.width * 0.014f))
                val glint = Brush.linearGradient(
                    colors = listOf(Color.Transparent, Color.White.copy(alpha = if (active) 0.47f else 0.29f), Color.Transparent),
                    start = Offset(size.width * (0.05f + 0.22f * sin(phase)), 0f),
                    end = Offset(size.width * (0.55f + 0.22f * sin(phase)), size.height)
                )
                drawPath(outline, glint)
            }
        }
        if (showWordmark) {
            Text("NOVA", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground)
        }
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
