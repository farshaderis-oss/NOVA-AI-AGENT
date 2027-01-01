package com.example.novaaiagent.ui.components

import android.animation.ValueAnimator
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.PowerManager
import android.os.Build
import android.graphics.Paint
import android.graphics.RuntimeShader
import androidx.annotation.RequiresApi
import android.view.Surface
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import com.example.novaaiagent.domain.model.NovaAppearanceStyle
import com.example.novaaiagent.ui.theme.LocalNovaAppearanceStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

/** Shared draw-only snapshot. Content placement and hit targets never depend on motion. */
internal data class NovaWaterFrame(
    val time: Float = 0f,
    val x: Float = 0f,
    val y: Float = 0f,
    val wave: Float = 0f,
    val spillAge: Float = 2f,
    val spillX: Float = 1f,
    val spillY: Float = 0f,
    val strength: Float = 0f
)

/** Natural screen coordinates: x right, y down; rotation is in quarter turns. */
internal fun novaWaterScreenAxes(x: Float, y: Float, rotation: Int): Pair<Float, Float> =
    when (rotation) {
        1 -> -y to x
        2 -> -x to -y
        3 -> y to -x
        else -> x to y
    }

/** Small bounded spring/drag solver, independent of Android; gravity filter + transient inertia. */
internal class NovaWaterPhysics {
    private var gx = 0f
    private var gy = 0f
    private var gz = 0f
    private var lastSample = 0L
    private var primed = false
    private var rotation = 0
    private var targetX = 0f
    private var targetY = 0f
    private var px = 0f
    private var py = 0f
    private var vx = 0f
    private var vy = 0f
    private var wave = 0f
    private var time = 0f
    private var age = 2f
    private var spillX = 1f
    private var spillY = 0f
    private var strength = 0f

    fun sensor(ax: Float, ay: Float, az: Float, timestamp: Long, displayRotation: Int) {
        if (!ax.isFinite() || !ay.isFinite() || !az.isFinite()) return
        if (!primed || rotation != displayRotation || timestamp <= lastSample || timestamp - lastSample > 500_000_000L) {
            gx = ax; gy = ay; gz = az
            primed = true
            rotation = displayRotation
            lastSample = timestamp
            val g = novaWaterScreenAxes(-gx / 9.81f, gy / 9.81f, rotation)
            targetX = g.first.coerceIn(-1f, 1f)
            targetY = g.second.coerceIn(-1f, 1f)
            return
        }
        val dt = ((timestamp - lastSample) / 1_000_000_000f).coerceIn(0.005f, 0.10f)
        lastSample = timestamp
        val alpha = 0.23f / (0.23f + dt)
        gx = alpha * gx + (1f - alpha) * ax
        gy = alpha * gy + (1f - alpha) * ay
        gz = alpha * gz + (1f - alpha) * az
        val g = novaWaterScreenAxes(-gx / 9.81f, gy / 9.81f, rotation)
        targetX = g.first.coerceIn(-1f, 1f)
        targetY = g.second.coerceIn(-1f, 1f)
        val linear = novaWaterScreenAxes(-(ax - gx), ay - gy, rotation)
        val z = az - gz
        val magnitude = sqrt(linear.first * linear.first + linear.second * linear.second + z * z)
        vx = (vx + linear.first.coerceIn(-12f, 12f) * dt * 1.9f).coerceIn(-4f, 4f)
        vy = (vy + linear.second.coerceIn(-12f, 12f) * dt * 1.9f).coerceIn(-4f, 4f)
        wave = maxOf(wave, ((magnitude - 1.2f) / 10f).coerceIn(0f, 1f))
        // A strong shake only: cooldown prevents repeated overflow from a noisy sensor stream.
        if (magnitude >= 6.4f && age >= 0.95f) {
            val planar = sqrt(linear.first * linear.first + linear.second * linear.second)
            spillX = if (planar > 0.8f) linear.first / planar else if (targetX < 0f) -1f else 1f
            spillY = if (planar > 0.8f) linear.second / planar else 0f
            strength = ((magnitude - 4f) / 10f).coerceIn(0.3f, 1f)
            age = 0f
        }
    }

    fun advance(seconds: Float): NovaWaterFrame {
        val dt = if (seconds.isFinite()) seconds.coerceIn(0f, 0.05f) else 0f
        time = (time + dt) % 3600f
        // Underdamped spring, smoothly returning from inertia to the gravity-controlled equilibrium.
        vx = (vx + (24f * (targetX * 0.62f - px) - 5.2f * vx) * dt).coerceIn(-4f, 4f)
        vy = (vy + (24f * (targetY * 0.55f - py) - 5.2f * vy) * dt).coerceIn(-4f, 4f)
        px = (px + vx * dt).coerceIn(-1f, 1f)
        py = (py + vy * dt).coerceIn(-1f, 1f)
        wave = (wave * (1f - 2.4f * dt)).coerceIn(0f, 1f)
        age = (age + dt).coerceAtMost(2f)
        return NovaWaterFrame(time, px, py, wave, age, spillX, spillY, strength)
    }
}

/** Only one listener and one ~30 FPS producer for the entire chat, stopped on pause/disposal. */
@Composable
internal fun rememberNovaWaterMotion(): State<NovaWaterFrame> {
    val app = LocalContext.current.applicationContext
    val view = LocalView.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val active = remember(lifecycle) { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    val frame = remember { mutableStateOf(NovaWaterFrame()) }
    val engine = remember(active.value) { NovaWaterPhysics() }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ ->
            active.value = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val animate = LocalNovaAppearanceStyle.current == NovaAppearanceStyle.LIVING_WATER &&
        active.value && ValueAnimator.areAnimatorsEnabled()
    DisposableEffect(app, view, engine, animate) {
        val manager = app.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accelerometer = if (animate) manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) else null
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.values.size < 3) return
                val rotation = when (view.display?.rotation) {
                    Surface.ROTATION_90 -> 1
                    Surface.ROTATION_180 -> 2
                    Surface.ROTATION_270 -> 3
                    else -> 0
                }
                engine.sensor(event.values[0], event.values[1], event.values[2], event.timestamp, rotation)
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (accelerometer != null) manager?.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_GAME)
        onDispose { manager?.unregisterListener(listener) }
    }
    LaunchedEffect(animate, engine) {
        if (!animate) {
            frame.value = NovaWaterFrame()
            return@LaunchedEffect
        }
        val power = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val interval = if (power?.isPowerSaveMode == true) 50L else 33L
        var last = System.nanoTime()
        while (isActive) {
            delay(interval)
            val now = System.nanoTime()
            frame.value = engine.advance((now - last) / 1_000_000_000f)
            last = now
        }
    }
    return frame
}

/**
 * Content-sized free liquid, not a glass panel or a touch overlay. The cubic contour, shadow,
 * meniscus and transient drops are procedural optical approximations, not a particle simulation.
 * API 33+ uses a signed-distance optical height field; older devices use a shaded cubic contour.
 * The local gutter keeps the moving silhouette within its measured layout node.
 * Reading motion only inside onDrawWithContent avoids rebuilding Compose click handlers.
 */
@Composable
internal fun Modifier.novaLivingWater(
    motion: State<NovaWaterFrame>,
    seed: Int = 0,
    accent: Boolean = false,
    contrast: Boolean = false
): Modifier {
    val colors = MaterialTheme.colorScheme
    if (LocalNovaAppearanceStyle.current == NovaAppearanceStyle.CLASSIC_GLASS) {
        // Reuse the original cached glass renderer; do not create a water shader or read motion.
        val radius = 24.dp
        val base = if (contrast) this.background(colors.surface.copy(alpha = 0.90f), RoundedCornerShape(radius)) else this
        return base.novaLiquidGlass(radius = radius, panel = contrast, accent = accent)
    }
    val dark = colors.background.luminance() < 0.35f
    val material = if (dark) Color(0xFF26364D) else Color(0xFFE6F1FF)
    val deep = if (dark) Color(0xFF182A4A) else Color(0xFF4178B8)
    val gleam = if (dark) Color(0xFFB9DEFF) else Color.White
    val coreAlpha = if (contrast) 0.96f else if (dark) 0.74f else 0.20f
    val phase = ((seed and 1023) / 1024f) * 6.2831853f
    return drawWithCache {
        val path = Path()
        val tiny = size.minDimension < 16.dp.toPx()
        // Keep the outline close to the content box, including very short labels.
        // Large gutters and oversized corner radii used to cut across multi-line text.
        val edge = minOf(6.dp.toPx(), size.minDimension * 0.17f)
        val width = size.width
        val height = size.height
        val bulk = (height / 56.dp.toPx()).coerceIn(0.65f, 2.6f)
        val body = Brush.verticalGradient(listOf(
            gleam.copy(alpha = if (contrast) 0.88f else 0.30f),
            material.copy(alpha = coreAlpha),
            (if (accent) colors.primaryContainer else material).copy(alpha = coreAlpha),
            deep.copy(alpha = if (dark) 0.62f else 0.28f)
        ))
        val optics = Brush.linearGradient(
            0f to gleam.copy(alpha = 0.99f),
            0.17f to deep.copy(alpha = 0.48f),
            0.37f to gleam.copy(alpha = 0.96f),
            0.60f to deep.copy(alpha = 0.32f),
            0.79f to gleam.copy(alpha = 0.98f),
            1f to deep.copy(alpha = 0.48f)
        )
        val reflected = Brush.verticalGradient(listOf(
            gleam.copy(alpha = 0.72f), gleam.copy(alpha = 0.06f), Color.Transparent,
            deep.copy(alpha = 0.28f), gleam.copy(alpha = 0.85f)
        ))
        val dropLight = Color.White
        val stroke = 1.05.dp.toPx()
        val pixelDensity = density
        var gpu = if (Build.VERSION.SDK_INT >= 33 && !tiny) {
            runCatching { NovaDropletShader() }.getOrNull()
        } else null
        onDrawWithContent {
            if (tiny) {
                drawContent()
                return@onDrawWithContent
            }
            val f = motion.value
            val cycle = f.time * (1.65f / bulk) + phase
            // Eight rounded-corner tangency points, plus smoothly bowed edges.
            // Every control point stays in a bounded envelope, so the text never
            // loses its background as the message grows vertically.
            val drift = minOf(2.8.dp.toPx(), edge * 0.48f)
            val shiftX = f.x * drift
            val shiftY = (f.y * 0.55f + sin(cycle) * 0.45f) * drift
            val l = edge + shiftX
            val r = width - edge + shiftX
            val t = edge + shiftY
            val b = height - edge + shiftY
            val w = r - l
            val h = b - t
            val cr = minOf(42.dp.toPx(), h * 0.46f, w * 0.41f)
            val amplitude = minOf(3.5.dp.toPx(), edge * 0.46f, cr * 0.32f)
            val swell = 0.62f + f.wave * 0.38f
            val topWave = amplitude * swell * sin(cycle * 1.15f + phase)
            val bottomWave = amplitude * (0.55f + 0.45f * swell * sin(cycle * 1.15f + phase + 2.4f))
            val leftWave = amplitude * (f.x * 0.55f + sin(cycle * 0.83f) * 0.45f)
            val rightWave = amplitude * (f.x * 0.55f + sin(cycle * 0.83f + 1.8f) * 0.45f)
            // A connected capillary lobe; bounded inside the gutter even during motion.
            val lobe = if (!contrast && width > 48.dp.toPx() && height > 30.dp.toPx()) minOf(edge * 0.34f, amplitude) else 0f
            val mx = (l + r) * 0.5f
            val my = (t + b) * 0.5f
            val dx = (mx - l - cr) / 3f
            val dy = (my - t - cr) / 3f
            val k = cr * 0.55228475f
            path.reset()
            path.moveTo(l + cr, t)
            path.cubicTo(l + cr + dx, t, mx - dx, t + topWave, mx, t + topWave)
            path.cubicTo(mx + dx, t + topWave, r - cr - dx, t, r - cr, t)
            path.cubicTo(r - cr + k, t, r, t + cr - k, r, t + cr)
            path.cubicTo(r, t + cr + dy, r + rightWave + lobe, my - dy, r + rightWave + lobe, my)
            path.cubicTo(r + rightWave + lobe, my + dy, r, b - cr - dy, r, b - cr)
            path.cubicTo(r, b - cr + k, r - cr + k, b, r - cr, b)
            path.cubicTo(r - cr - dx, b, mx + dx, b + bottomWave, mx, b + bottomWave)
            path.cubicTo(mx - dx, b + bottomWave, l + cr + dx, b, l + cr, b)
            path.cubicTo(l + cr - k, b, l, b - cr + k, l, b - cr)
            path.cubicTo(l, b - cr - dy, l + leftWave, my + dy, l + leftWave, my)
            path.cubicTo(l + leftWave, my - dy, l, t + cr + dy, l, t + cr)
            path.cubicTo(l, t + cr - k, l + cr - k, t, l + cr, t)
            path.close()
            // GPU lighting is optional, and a driver/compiler failure never blocks the chat.
            var rendered = false
            if (Build.VERSION.SDK_INT >= 33) {
                gpu?.let { shader ->
                    try {
                        drawIntoCanvas { canvas ->
                            if (canvas.nativeCanvas.isHardwareAccelerated) {
                                shader.draw(canvas.nativeCanvas, width, height, pixelDensity, edge, cycle, f,
                                    material, deep, dark, contrast, accent)
                                rendered = true
                            }
                        }
                    } catch (_: RuntimeException) {
                        gpu = null
                    }
                }
            }
            if (!rendered) {
                translate(left = 0.8.dp.toPx(), top = 3.2.dp.toPx()) {
                    drawPath(path, deep.copy(alpha = if (dark) 0.22f else 0.07f), style = Stroke(width = 6.dp.toPx()))
                    drawPath(path, deep.copy(alpha = if (dark) 0.30f else 0.11f), style = Stroke(width = 3.dp.toPx()))
                    drawPath(path, deep.copy(alpha = if (dark) 0.31f else 0.10f))
                }
                drawPath(path, body)
                drawPath(path, reflected, style = Stroke(width = stroke * 3.4f))
                drawPath(path, optics, style = Stroke(width = stroke))
            }
            // A few independently phased drops after real acceleration; never a moving hit target.
            val localAge = f.spillAge - ((seed and 7) * 0.018f)
            if (localAge in 0f..0.80f) {
                val count = if (width > 170.dp.toPx() && f.strength > 0.65f) 3 else 2
                repeat(count) { i ->
                    val p = (localAge - i * 0.075f) / 0.65f
                    if (p in 0f..1f) {
                        val radius = (1.3f + (1f - i * 0.17f) * f.strength).dp.toPx() * (1f - p * 0.35f)
                        val side = if (f.spillX < 0f) -1f else 1f
                        val x = if (side < 0f) l - edge * (0.35f + p) else r + edge * (0.35f + p)
                        val y = (if (abs(f.spillX) < 0.35f && f.spillY > 0f) b else t + h * (0.35f + i * 0.16f)) + edge * (p + p * p)
                        val center = Offset(x.coerceIn(radius, width - radius), y.coerceIn(radius, height - radius))
                        val opacity = (1f - p).coerceIn(0f, 1f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(dropLight.copy(alpha = opacity), material.copy(alpha = opacity * 0.70f), deep.copy(alpha = opacity * 0.82f)),
                                center = center - Offset(radius * 0.25f, radius * 0.25f),
                                radius = radius * 1.25f
                            ), radius = radius, center = center
                        )
                        drawCircle(dropLight.copy(alpha = opacity * 0.94f), radius * 0.25f,
                            center - Offset(radius * 0.25f, radius * 0.25f))
                    }
                }
            }
            drawContent()
        }
    }
}

/**
 * Resting liquid for large navigation surfaces and secondary pages. It shares the
 * chat's optical renderer but never registers a sensor or starts a frame loop.
 * High contrast is reserved for modal overlays so the conversation cannot ghost
 * through their labels. The compact rail keeps its existing moving material.
 */
@Composable
fun Modifier.novaWaterPanel(seed: Int = 0, accent: Boolean = false, contrast: Boolean = false): Modifier {
    val resting = remember { mutableStateOf(NovaWaterFrame()) }
    return novaLivingWater(resting, seed = seed, accent = accent, contrast = contrast)
}

/**
 * Analytic water optics, not a full scene capture: distance defines the thickness, the
 * thickness gradient defines the surface normal, and a procedural studio light gives
 * reflection, Fresnel rim, internal caustic and floating shadow. Text is drawn afterwards.
 * Coordinates are dp so curvature and movement remain consistent across densities.
 */
@RequiresApi(33)
private class NovaDropletShader {
    private val shader = RuntimeShader(NOVA_DROPLET_AGSL)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = this@NovaDropletShader.shader }

    fun draw(
        canvas: android.graphics.Canvas, width: Float, height: Float, density: Float,
        edge: Float, cycle: Float, frame: NovaWaterFrame, material: Color, deep: Color,
        dark: Boolean, contrast: Boolean, accent: Boolean
    ) {
        shader.setFloatUniform("uSize", width / density, height / density)
        shader.setFloatUniform("uScale", density)
        shader.setFloatUniform("uEdge", edge / density)
        shader.setFloatUniform("uPhase", cycle)
        shader.setFloatUniform("uMotion", frame.x, frame.y, frame.wave)
        shader.setFloatUniform("uTint", material.red, material.green, material.blue)
        shader.setFloatUniform("uDeep", deep.red, deep.green, deep.blue)
        shader.setFloatUniform("uFlags", if (dark) 1f else 0f, if (contrast) 1f else 0f, if (accent) 1f else 0f)
        canvas.drawRect(0f, 0f, width, height, paint)
    }
}

private const val NOVA_DROPLET_AGSL = """
    uniform float2 uSize;
    uniform float uScale;
    uniform float uEdge;
    uniform float uPhase;
    uniform float3 uMotion;
    uniform float3 uTint;
    uniform float3 uDeep;
    uniform float3 uFlags;

    float square(float x) { return x*x; }

    float distanceToWater(float2 p) {
        float2 halfSize = uSize * 0.5 - uEdge;
        float a = min(uEdge * 0.48, 2.6);
        float2 drift = a * float2(uMotion.x, 0.55*uMotion.y + 0.45*sin(uPhase));
        float2 q = p - uSize*0.5 - drift;
        float2 uv = q / max(halfSize, float2(1.0));
        // Broad capillary waves and a gravity-driven bulge, not a rigid moving rectangle.
        float sidePool = exp(-square((uv.y-0.35-0.18*uMotion.y)*2.2));
        q.x += a * (0.70*sin(uv.y*3.1 + uPhase*0.81) + 0.34*uMotion.x*uv.y -
                    0.55*sidePool*(0.6+0.4*sin(uPhase*0.72))*clamp(uv.x,-1.0,1.0));
        q.y += a * (0.59*sin(uv.x*3.4 - uPhase*1.12) - 0.30*uMotion.y*uv.x);
        float corner = min(44.0, min(halfSize.x, halfSize.y)*0.91);
        corner *= 1.0 + 0.12*sin(uv.x*1.7 + uv.y*1.6 + uPhase*0.63);
        float2 k = abs(q) - halfSize + corner;
        float body = length(max(k, float2(0.0))) + min(max(k.x,k.y),0.0) - corner;
        // Smooth union with a small surface-tension lobe. It shares the same normal,
        // reflection and shadow as the main body instead of looking like an icon.
        if (uFlags.y < 0.5 && uSize.x > 48.0 && uSize.y > 30.0) {
            float beadRadius = min(uEdge*0.84, 4.6);
            // Continuous displacement along the right edge, never a jumping detached bead.
            float2 center = float2(halfSize.x - beadRadius*0.52,
                (0.12 + 0.18*sin(uPhase*0.52))*halfSize.y);
            float bead = length(q-center) - beadRadius;
            float join = max(1.0, beadRadius*0.70);
            float blend = max(join-abs(body-bead),0.0)/join;
            body = min(body,bead) - blend*blend*join*0.25;
        }
        return body;
    }

    float heightAt(float d, float radius) {
        float t = clamp(-d / radius, 0.0, 1.0);
        return radius * sqrt(max(0.0, t*(2.0-t)));
    }

    half4 main(float2 pixel) {
        float2 p = pixel/uScale;
        float d = distanceToWater(p);
        float aa = max(0.35, 0.9/uScale);
        float mask = 1.0 - smoothstep(-aa, aa, d);
        // Shadow at a different position makes the liquid read as suspended above the page.
        float shadowD = distanceToWater(p - float2(0.9 + 0.6*uMotion.x, 2.9));
        float ambient = exp(-square(max(shadowD, 0.0)/3.8));
        float contact = exp(-square(max(shadowD, 0.0)/1.5));
        float shadow = (ambient*0.11 + contact*0.12)*(1.0-mask)*mix(1.0,1.55,uFlags.x);
        if (mask < 0.001) {
            return half4(half3(uDeep * shadow), half(shadow));
        }

        float radius = min(23.0, max(3.0, min(uSize.x,uSize.y)*0.38));
        float h = heightAt(d,radius);
        float stepSize = max(0.55, 1.0/uScale);
        float dx = heightAt(distanceToWater(p+float2(stepSize,0.0)),radius) -
                   heightAt(distanceToWater(p-float2(stepSize,0.0)),radius);
        float dy = heightAt(distanceToWater(p+float2(0.0,stepSize)),radius) -
                   heightAt(distanceToWater(p-float2(0.0,stepSize)),radius);
        float2 uv = p/uSize;
        // Slow rippling normals provide a curved lens even in the middle of long messages.
        float2 ripple = 0.042 * float2(
            sin(uv.x*7.0+uv.y*3.0-uPhase),
            cos(uv.y*6.0-uv.x*3.0+uPhase*0.83)) * (1.0+uMotion.z);
        float3 n = normalize(float3(-float2(dx,dy)/(2.0*stepSize) + ripple, 1.0));
        float3 view = float3(0.0,0.0,1.0);
        float3 light = normalize(float3(-0.55+uMotion.x*0.18,-0.68,0.72));
        float3 halfway = normalize(light+view);
        float fresnel = 0.020 + 0.980*pow(1.0-clamp(n.z,0.0,1.0),5.0);
        float glossy = pow(max(dot(n,halfway),0.0),38.0);
        float softLight = pow(max(dot(n,halfway),0.0),8.0);
        float depth = h/radius;
        float rim = exp(-square((d+0.65)/0.78));
        float lower = smoothstep(0.0,0.75,n.y);
        float upper = smoothstep(0.03,0.88,-n.y);
        float caustic = exp(-square((d+radius*0.52)/(radius*0.18+0.2)))*lower;
        float3 reflected = mix(uDeep,float3(1.0),clamp(0.35+0.52*upper+0.20*softLight,0.0,1.0));
        float3 tint = mix(uTint, uDeep, 0.08+0.22*lower*(1.0-depth));
        tint = mix(tint, reflected, min(0.82, fresnel+0.10*softLight));
        tint = mix(tint,float3(0.95,0.99,1.0),clamp(glossy*0.83+rim*upper*0.64+caustic*0.50,0.0,0.96));
        float opacity = mix(0.14,0.68,uFlags.x) + 0.06*uFlags.z;
        opacity = max(opacity, 0.94*uFlags.y);
        opacity = clamp(opacity+0.60*fresnel+0.36*glossy+0.40*rim+0.36*caustic,0.0,0.99);
        float a = opacity * mask;
        // Premultiplied source-over for AGSL. No sampled or blurred text layer.
        float3 rgb = tint*a + uDeep*shadow*(1.0-a);
        return half4(half3(rgb), half(a+shadow*(1.0-a)));
    }
"""
