package com.example.novaaiagent.ui.components

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.graphics.Shader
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
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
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
 * the main drawer additionally blurs its in-process Compose backdrop on API 31+ and refracts on API 33+.
 * No bitmap capture, image assets, new libraries, services, or continuous animation.
 */
@Composable
fun Modifier.novaLiquidGlass(radius: Dp = 24.dp, panel: Boolean = false, accent: Boolean = false): Modifier {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.35f
    // A clear body with a specular meniscus, not stacked white bands.
    val fill = colors.surface.copy(alpha = if (panel) (if (dark) 0.38f else 0.35f) else 0.08f)
    val gleam = Color.White.copy(alpha = if (dark) 0.83f else 0.98f)
    val rim = if (dark) Color(0xFF9FB8ED) else Color(0xFF7D91B6)
    val tint = colors.primary.copy(alpha = if (accent) 0.11f else 0.018f)
    return this
        .clip(RoundedCornerShape(radius))
        .drawWithCache {
            val r = radius.toPx().coerceAtMost(size.minDimension / 2f)
            val corners = CornerRadius(r)
            val outer = Brush.linearGradient(
                0.00f to gleam, 0.20f to gleam.copy(alpha = 0.90f),
                0.38f to rim.copy(alpha = 0.45f), 0.62f to rim.copy(alpha = 0.13f),
                0.84f to gleam.copy(alpha = 0.84f), 1f to rim.copy(alpha = 0.57f)
            )
            val softTint = Brush.linearGradient(listOf(tint, Color.Transparent, tint.copy(alpha = 0.035f)))
            val thickness = (if (panel) 3.2.dp else 1.15.dp).toPx()
            val inset = thickness * 0.5f
            val inner = Brush.linearGradient(listOf(rim.copy(alpha = 0.37f), Color.Transparent, gleam.copy(alpha = 0.56f)))
            val specular = Brush.radialGradient(
                colors = listOf(gleam.copy(alpha = if (panel) 0.22f else 0.12f), Color.Transparent),
                center = Offset(size.width * 0.14f, 0f), radius = (size.minDimension * 0.45f).coerceAtLeast(1f)
            )
            onDrawWithContent {
                drawRoundRect(fill, cornerRadius = corners)
                drawRoundRect(softTint, cornerRadius = corners)
                drawRoundRect(specular, cornerRadius = corners)
                drawContent()
                if (size.minDimension > thickness) {
                    drawRoundRect(outer, topLeft = Offset(inset, inset),
                        size = Size(size.width - thickness, size.height - thickness),
                        cornerRadius = CornerRadius((r - inset).coerceAtLeast(0f)), style = Stroke(thickness))
                }
                // A panel needs optical depth; compact keys use a single clean rim.
                val innerInset = thickness + 0.8.dp.toPx()
                if (panel && size.minDimension > innerInset * 2f) {
                    drawRoundRect(inner, topLeft = Offset(innerInset, innerInset),
                        size = Size(size.width - innerInset * 2f, size.height - innerInset * 2f),
                        cornerRadius = CornerRadius((r - innerInset).coerceAtLeast(0f)), style = Stroke(0.75.dp.toPx()))
                }
            }
        }
}

/** Regular navigation rows have no individual frame; the pressed row becomes a small glass lens. */
@Composable
fun NovaGlassDrawerItem(
    label: @Composable () -> Unit,
    selected: Boolean,
    onClick: () -> Unit,
    icon: (@Composable () -> Unit)? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    NavigationDrawerItem(
        label = label, selected = selected, onClick = onClick, icon = icon,
        modifier = if (pressed || selected) Modifier.novaLiquidGlass(24.dp, accent = true) else Modifier,
        colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
        interactionSource = interaction
    )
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
    integrated: Boolean = false,
    content: @Composable () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && enabled) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.56f, stiffness = 520f), label = "glass drop press")
    val visual = if (integrated && !pressed && !(accent && enabled)) Modifier
        else Modifier.novaLiquidGlass(24.dp, accent = accent && enabled)
    IconButton(onClick = onClick, modifier = modifier.scale(scale).then(visual),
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
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f), tonalElevation = 0.dp, shadowElevation = 3.dp,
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
    if (!active || Build.VERSION.SDK_INT < 31) return this
    return onGloballyPositioned {
        source.origin = it.positionInRoot()
        source.hasLayout = true
    }.drawWithContent {
        source.layer.record { this@drawWithContent.drawContent() }
        drawLayer(source.layer)
    }
}

/** Blur and refract the copied Compose content BELOW the panel, never its labels. */
@Composable
fun Modifier.novaGlassLens(source: NovaGlassBackdrop, radius: Dp, active: Boolean, settled: Boolean = true): Modifier {
    val fallback = MaterialTheme.colorScheme.surface
    if (!active || Build.VERSION.SDK_INT < 31) {
        // Prefer a readable glass-like surface to ghosted text on unsupported GPUs.
        return clip(RoundedCornerShape(radius)).background(fallback.copy(alpha = 0.96f))
    }
    val lens = rememberGraphicsLayer()
    var origin by remember { mutableStateOf(Offset.Zero) }
    return clip(RoundedCornerShape(radius)).onGloballyPositioned {
        origin = it.positionInRoot()
    }.drawWithCache {
        val effect = runCatching {
            novaOpticalEffect(size.width, size.height, 18.dp.toPx(), 15.dp.toPx(), settled)
        }.getOrNull()
        onDrawWithContent {
            // Opaque fallback prevents an unfiltered copy of the chat showing through
            // while the first frame is recorded or if the shader is unsupported.
            drawRect(fallback)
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

@RequiresApi(31)
private fun novaOpticalEffect(width: Float, height: Float, blurRadius: Float, edge: Float, settled: Boolean): RenderEffect {
    val blur = AndroidRenderEffect.createBlurEffect(blurRadius, blurRadius, Shader.TileMode.CLAMP)
    // Keep GPU blur on API 31/32 and even if AGSL is rejected by an API 33+ driver.
    val effect = if (Build.VERSION.SDK_INT >= 33 && settled) {
        runCatching { AndroidRenderEffect.createChainEffect(novaWaterRefraction(width, height, edge), blur) }
            .getOrDefault(blur)
    } else blur
    return effect.asComposeRenderEffect()
}

@RequiresApi(33)
private fun novaWaterRefraction(width: Float, height: Float, edge: Float): AndroidRenderEffect {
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
            float2 samplePoint = p - direction * rim * rim * edge * 0.80;
            return scene.eval(clamp(samplePoint, float2(0.0), max(bounds - 1.0, float2(0.0))));
        }
    """.trimIndent())
    shader.setFloatUniform("bounds", width, height)
    shader.setFloatUniform("edge", edge)
    return AndroidRenderEffect.createRuntimeShaderEffect(shader, "scene")
}

/** Geometry is in dp, independent of screen density and navigation mode. */
internal fun novaGlassPanelMaxHeight(safeHeight: Float, topGap: Float, composerTopInPane: Float, composerGap: Float): Float {
    val safeLimit = (safeHeight * 0.70f).coerceAtLeast(0f)
    val belowHeader = (safeHeight - topGap).coerceAtLeast(0f)
    val composerLimit = if (composerTopInPane.isFinite()) {
        (composerTopInPane - topGap - composerGap).coerceAtLeast(0f)
    } else belowHeader
    return minOf(safeLimit, belowHeader, composerLimit)
}
