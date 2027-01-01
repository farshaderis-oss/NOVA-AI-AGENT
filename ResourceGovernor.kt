package com.example.novaaiagent.platform.localai

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager

data class ResourceSnapshot(
    val availableRamMb: Long,
    val totalRamMb: Long,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val thermalStatusLabel: String,
    val canLoadHeavyOfflineModel: Boolean
)

class ResourceGovernor(context: Context) {
    private val appContext = context.applicationContext

    fun snapshot(): ResourceSnapshot {
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        val availMb = info.availMem / (1024L * 1024L)
        val totalMb = (info.totalMem / (1024L * 1024L)).coerceAtLeast(1L)

        val batteryIntent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 0
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        val thermalLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val pm = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
            when (pm.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> "Normal"
                PowerManager.THERMAL_STATUS_LIGHT -> "Light"
                PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
                PowerManager.THERMAL_STATUS_SEVERE -> "Severe"
                PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
                else -> "Elevated"
            }
        } else {
            "Unavailable"
        }

        val safeForHeavyModel = availMb >= 1400L && (charging || pct >= 15) && thermalLabel !in setOf("Severe", "Critical")
        return ResourceSnapshot(
            availableRamMb = availMb,
            totalRamMb = totalMb,
            batteryPercent = pct.coerceIn(0, 100),
            isCharging = charging,
            thermalStatusLabel = thermalLabel,
            canLoadHeavyOfflineModel = safeForHeavyModel
        )
    }
}

/** Optional model work never competes for scarce device resources. */
object SupplementalInferencePolicy {
    fun allowed(availableRamMb: Long, batteryPercent: Int, charging: Boolean,
                thermalLabel: String, lowMemory: Boolean, powerSave: Boolean): Boolean =
        availableRamMb >= 900L && !lowMemory && !powerSave &&
            (charging || batteryPercent >= 20) &&
            thermalLabel in setOf("Normal", "Light", "Moderate", "Unavailable")

    fun allowed(snapshot: ResourceSnapshot, lowMemory: Boolean, powerSave: Boolean): Boolean =
        allowed(snapshot.availableRamMb, snapshot.batteryPercent, snapshot.isCharging,
            snapshot.thermalStatusLabel, lowMemory, powerSave) &&
            AdaptiveResourcePolicy.evaluate(snapshot).pressure != ResourcePressure.CRITICAL
}
