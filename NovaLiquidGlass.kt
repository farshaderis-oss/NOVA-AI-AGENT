package com.example.novaaiagent.ui.components

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.graphics.Shader
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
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
 * in-process navigation panels additionally blur their Compose backdrop on API 31+ and refract on API 33+.
 * No bitmap capture, image assets, new libraries, services, or continuous animation.
 */
@Composable
fun Modifier.novaLiquidGlass(radius: Dp = 24.dp, panel: Boolean = false, accent: Boolean = false): Modifier {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.35f
    // A clear body with a specular meniscus, not stacked white bands.
    val fill = colors.surface.copy(alpha = if (panel) (if (dark) 0.18f else 0.13f) else 0.075f)
    val gleam = Color.White.copy(alpha = if (dark) 0.83f else 0.98f)
    val rim = if (dark) Color(0xFF92B6F0) else Color(0xFF789BC7)
    val tint = colors.primary.copy(alpha = if (accent) 0.11f else 0.018f)
    val shape = RoundedCornerShape(radius)
    return this
        .then(if (panel) Modifier.novaGlassHalo(radius, dark) else Modifier)
        .clip(shape)
        .drawWithCache {
            val r = radius.toPx().coerceAtMost(size.minDimension / 2f)
            val corners = CornerRadius(r)
            val outer = Brush.linearGradient(
                0.00f to gleam, 0.17f to gleam.copy(alpha = 0.88f),
                0.36f to rim.copy(alpha = 0.34f), 0.58f to gleam.copy(alpha = 0.15f),
                0.78f to rim.copy(alpha = 0.52f), 1f to gleam.copy(alpha = 0.91f)
            )
            val softTint = Brush.linearGradient(listOf(tint, Color.Transparent, tint.copy(alpha = 0.035f)))
            val thickness = (if (panel) 1.1.dp else 0.85.dp).toPx()
            val inset = thickness * 0.5f
            val inner = Brush.linearGradient(listOf(gleam.copy(alpha = 0.64f), Color.Transparent, rim.copy(alpha = 0.48f)))
            val depth = Brush.verticalGradient(listOf(gleam.copy(alpha = 0.38f), Color.Transparent, Color.Transparent, rim.copy(alpha = 0.19f)))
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
                // A broad, soft optical bevel at the edge; never paint across the labels.
                val innerInset = thickness + 0.8.dp.toPx()
                if (panel && size.minDimension > innerInset * 2f) {
                    val depthWidth = 2.0.dp.toPx()
                    if (size.minDimension > depthWidth * 2f) {
                        drawRoundRect(depth, topLeft = Offset(depthWidth * 0.5f, depthWidth * 0.5f),
                            size = Size(size.width - depthWidth, size.height - depthWidth),
                            cornerRadius = CornerRadius((r - depthWidth * 0.5f).coerceAtLeast(0f)),
                            style = Stroke(depthWidth))
                    }
                    drawRoundRect(inner, topLeft = Offset(innerInset, innerInset),
                        size = Size(size.width - innerInset * 2f, size.height - innerInset * 2f),
                        cornerRadius = CornerRadius((r - innerInset).coerceAtLeast(0f)), style = Stroke(0.55.dp.toPx()))
                }
            }
        }
}

/**
 * A soft, outside-only-looking colored halo instead of an Android elevation shadow.
 * Elevation shadows show through semi-transparent panels and the nested lens,
 * making a thick gray frame around the unoccluded center on some devices.
 * Thin expanded rounded contours keep the center clear without an offscreen layer.
 */
private fun Modifier.novaGlassHalo(radius: Dp, dark: Boolean): Modifier = drawWithCache {
    val tint = if (dark) Color(0xFF10182C) else Color(0xFF597CAA)
    val r = radius.toPx().coerceAtMost(size.minDimension / 2f)
    val unit = 1.dp.toPx()
    onDrawWithContent {
        if (size.minDimension > 0f) {
            for (i in 3 downTo 1) {
                val spread = i * unit
                drawRoundRect(
                    color = tint.copy(alpha = (if (dark) 0.04f else 0.025f) * (4 - i)),
                    topLeft = Offset(-spread, -spread + 1.3f * unit),
                    size = Size(size.width + spread * 2f, size.height + spread * 2f),
                    cornerRadius = CornerRadius(r + spread),
                    style = Stroke(unit * 1.4f)
                )
            }
        }
        drawContent()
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
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.60f, stiffness = 520f), label = "glass row press")
    NavigationDrawerItem(
        label = label, selected = selected, onClick = onClick, icon = icon,
        modifier = Modifier.scale(scale).then(if (pressed || selected) Modifier.novaLiquidGlass(24.dp, accent = true) else Modifier),
        colors = NavigationDrawerItemDefaults.colors(selectedContainerColor = Color.Transparent, unselectedContainerColor = Color.Transparent,
            unselectedTextColor = MaterialTheme.colorScheme.onSurface, unselectedIconColor = MaterialTheme.colorScheme.onSurface),
        interactionSource = interaction
    )
}

@Composable
fun Modifier.novaGlassBackground(base: Color = MaterialTheme.colorScheme.background): Modifier {
    val dark = base.luminance() < 0.35f
    val primary = MaterialTheme.colorScheme.primary
    return drawWithCache {
        val blue = if (dark) Color(0xFF263B59) else Color(0xFFC9DFF3)
        val violet = if (dark) Color(0xFF322B4A) else Color(0xFFDED2F4)
        val sky = Brush.radialGradient(listOf(blue.copy(alpha = 0.72f), Color.Transparent),
            center = Offset(size.width * 0.87f, size.height * 0.16f), radius = (size.maxDimension * 0.66f).coerceAtLeast(1f))
        val dusk = Brush.radialGradient(listOf(violet.copy(alpha = 0.67f), Color.Transparent),
            center = Offset(size.width * 0.10f, size.height * 0.80f), radius = (size.maxDimension * 0.58f).coerceAtLeast(1f))
        onDrawWithContent {
            drawRect(base)
            drawRect(sky)
            drawRect(dusk)
            drawRect(primary.copy(alpha = if (dark) 0.018f else 0.012f))
            drawContent()
        }
    }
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
    Button(onClick = onClick, modifier = modifier.scale(scale).novaWaterPanel(seed = 201, accent = enabled),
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
    OutlinedButton(onClick = onClick, modifier = modifier.scale(scale).novaWaterPanel(seed = 202),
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
        modifier = Modifier.novaWaterPanel(seed = 203, contrast = true),
        shape = RoundedCornerShape(24.dp),
        containerColor = Color.Transparent, tonalElevation = 0.dp, shadowElevation = 0.dp,
        border = null,
        content = content
    )
}

/** Shared native dialog chrome; action slots and Android modal semantics remain intact. */
@Composable
fun NovaWaterAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        dismissButton = dismissButton,
        title = title,
        text = text,
        modifier = Modifier.novaWaterPanel(seed = 204, contrast = true),
        containerColor = Color.Transparent,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        tonalElevation = 0.dp
    )
}

/** Brief connecting water drop, drawn only during a menu's existing opening/closing spring. */
@Composable
fun NovaGlassDropTrail(progress: Float, modifier: Modifier = Modifier) {
    if (progress <= 0.05f || progress >= 0.86f) return
    val pulse = kotlin.math.sin((progress.coerceIn(0f, 1f) * Math.PI).toDouble()).toFloat()
    Box(modifier.size(width = 18.dp, height = 28.dp)
        .graphicsLayer {
            alpha = pulse * 0.85f
            scaleY = 0.38f + pulse * 0.72f
            transformOrigin = TransformOrigin(0.5f, 0f)
        }.novaLiquidGlass(12.dp, panel = true))
}

/** Compact overflow row with the same Material action and a temporary liquid press lens. */
@Composable
fun NovaGlassMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.60f, stiffness = 520f), label = "overflow glass press")
    DropdownMenuItem(text = text, onClick = onClick, leadingIcon = leadingIcon,
        modifier = Modifier.scale(scale).then(if (pressed) Modifier.novaLiquidGlass(20.dp, accent = true) else Modifier),
        interactionSource = interaction)
}

/** The Material switch still owns toggling, accessibility, the touch target and animation. */
@Composable
fun NovaGlassSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = modifier,
        colors = SwitchDefaults.colors(
            checkedThumbColor = c.surface.copy(alpha = 0.83f),
            checkedTrackColor = c.primary.copy(alpha = 0.70f),
            checkedBorderColor = c.primary.copy(alpha = 0.50f),
            uncheckedThumbColor = c.surface.copy(alpha = 0.82f),
            uncheckedTrackColor = c.surfaceVariant.copy(alpha = 0.48f),
            uncheckedBorderColor = c.outline.copy(alpha = 0.40f)
        ),
        thumbContent = { Box(Modifier.size(18.dp).novaLiquidGlass(12.dp, panel = true)) }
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

/** Record only while an in-process menu is visible/animating. Never reads or persists pixels. */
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
fun Modifier.novaGlassLens(
    source: NovaGlassBackdrop, radius: Dp, active: Boolean, settled: Boolean = true,
    backdropBase: Color? = null
): Modifier {
    // The mini monitor records the transparent chat lane; use its matching scene tint.
    val fallback = backdropBase ?: MaterialTheme.colorScheme.surface
    if (!active || Build.VERSION.SDK_INT < 31) {
        // Prefer a readable glass-like surface to ghosted text on unsupported GPUs.
        return clip(RoundedCornerShape(radius)).background(fallback.copy(alpha = 0.88f))
    }
    val lens = rememberGraphicsLayer()
    var origin by remember { mutableStateOf(Offset.Zero) }
    return clip(RoundedCornerShape(radius)).onGloballyPositioned {
        origin = it.positionInRoot()
    }.drawWithCache {
        val effect = runCatching {
            novaOpticalEffect(size.width, size.height, 9.dp.toPx(), 3.dp.toPx(), radius.toPx(), settled)
        }.getOrNull()
        onDrawWithContent {
            // Opaque fallback prevents an unfiltered copy of the chat showing through
            // while the first frame is recorded or if the shader is unsupported.
            val captured = source.hasLayout && effect != null && size.minDimension > 0f
            drawRect(fallback.copy(alpha = if (captured) 1f else 0.84f))
            if (captured) {
                val relative = origin - source.origin
                lens.record {
                    // Give the optical effect a uniform scene even outside the captured
                    // chat lane. Transparent pixels must not become a rectangular seam.
                    drawRect(fallback)
                    translate(-relative.x, -relative.y) { drawLayer(source.layer) }
                }
                lens.renderEffect = effect
                drawLayer(lens)
                // Veil behind labels only; optical edge still shows the scene refraction.
                drawRect(fallback.copy(alpha = 0.30f))
            }
            drawContent()
        }
    }
}

@RequiresApi(31)
private fun novaOpticalEffect(width: Float, height: Float, blurRadius: Float, edge: Float, corner: Float, settled: Boolean): RenderEffect {
    val blur = AndroidRenderEffect.createBlurEffect(blurRadius, blurRadius, Shader.TileMode.CLAMP)
    // Keep GPU blur on API 31/32 and even if AGSL is rejected by an API 33+ driver.
    val effect = if (Build.VERSION.SDK_INT >= 33 && settled) {
        runCatching { AndroidRenderEffect.createChainEffect(novaWaterRefraction(width, height, edge, corner), blur) }
            .getOrDefault(blur)
    } else blur
    return effect.asComposeRenderEffect()
}

@RequiresApi(33)
private fun novaWaterRefraction(width: Float, height: Float, edge: Float, corner: Float): AndroidRenderEffect {
    val shader = RuntimeShader("""
        uniform shader scene;
        uniform float2 bounds;
        uniform float edge;
        uniform float corner;
        half4 main(float2 p) {
            float2 center = bounds * 0.5;
            float r = min(corner, min(center.x, center.y));
            float2 delta = p - center;
            float2 q = abs(delta) - (center - r);
            float2 outside = max(q, float2(0.0));
            float signedDistance = length(outside) + min(max(q.x, q.y), 0.0) - r;
            float rim = 1.0 - smoothstep(0.0, max(edge, 1.0), max(-signedDistance, 0.0));
            float2 normal = q.x > q.y ? float2(sign(delta.x), 0.0) : float2(0.0, sign(delta.y));
            if (length(outside) > 0.01) normal = outside / length(outside) * sign(delta);
            float2 limit = max(bounds - 1.0, float2(0.0));
            float2 bend = normal * rim * rim * edge;
            float2 pos = clamp(p - bend * 0.78, float2(0.0), limit);
            half4 base = scene.eval(pos);
            if (rim <= 0.01) return base;
            half4 red = scene.eval(clamp(pos + normal * rim * 0.35, float2(0.0), limit));
            half4 blue = scene.eval(clamp(pos - normal * rim * 0.35, float2(0.0), limit));
            return half4(red.r, base.g, blue.b, base.a);
        }
    """.trimIndent())
    shader.setFloatUniform("bounds", width, height)
    shader.setFloatUniform("edge", edge)
    shader.setFloatUniform("corner", corner)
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
