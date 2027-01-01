package com.example.novaaiagent.ui.components

import android.animation.ValueAnimator
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.PowerManager
import android.view.Surface
import androidx.compose.material3.MaterialTheme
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
    val animate = active.value && ValueAnimator.areAnimatorsEnabled()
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
 * meniscus and transient drops are procedural two-dimensional optical approximations.
 * The reserved outer gutter keeps detached drops and moving edges within each layout node.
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
    val dark = colors.background.luminance() < 0.35f
    val material = if (dark) Color(0xFF26364D) else Color(0xFFE6F1FF)
    val deep = if (dark) Color(0xFF182A4A) else Color(0xFF4178B8)
    val gleam = if (dark) Color(0xFFB9DEFF) else Color.White
    val coreAlpha = if (contrast) 0.96f else if (dark) 0.77f else 0.44f
    val phase = ((seed and 1023) / 1024f) * 6.2831853f
    return drawWithCache {
        val path = Path()
        val tiny = size.minDimension < 16.dp.toPx()
        // Keep the outline close to the content box, including very short labels.
        // Large gutters and oversized corner radii used to cut across multi-line text.
        val edge = minOf(2.8.dp.toPx(), size.minDimension * 0.12f)
        val width = size.width
        val height = size.height
        val bulk = (height / 56.dp.toPx()).coerceIn(0.65f, 2.6f)
        val body = Brush.verticalGradient(listOf(
            gleam.copy(alpha = if (contrast) 0.88f else 0.54f),
            material.copy(alpha = coreAlpha),
            (if (accent) colors.primaryContainer else material).copy(alpha = coreAlpha),
            deep.copy(alpha = if (dark) 0.54f else 0.16f)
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
        val stroke = 0.9.dp.toPx()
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
            val drift = minOf(0.55.dp.toPx(), edge * 0.18f)
            val shiftX = f.x * drift
            val shiftY = (f.y * 0.55f + sin(cycle) * 0.45f) * drift
            val l = edge + shiftX
            val r = width - edge + shiftX
            val t = edge + shiftY
            val b = height - edge + shiftY
            val w = r - l
            val h = b - t
            val cr = minOf(13.dp.toPx(), h * 0.25f, w * 0.25f)
            val amplitude = minOf(1.25.dp.toPx(), edge * 0.32f, cr * 0.28f)
            val swell = 0.35f + f.wave * 0.65f
            val topWave = amplitude * swell * sin(cycle * 1.15f + phase)
            val bottomWave = amplitude * swell * sin(cycle * 1.15f + phase + 2.4f)
            val leftWave = amplitude * (f.x * 0.55f + sin(cycle * 0.83f) * 0.45f)
            val rightWave = amplitude * (f.x * 0.55f + sin(cycle * 0.83f + 1.8f) * 0.45f)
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
            path.cubicTo(r, t + cr + dy, r + rightWave, my - dy, r + rightWave, my)
            path.cubicTo(r + rightWave, my + dy, r, b - cr - dy, r, b - cr)
            path.cubicTo(r, b - cr + k, r - cr + k, b, r - cr, b)
            path.cubicTo(r - cr - dx, b, mx + dx, b + bottomWave, mx, b + bottomWave)
            path.cubicTo(mx - dx, b + bottomWave, l + cr + dx, b, l + cr, b)
            path.cubicTo(l + cr - k, b, l, b - cr + k, l, b - cr)
            path.cubicTo(l, b - cr - dy, l + leftWave, my + dy, l + leftWave, my)
            path.cubicTo(l + leftWave, my - dy, l, t + cr + dy, l, t + cr)
            path.cubicTo(l, t + cr - k, l + cr - k, t, l + cr, t)
            path.close()
            translate(top = 0.65.dp.toPx()) { drawPath(path, color = deep.copy(alpha = if (dark) 0.30f else 0.12f)) }
            drawPath(path, body)
            drawPath(path, reflected, style = Stroke(width = stroke * 1.55f))
            drawPath(path, optics, style = Stroke(width = stroke))
            // A few independently phased drops after real acceleration; never a moving hit target.
            val localAge = f.spillAge - ((seed and 7) * 0.018f)
            if (localAge in 0f..0.80f) {
                val count = if (width > 170.dp.toPx() && f.strength > 0.65f) 3 else 2
                repeat(count) { i ->
                    val p = (localAge - i * 0.075f) / 0.65f
                    if (p in 0f..1f) {
                        val radius = (1.3f + (1f - i * 0.17f) * f.strength).dp.toPx() * (1f - p * 0.35f)
                        val side = if (f.spillX < 0f) -1f else 1f
                        val x = if (side < 0f) l - edge * p else r + edge * p
                        val y = (if (abs(f.spillX) < 0.35f && f.spillY > 0f) b else t + h * (0.35f + i * 0.16f)) + edge * p * p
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
