package com.example.novaaiagent.ui.components

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Clear, low-cost optical glass. The real underlying UI remains visible.
 * A cached edge gradient imitates the curved meniscus on all supported devices;
 * the main drawer additionally samples its in-process Compose backdrop on API 33+.
 * No bitmap capture, image assets, new libraries, services, or continuous animation.
 */
@Composable
fun Modifier.novaLiquidGlass(radius: Dp = 24.dp, panel: Boolean = false, accent: Boolean = false): Modifier {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.35f
    val fill = colors.surface.copy(alpha = if (panel) (if (dark) 0.52f else 0.57f) else 0.14f)
    val gleam = Color.White.copy(alpha = if (dark) 0.75f else 0.93f)
    val rim = if (dark) Color(0xFFB4C7F5) else Color(0xFF8797B4)
    val tint = colors.primary.copy(alpha = if (accent) 0.17f else 0.045f)
    return this
        .clip(RoundedCornerShape(radius))
        .drawWithCache {
            val r = radius.toPx().coerceAtMost(size.minDimension / 2f)
            val corners = CornerRadius(r)
            val outer = Brush.linearGradient(listOf(gleam, rim.copy(alpha = 0.16f), gleam.copy(alpha = 0.82f), rim.copy(alpha = 0.68f)))
            val sheen = Brush.verticalGradient(listOf(gleam.copy(alpha = 0.19f), Color.Transparent, tint, gleam.copy(alpha = 0.11f)))
            val inner = Brush.linearGradient(listOf(rim.copy(alpha = 0.40f), Color.Transparent, gleam.copy(alpha = 0.42f)))
            val inset = 2.4.dp.toPx()
            onDrawWithContent {
                drawRoundRect(fill, cornerRadius = corners)
                drawRoundRect(sheen, cornerRadius = corners)
                drawContent()
                drawRoundRect(outer, topLeft = Offset(0.7.dp.toPx(), 0.7.dp.toPx()),
                    size = Size((size.width - 1.4.dp.toPx()).coerceAtLeast(0f), (size.height - 1.4.dp.toPx()).coerceAtLeast(0f)),
                    cornerRadius = CornerRadius((r - 0.7.dp.toPx()).coerceAtLeast(0f)), style = Stroke(1.3.dp.toPx()))
                if (size.minDimension > inset * 2f) {
                    drawRoundRect(inner, topLeft = Offset(inset, inset),
                        size = Size(size.width - inset * 2f, size.height - inset * 2f),
                        cornerRadius = CornerRadius((r - inset).coerceAtLeast(0f)), style = Stroke(0.8.dp.toPx()))
                }
            }
        }
}

@Composable
fun Modifier.novaGlassBackground(base: Color = MaterialTheme.colorScheme.background): Modifier {
    val dark = base.luminance() < 0.35f
    val primary = MaterialTheme.colorScheme.primary
    return background(Brush.linearGradient(listOf(
        base, if (dark) Color(0xFF202C43) else Color(0xFFE6EBF8),
        base, if (dark) Color(0xFF272338) else Color(0xFFF1EAFB),
        base
    ))).background(primary.copy(alpha = if (dark) 0.018f else 0.012f))
}

/** Keeps the existing Material touch target, semantics, ripple and disabled state. */
@Composable
fun NovaGlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accent: Boolean = false,
    content: @Composable () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && enabled) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.56f, stiffness = 520f), label = "glass drop press")
    IconButton(onClick = onClick, modifier = modifier.scale(scale).novaLiquidGlass(24.dp, accent = accent && enabled),
        enabled = enabled, interactionSource = interaction, content = content)
}

@Composable
fun NovaGlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.buttonColors(
        containerColor = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface,
        disabledContainerColor = Color.Transparent
    ),
    content: @Composable RowScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && enabled) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 520f), label = "glass button press")
    Button(onClick = onClick, modifier = modifier.scale(scale).novaLiquidGlass(24.dp, accent = enabled),
        enabled = enabled, colors = colors, elevation = null, shape = RoundedCornerShape(24.dp),
        interactionSource = interaction, content = content)
}

@Composable
fun NovaGlassOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(24.dp),
    content: @Composable RowScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && enabled) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 520f), label = "glass outline press")
    OutlinedButton(onClick = onClick, modifier = modifier.scale(scale).novaLiquidGlass(24.dp),
        enabled = enabled, shape = shape, border = null, interactionSource = interaction, content = content)
}

@Composable
fun NovaGlassDropdown(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    DropdownMenu(
        expanded = expanded, onDismissRequest = onDismissRequest,
        modifier = Modifier.novaLiquidGlass(24.dp, panel = true),
        shape = RoundedCornerShape(24.dp),
        containerColor = Color.Transparent, tonalElevation = 0.dp, shadowElevation = 3.dp,
        border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        content = content
    )
}

/** Layout/IME/system bar handling remains with Material Scaffold. */
@Composable
fun NovaGlassScaffold(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.background,
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit
) {
    Box(Modifier.fillMaxSize().then(modifier).novaGlassBackground(containerColor)) {
        Scaffold(containerColor = Color.Transparent, contentColor = contentColorFor(containerColor),
            topBar = topBar, bottomBar = bottomBar, floatingActionButton = floatingActionButton, content = content)
    }
}

class NovaGlassBackdrop internal constructor(internal val layer: GraphicsLayer) {
    internal var origin by mutableStateOf(Offset.Zero)
    internal var hasLayout by mutableStateOf(false)
}

@Composable
fun rememberNovaGlassBackdrop(): NovaGlassBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { NovaGlassBackdrop(layer) }
}

/** Record only while the drawer is visible/animating. Never reads or persists pixels. */
fun Modifier.novaGlassBackdropSource(source: NovaGlassBackdrop, active: Boolean): Modifier {
    if (!active || Build.VERSION.SDK_INT < 33) return this
    return onGloballyPositioned {
        source.origin = it.positionInRoot()
        source.hasLayout = true
    }.drawWithContent {
        source.layer.record { this@drawWithContent.drawContent() }
        drawLayer(source.layer)
    }
}

/** Draw the optical layer BELOW the glass surface and text. */
@Composable
fun Modifier.novaGlassLens(source: NovaGlassBackdrop, radius: Dp, active: Boolean): Modifier {
    if (!active || Build.VERSION.SDK_INT < 33) return this
    val lens = rememberGraphicsLayer()
    var origin by remember { mutableStateOf(Offset.Zero) }
    return clip(RoundedCornerShape(radius)).onGloballyPositioned {
        origin = it.positionInRoot()
    }.drawWithCache {
        val effect = runCatching { novaWaterRefraction(size.width, size.height, 13.dp.toPx()) }.getOrNull()
        onDrawWithContent {
            if (source.hasLayout && effect != null && size.minDimension > 0f) {
                val relative = origin - source.origin
                lens.record {
                    translate(-relative.x, -relative.y) { drawLayer(source.layer) }
                }
                lens.renderEffect = effect
                drawLayer(lens)
            }
            drawContent()
        }
    }
}

@RequiresApi(33)
private fun novaWaterRefraction(width: Float, height: Float, edge: Float): RenderEffect {
    val shader = RuntimeShader("""
        uniform shader scene;
        uniform float2 bounds;
        uniform float edge;
        half4 main(float2 p) {
            float2 center = bounds * 0.5;
            float2 q = p - center;
            float2 nearest = min(p, bounds - p);
            float rim = 1.0 - smoothstep(0.0, edge, min(nearest.x, nearest.y));
            float2 direction = q / max(length(q), 1.0);
            float2 samplePoint = p - direction * rim * rim * edge * 0.55;
            return scene.eval(clamp(samplePoint, float2(0.0), max(bounds - 1.0, float2(0.0))));
        }
    """.trimIndent())
    shader.setFloatUniform("bounds", width, height)
    shader.setFloatUniform("edge", edge)
    return AndroidRenderEffect.createRuntimeShaderEffect(shader, "scene").asComposeRenderEffect()
}
