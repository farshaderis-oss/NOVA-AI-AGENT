package com.example.novaaiagent.platform.tools

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import com.example.novaaiagent.agent.ToolContract
import com.example.novaaiagent.agent.ToolInput
import com.example.novaaiagent.agent.ToolOutput
import com.example.novaaiagent.domain.model.RiskLevel
import com.example.novaaiagent.domain.model.ToolCategory

class BatteryStatusTool(private val context: Context) : ToolContract {
    override val id = "sys_battery_status"
    override val name = "Battery Status"
    override val description = "Read real battery level and charging status via BatteryManager"
    override val category = ToolCategory.SYSTEM
    override val inputSchema = emptyMap<String, String>()
    override val outputSchema = mapOf("percent" to "Int", "charging" to "Boolean")
    override val requiredPermissions = emptyList<String>()
    override val riskLevel = RiskLevel.LOW
    override val timeoutMs = 4000L
    override val supportsCancel = true

    override suspend fun execute(input: ToolInput): ToolOutput {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val charging = bm.isCharging
        val chargeFa = if (charging) "در حال شارژ" else "دشارژ"
        val chargeEn = if (charging) "charging" else "discharging"
        return ToolOutput(
            toolId = id,
            success = true,
            summaryFa = "میزان باتری: $pct% ($chargeFa)",
            summaryEn = "Battery level: $pct% ($chargeEn)",
            data = mapOf("percent" to pct.toString(), "charging" to charging.toString())
        )
    }
}

class DeviceInfoTool(private val context: Context) : ToolContract {
    override val id = "sys_device_info"
    override val name = "Device Info"
    override val description = "Read real Build, RAM, and Storage info"
    override val category = ToolCategory.SYSTEM
    override val inputSchema = emptyMap<String, String>()
    override val outputSchema = mapOf("model" to "String", "android" to "String", "ramMb" to "RamPair", "freeStorageGb" to "Long")
    override val requiredPermissions = emptyList<String>()
    override val riskLevel = RiskLevel.LOW
    override val timeoutMs = 5000L
    override val supportsCancel = true

    override suspend fun execute(input: ToolInput): ToolOutput {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val totalRamMb = memInfo.totalMem / (1024L * 1024L)
        val availRamMb = memInfo.availMem / (1024L * 1024L)

        val stat = StatFs(Environment.getDataDirectory().path)
        val freeGb = (stat.availableBlocksLong * stat.blockSizeLong) / (1024L * 1024L * 1024L)

        return ToolOutput(
            toolId = id,
            success = true,
            summaryFa = "دستگاه: ${Build.MANUFACTURER} ${Build.MODEL} • اندروید ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) • رم آزاد: ${availRamMb}/${totalRamMb}MB • حافظه آزاد: ${freeGb}GB",
            summaryEn = "Device: ${Build.MANUFACTURER} ${Build.MODEL} • Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) • Free RAM: ${availRamMb}/${totalRamMb}MB • Free Storage: ${freeGb}GB",
            data = mapOf(
                "model" to "${Build.MANUFACTURER} ${Build.MODEL}",
                "android" to Build.VERSION.RELEASE,
                "ramMb" to "$availRamMb/$totalRamMb",
                "freeStorageGb" to freeGb.toString()
            )
        )
    }
}

class OpenSystemSettingsTool(private val context: Context) : ToolContract {
    override val id = "sys_open_settings"
    override val name = "Open System Settings"
    override val description = "Open Wi-Fi, Bluetooth, Location, Notifications, or App Settings"
    override val category = ToolCategory.SYSTEM
    override val inputSchema = mapOf("target" to "wifi|bluetooth|location|notifications|app")
    override val outputSchema = mapOf("opened" to "String")
    override val requiredPermissions = emptyList<String>()
    override val riskLevel = RiskLevel.MEDIUM
    override val timeoutMs = 4000L
    override val supportsCancel = false

    override suspend fun execute(input: ToolInput): ToolOutput {
        val target = input.params["target"]?.lowercase() ?: input.query.lowercase()
        val action = when {
            "wifi" in target || "وای‌فای" in target || "وایفای" in target -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" in target || "بلوتوث" in target -> Settings.ACTION_BLUETOOTH_SETTINGS
            "location" in target || "مکان" in target || "gps" in target -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "notif" in target || "اعلان" in target -> Settings.ACTION_APP_NOTIFICATION_SETTINGS
            else -> Settings.ACTION_APPLICATION_DETAILS_SETTINGS
        }
        val intent = Intent(action).apply {
            if (action == Settings.ACTION_APPLICATION_DETAILS_SETTINGS) {
                data = Uri.fromParts("package", context.packageName, null)
            } else if (action == Settings.ACTION_APP_NOTIFICATION_SETTINGS) {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            ToolOutput(
                toolId = id,
                success = true,
                summaryFa = "صفحه تنظیمات درخواستی باز شد.",
                summaryEn = "Requested settings screen opened.",
                data = mapOf("opened" to action)
            )
        }.getOrElse {
            ToolOutput(
                toolId = id,
                success = false,
                summaryFa = "بازکردن تنظیمات امکان‌پذیر نشد.",
                summaryEn = "Unable to open settings screen.",
                errorCode = "SETTINGS_LAUNCH_FAILED"
            )
        }
    }
}

class LaunchIntentActionTool(private val context: Context) : ToolContract {
    override val id = "sys_launch_intent"
    override val name = "Launch Safe Intent Action"
    override val description = "Open camera, gallery, dialer (no auto-call), SMS draft (no auto-send), or set alarm"
    override val category = ToolCategory.MESSAGING
    override val inputSchema = mapOf("action" to "camera|gallery|dial|sms|alarm|app", "value" to "String")
    override val outputSchema = mapOf("launched" to "Boolean")
    override val requiredPermissions = emptyList<String>()
    override val riskLevel = RiskLevel.HIGH
    override val timeoutMs = 5000L
    override val supportsCancel = false

    override suspend fun execute(input: ToolInput): ToolOutput {
        val action = input.params["action"]?.lowercase() ?: "dial"
        val value = input.params["value"].orEmpty()
        val intent = when (action) {
            "camera" -> Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            "gallery" -> Intent(Intent.ACTION_VIEW).apply { type = "image/*" }
            "sms" -> Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(value)}")).apply {
                putExtra("sms_body", input.params["body"].orEmpty())
            }
            "alarm" -> Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_MESSAGE, value.ifBlank { "NOVA Reminder" })
            }
            "app" -> context.packageManager.getLaunchIntentForPackage(value)
                ?: return ToolOutput(
                    toolId = id,
                    success = false,
                    summaryFa = "برنامه موردنظر یافت نشد.",
                    summaryEn = "Target app not installed.",
                    errorCode = "APP_NOT_FOUND"
                )
            else -> Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(value)}"))
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return runCatching {
            context.startActivity(intent)
            ToolOutput(
                toolId = id,
                success = true,
                summaryFa = "اکشن امن ($action) برای تأیید نهایی در اندروید باز شد (بدون ارسال یا تماس خودکار).",
                summaryEn = "Safe intent ($action) launched for user completion (no auto-call/send).",
                data = mapOf("launched" to "true", "action" to action)
            )
        }.getOrElse {
            ToolOutput(
                toolId = id,
                success = false,
                summaryFa = "امکان اجرای این Intent روی دستگاه وجود ندارد.",
                summaryEn = "Could not launch requested intent on this device.",
                errorCode = "INTENT_FAILED"
            )
        }
    }
}
