package com.example.novaaiagent.ui.components

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.novaaiagent.domain.model.AppLanguage
import com.example.novaaiagent.ui.theme.NovaBlue
import com.example.novaaiagent.ui.theme.NovaGreen
import com.example.novaaiagent.ui.theme.NovaPurple
import com.example.novaaiagent.ui.theme.NovaRed
import com.example.novaaiagent.ui.theme.NovaYellow

data class DeviceTelemetrySnapshot(
    val batteryPercent: Int,
    val isCharging: Boolean,
    val usedRamMb: Long,
    val totalRamMb: Long,
    val freeStorageGb: Long,
    val totalStorageGb: Long,
    val cpuCores: Int,
    val cpuAbi: String,
    val gpuRenderer: String
)

private fun readDeviceTelemetry(context: Context): DeviceTelemetrySnapshot {
    val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    val batteryPct = if (level >= 0 && scale > 0) (level * 100) / scale else 0
    val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val memInfo = ActivityManager.MemoryInfo()
    am.getMemoryInfo(memInfo)
    val totalRamMb = memInfo.totalMem / (1024L * 1024L)
    val availRamMb = memInfo.availMem / (1024L * 1024L)
    val usedRamMb = (totalRamMb - availRamMb).coerceAtLeast(0L)

    val stat = StatFs(Environment.getDataDirectory().path)
    val totalStorageGb = (stat.blockCountLong * stat.blockSizeLong) / (1024L * 1024L * 1024L)
    val freeStorageGb = (stat.availableBlocksLong * stat.blockSizeLong) / (1024L * 1024L * 1024L)

    val gpuInfo = queryGpuRendererSafe()
    return DeviceTelemetrySnapshot(
        batteryPercent = batteryPct.coerceIn(0, 100),
        isCharging = charging,
        usedRamMb = usedRamMb,
        totalRamMb = totalRamMb.coerceAtLeast(1L),
        freeStorageGb = freeStorageGb,
        totalStorageGb = totalStorageGb.coerceAtLeast(1L),
        cpuCores = Runtime.getRuntime().availableProcessors(),
        cpuAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown",
        gpuRenderer = gpuInfo
    )
}

private fun queryGpuRendererSafe(): String {
    return runCatching {
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) return@runCatching "OpenGL ES"
        val attrib = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        EGL14.eglChooseConfig(display, attrib, 0, configs, 0, 1, numConfigs, 0)
        val cfg = configs.firstOrNull() ?: return@runCatching "OpenGL ES"
        val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
        val ctx = EGL14.eglCreateContext(display, cfg, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
        val surfAttribs = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
        val surf = EGL14.eglCreatePbufferSurface(display, cfg, surfAttribs, 0)
        EGL14.eglMakeCurrent(display, surf, surf, ctx)
        val renderer = GLES20.glGetString(GLES20.GL_RENDERER)?.take(28) ?: "OpenGL ES"
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(display, surf)
        EGL14.eglDestroyContext(display, ctx)
        renderer
    }.getOrDefault("OpenGL ES / GPU")
}

@Composable
fun DeviceStatusGaugesCard(
    language: AppLanguage,
    refreshKey: Int = 0,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isFa = language == AppLanguage.FA
    val snap = remember(refreshKey) { readDeviceTelemetry(context) }

    val ramFraction by animateFloatAsState(
        targetValue = (snap.usedRamMb.toFloat() / snap.totalRamMb.toFloat()).coerceIn(0f, 1f),
        animationSpec = tween(700),
        label = "ramGauge"
    )
    val storageUsedFraction by animateFloatAsState(
        targetValue = (1f - snap.freeStorageGb.toFloat() / snap.totalStorageGb.toFloat()).coerceIn(0f, 1f),
        animationSpec = tween(700),
        label = "storageGauge"
    )
    val batteryFraction by animateFloatAsState(
        targetValue = (snap.batteryPercent / 100f).coerceIn(0f, 1f),
        animationSpec = tween(700),
        label = "batteryGauge"
    )

    val batteryColor = when {
        snap.batteryPercent <= 20 -> NovaRed
        snap.batteryPercent <= 45 -> NovaYellow
        else -> NovaGreen
    }
    val ramColor = when {
        ramFraction >= 0.85f -> NovaRed
        ramFraction >= 0.65f -> NovaYellow
        else -> NovaBlue
    }

    Card(
        modifier = modifier.fillMaxWidth().novaWaterPanel(seed = 20),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isFa) "داشبورد زنده وضعیت دستگاه" else "Live Device Telemetry",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${Build.MODEL}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // RAM Circular Ring Gauge
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(64.dp)) {
                        Canvas(modifier = Modifier.size(58.dp)) {
                            val stroke = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                            drawArc(
                                color = ramColor.copy(alpha = 0.18f),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = stroke
                            )
                            drawArc(
                                color = ramColor,
                                startAngle = -90f,
                                sweepAngle = 360f * ramFraction,
                                useCenter = false,
                                style = stroke
                            )
                        }
                        Text(
                            text = "${(ramFraction * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = ramColor
                        )
                    }
                    Text(
                        text = if (isFa) "رم" else "RAM",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${snap.usedRamMb}/${snap.totalRamMb} MB",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Battery Filling Gauge
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(64.dp)) {
                        Canvas(modifier = Modifier.size(width = 50.dp, height = 28.dp)) {
                            val bodyW = size.width - 6.dp.toPx()
                            drawRoundRect(
                                color = batteryColor.copy(alpha = 0.25f),
                                topLeft = Offset.Zero,
                                size = Size(bodyW, size.height),
                                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                                style = Stroke(width = 2.2.dp.toPx())
                            )
                            val fillW = ((bodyW - 6.dp.toPx()) * batteryFraction).coerceAtLeast(0f)
                            drawRoundRect(
                                color = batteryColor,
                                topLeft = Offset(3.dp.toPx(), 3.dp.toPx()),
                                size = Size(fillW, size.height - 6.dp.toPx()),
                                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                            )
                            drawRoundRect(
                                color = batteryColor.copy(alpha = 0.65f),
                                topLeft = Offset(bodyW + 1.dp.toPx(), size.height * 0.28f),
                                size = Size(4.dp.toPx(), size.height * 0.44f),
                                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                            )
                        }
                    }
                    Text(
                        text = "${snap.batteryPercent}%${if (snap.isCharging) " ⚡" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = batteryColor
                    )
                    Text(
                        text = if (isFa) (if (snap.isCharging) "در حال شارژ" else "باتری") else (if (snap.isCharging) "Charging" else "Battery"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // CPU Chip Gauge
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(58.dp)
                            .background(NovaPurple.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${snap.cpuCores}c",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = NovaPurple
                            )
                            Text(
                                text = snap.cpuAbi.take(6),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "CPU",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "API ${Build.VERSION.SDK_INT}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Storage Progress Bar
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = if (isFa) "حافظه داخلی" else "Storage",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (isFa) "${snap.freeStorageGb}GB آزاد از ${snap.totalStorageGb}GB" else "${snap.freeStorageGb}GB free / ${snap.totalStorageGb}GB",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(999.dp))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(storageUsedFraction)
                            .height(8.dp)
                            .background(NovaBlue, RoundedCornerShape(999.dp))
                    )
                }
            }

            // Honest GPU Info Badge
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "GPU",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = NovaBlue
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = snap.gpuRenderer,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
