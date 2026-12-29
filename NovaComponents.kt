package com.example.novaaiagent.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import kotlin.math.sin
import kotlin.math.cos
import androidx.compose.ui.graphics.Path
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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

// The original NOVA N silhouette is used for both the front and back of the solid crystal.
private data class CrystalPoint(val x: Float, val y: Float, val z: Float)
private data class CrystalFace(
    val vertices: List<Int>,
    val light: Color,
    val dark: Color,
    val front: Boolean = false
)

private val crystalOutline = listOf(
    0.06f to 0.95f, 0.12f to 0.25f, 0.36f to 0.08f, 0.69f to 0.50f,
    0.87f to 0.04f, 0.94f to 0.68f, 0.70f to 0.94f, 0.35f to 0.47f
)
private val crystalFacetIndices = listOf(
    listOf(1, 2, 7), listOf(0, 1, 7), listOf(2, 3, 7),
    listOf(7, 3, 6), listOf(3, 4, 5), listOf(3, 5, 6)
)
private val crystalVertices = crystalOutline.mapIndexed { i, point ->
    val depth = listOf(0.055f, 0.075f, 0.125f, 0.15f, 0.10f, 0.05f, 0.08f, 0.115f)[i]
    CrystalPoint(point.first - 0.5f, point.second - 0.5f, depth)
} + crystalOutline.map { CrystalPoint(it.first - 0.5f, it.second - 0.5f, -0.095f) }

private val crystalFaces = buildList {
    // The rear plate and eight bevel walls create real volume when the mesh turns.
    crystalFacetIndices.forEach { indices ->
        add(CrystalFace(indices.map { it + 8 }, Color(0xFF7067CB), Color(0xFF322768)))
    }
    crystalOutline.indices.forEach { i ->
        val next = (i + 1) % crystalOutline.size
        add(CrystalFace(listOf(i, next, next + 8, i + 8),
            if (i % 2 == 0) Color(0xFFA9C5F8) else Color(0xFF8F80DA),
            Color(0xFF493589)))
    }
    val palette = listOf(
        Color(0xFFF0FAFF) to Color(0xFF91B6FA),
        Color(0xFF99BCFC) to Color(0xFF4059A7),
        Color(0xFFEAF7FF) to Color(0xFFA1ADEE),
        Color(0xFFB7ADF5) to Color(0xFF6851B5),
        Color(0xFFF0E5FF) to Color(0xFF9A7CE6),
        Color(0xFF9D8AF0) to Color(0xFF46318F)
    )
    crystalFacetIndices.forEachIndexed { index, indices ->
        val (light, dark) = palette[index]
        add(CrystalFace(indices, light, dark, front = true))
    }
}

@Composable
fun NovaLogoMark(
    modifier: Modifier = Modifier,
    animated: Boolean = false,
    active: Boolean = false,
    markSize: Dp = 36.dp,
    showWordmark: Boolean = true,
    onClickLabel: String? = null,
    onClick: (() -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    var activating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val isDepressed = pressed || activating
    val depression by animateFloatAsState(
        targetValue = if (isDepressed) 1f else 0f,
        animationSpec = tween(if (isDepressed) 70 else 160, easing = FastOutSlowInEasing),
        label = "NOVA crystal touch"
    )
    val touchModifier = if (onClick != null) {
        Modifier
            .semantics { contentDescription = "NOVA" }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = onClickLabel
            ) {
                if (!activating) {
                    activating = true
                    // Native key feedback respects the device's touch-haptic settings.
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    scope.launch {
                        try {
                            // Make even a quick tap visibly press the crystal before navigation.
                            delay(90)
                            onClick()
                        } finally {
                            activating = false
                        }
                    }
                }
            }
    } else Modifier

    val energy by animateFloatAsState(
        targetValue = if (active) 1f else 0.22f,
        animationSpec = tween(850, easing = FastOutSlowInEasing),
        label = "NOVA crystal energy"
    )
    // Keep a continuous clock when activity changes. Only the motion amplitude eases in/out.
    // The Canvas reads these states during drawing rather than rebuilding the surrounding row.
    val orbit = if (animated) {
        rememberInfiniteTransition(label = "NOVA crystal orbit").animateFloat(
            initialValue = 0f,
            targetValue = (2 * Math.PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(5600, easing = LinearEasing), RepeatMode.Restart),
            label = "NOVA continuous orbit"
        )
    } else null

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Preserve the exact layout footprint and wordmark of the existing component.
        Canvas(Modifier.size(markSize).then(touchModifier)) {
            val phase = orbit?.value ?: 0f
            val strength = energy
            val press = depression
            val sway = if (animated) sin(phase) else 0f
            val lift = if (animated) sin(phase + 0.4f) else 0f
            val yaw = if (animated) 0.10f + sway * (0.13f + 0.46f * strength) else 0.10f
            val pitch = (if (animated) cos(phase) * (0.05f + 0.19f * strength) else 0.04f) + 0.11f * press
            val roll = if (animated) sin(phase + 0.8f) * (0.025f + 0.09f * strength) else 0f
            // Only the 3D mesh sinks and compresses; its touch bounds remain stationary.
            val unit = size.minDimension * 0.82f * (1f - 0.09f * press)
            val center = Offset(size.width * 0.5f + sway * size.width * 0.012f * strength,
                size.height * (0.47f + 0.045f * press) + lift * size.height * (0.018f + 0.035f * strength))

            // Ambient glass glow and a stationary soft reflection emphasize levitation.
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFA9B9F7).copy(alpha = 0.11f + 0.10f * strength), Color.Transparent),
                    center = center, radius = size.minDimension * 0.48f
                ),
                radius = size.minDimension * 0.48f,
                center = center
            )
            val shadowCenter = Offset(size.width * 0.5f, size.height * 0.91f)
            val shadowWidth = size.width * (0.64f + lift * 0.045f)
            val shadowHeight = size.height * 0.105f
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(NovaViolet.copy(alpha = 0.20f + lift * 0.035f), Color.Transparent),
                    center = shadowCenter, radius = shadowWidth * 0.5f
                ),
                topLeft = Offset(shadowCenter.x - shadowWidth / 2f, shadowCenter.y - shadowHeight / 2f),
                size = Size(shadowWidth, shadowHeight)
            )

            fun transform(point: CrystalPoint): CrystalPoint {
                val x = point.x * cos(yaw) + point.z * sin(yaw)
                val z = -point.x * sin(yaw) + point.z * cos(yaw)
                val y = point.y * cos(pitch) - z * sin(pitch)
                val depth = point.y * sin(pitch) + z * cos(pitch)
                return CrystalPoint(x * cos(roll) - y * sin(roll), x * sin(roll) + y * cos(roll), depth)
            }
            val transformed = crystalVertices.map(::transform)
            val screenPoints = transformed.map { point ->
                val perspective = 2.65f / (2.65f - point.z)
                Offset(center.x + point.x * unit * perspective, center.y + point.y * unit * perspective)
            }
            fun facePath(indices: List<Int>): Path = Path().apply {
                moveTo(screenPoints[indices.first()].x, screenPoints[indices.first()].y)
                indices.drop(1).forEach { index ->
                    lineTo(screenPoints[index].x, screenPoints[index].y)
                }
                close()
            }
            crystalFaces.sortedBy { face -> face.vertices.map { transformed[it].z }.average() }.forEach { face ->
                val points = face.vertices.map { screenPoints[it] }
                val top = Offset(points.minOf { it.x }, points.minOf { it.y })
                val bottom = Offset(points.maxOf { it.x } + 0.01f, points.maxOf { it.y } + 0.01f)
                val path = facePath(face.vertices)
                drawPath(
                    path, Brush.linearGradient(
                        colors = listOf(face.light.copy(alpha = if (face.front) 0.91f else 0.76f),
                            face.dark.copy(alpha = if (face.front) 0.86f else 0.88f)),
                        start = top, end = bottom
                    )
                )
                drawPath(path, Color.White.copy(alpha = if (face.front) 0.29f else 0.15f),
                    style = Stroke(size.minDimension * 0.009f))
            }

            val faceOutline = facePath(crystalOutline.indices.toList())
            // A narrow moving reflection stays inside the N rather than covering the UI.
            val sweep = center.x + sway * unit * 0.32f
            drawPath(
                faceOutline, Brush.linearGradient(
                    colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.32f + strength * 0.14f + press * 0.12f), Color.Transparent),
                    start = Offset(sweep - unit * 0.23f, center.y - unit * 0.2f),
                    end = Offset(sweep + unit * 0.21f, center.y + unit * 0.18f)
                )
            )
            drawPath(faceOutline, Color(0xFFF4F8FF).copy(alpha = 0.76f),
                style = Stroke(size.minDimension * 0.013f))
            // The strongest highlights sit on the upper facets of the crystal.
            listOf(1 to 2, 2 to 7, 3 to 4, 4 to 5).forEach { (a, b) ->
                drawLine(Color.White.copy(alpha = 0.45f + strength * 0.15f),
                    screenPoints[a], screenPoints[b], strokeWidth = size.minDimension * 0.014f)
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


// Shared native-control motion: press the existing visual instead of adding a new frame.
// InteractionSource preserves Material accessibility, gesture cancellation, and enabled states.
// Feedback is triggered only by a successful action, never by a scroll or disabled control.
private class NovaActionFeedback(
    val source: MutableInteractionSource,
    val motion: Modifier,
    val activate: () -> Unit
)

@Composable
private fun rememberNovaActionFeedback(): NovaActionFeedback {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    var pulse by remember { mutableStateOf(false) }
    var pulseSequence by remember { mutableIntStateOf(0) }
    val view = LocalView.current
    LaunchedEffect(pulseSequence) {
        if (pulseSequence > 0) {
            delay(85)
            pulse = false
        }
    }
    val down = pressed || pulse
    val depth by animateFloatAsState(
        targetValue = if (down) 1f else 0f,
        animationSpec = tween(if (down) 65 else 155, easing = FastOutSlowInEasing),
        label = "NOVA key depth"
    )
    val motion = Modifier.graphicsLayer {
        scaleX = 1f - 0.045f * depth
        scaleY = 1f - 0.045f * depth
        translationY = 1.5.dp.toPx() * depth
        rotationX = 3f * depth
    }
    return NovaActionFeedback(source, motion) {
        pulse = true
        pulseSequence++
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }
}

@Composable
fun NovaButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.shape,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    content: @Composable RowScope.() -> Unit
) {
    val f = rememberNovaActionFeedback()
    Button(onClick = { f.activate(); onClick() }, modifier = modifier.then(f.motion),
        enabled = enabled, shape = shape, colors = colors, interactionSource = f.source, content = content)
}

@Composable
fun NovaOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.outlinedShape,
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    content: @Composable RowScope.() -> Unit
) {
    val f = rememberNovaActionFeedback()
    OutlinedButton(onClick = { f.activate(); onClick() }, modifier = modifier.then(f.motion),
        enabled = enabled, shape = shape, colors = colors, interactionSource = f.source, content = content)
}

@Composable
fun NovaTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val f = rememberNovaActionFeedback()
    TextButton(onClick = { f.activate(); onClick() }, modifier = modifier.then(f.motion),
        enabled = enabled, interactionSource = f.source, content = content)
}

@Composable
fun NovaIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val f = rememberNovaActionFeedback()
    IconButton(onClick = { f.activate(); onClick() }, modifier = modifier.then(f.motion),
        enabled = enabled, interactionSource = f.source, content = content)
}

@Composable
fun NovaFilledIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val f = rememberNovaActionFeedback()
    FilledIconButton(onClick = { f.activate(); onClick() }, modifier = modifier.then(f.motion),
        enabled = enabled, interactionSource = f.source, content = content)
}

@Composable
fun NovaFloatingActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val f = rememberNovaActionFeedback()
    FloatingActionButton(onClick = { f.activate(); onClick() }, modifier = modifier.then(f.motion),
        interactionSource = f.source, content = content)
}

@Composable
fun NovaSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val f = rememberNovaActionFeedback()
    Switch(checked = checked,
        onCheckedChange = onCheckedChange?.let { action -> { value -> f.activate(); action(value) } },
        modifier = modifier.then(f.motion), enabled = enabled, interactionSource = f.source)
}

@Composable
fun NovaRadioButton(
    selected: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val f = rememberNovaActionFeedback()
    RadioButton(selected = selected,
        onClick = onClick?.let { action -> { f.activate(); action() } },
        modifier = modifier.then(f.motion), enabled = enabled, interactionSource = f.source)
}

@Composable
fun NovaFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val f = rememberNovaActionFeedback()
    FilterChip(selected = selected, onClick = { f.activate(); onClick() }, label = label,
        modifier = modifier.then(f.motion), enabled = enabled, interactionSource = f.source)
}

@Composable
fun NovaNavigationDrawerItem(
    label: @Composable () -> Unit,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: (@Composable () -> Unit)? = null
) {
    val f = rememberNovaActionFeedback()
    NavigationDrawerItem(label = label, selected = selected, onClick = { f.activate(); onClick() },
        modifier = modifier.then(f.motion), icon = icon, interactionSource = f.source)
}

@Composable
fun NovaDropdownMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val f = rememberNovaActionFeedback()
    DropdownMenuItem(text = text, onClick = { f.activate(); onClick() },
        modifier = modifier.then(f.motion), enabled = enabled, interactionSource = f.source)
}

@Composable
fun NovaActionSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RectangleShape,
    color: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = contentColorFor(color),
    tonalElevation: Dp = 0.dp,
    shadowElevation: Dp = 0.dp,
    content: @Composable () -> Unit
) {
    val f = rememberNovaActionFeedback()
    Surface(onClick = { f.activate(); onClick() }, modifier = modifier.then(f.motion),
        enabled = enabled, shape = shape, color = color, contentColor = contentColor,
        tonalElevation = tonalElevation, shadowElevation = shadowElevation,
        interactionSource = f.source, content = content)
}

fun Modifier.novaClickable(onClick: () -> Unit): Modifier = composed {
    val f = rememberNovaActionFeedback()
    this.then(f.motion).clickable(
        interactionSource = f.source,
        indication = androidx.compose.foundation.LocalIndication.current,
        onClick = { f.activate(); onClick() }
    )
}
