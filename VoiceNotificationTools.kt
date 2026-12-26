package com.example.novaaiagent.platform.tools

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import com.example.novaaiagent.agent.ToolContract
import com.example.novaaiagent.agent.ToolInput
import com.example.novaaiagent.agent.ToolOutput
import com.example.novaaiagent.domain.model.RiskLevel
import com.example.novaaiagent.domain.model.ToolCategory

class NotificationRoleStatusTool(private val context: Context) : ToolContract {
    override val id = "platform_role_notif_status"
    override val name = "Notification & Assistant Role Check"
    override val description = "Inspect NotificationListener and ROLE_ASSISTANT status honestly"
    override val category = ToolCategory.NOTIFICATION
    override val inputSchema = mapOf("openSettings" to "true|false")
    override val outputSchema = mapOf("notificationListener" to "Boolean", "assistantRole" to "Boolean")
    override val requiredPermissions = emptyList<String>()
    override val riskLevel = RiskLevel.LOW
    override val timeoutMs = 4000L
    override val supportsCancel = true

    override suspend fun execute(input: ToolInput): ToolOutput {
        val enabledListeners = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ).orEmpty()
        val hasNotifListener = enabledListeners.contains(context.packageName)

        val isAssistantRoleHeld = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(Context.ROLE_SERVICE) as? RoleManager
            rm?.isRoleHeld(RoleManager.ROLE_ASSISTANT) == true
        } else false

        if (input.params["openSettings"] == "true") {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }

        return ToolOutput(
            toolId = id,
            success = true,
            summaryFa = "وضعیت دسترسی اعلان: ${if (hasNotifListener) "فعال" else "غیرفعال"} • نقش دستیار پیش‌فرض: ${if (isAssistantRoleHeld) "فعال" else "غیرفعال (تأیید دستی لازم)"}",
            summaryEn = "NotificationListener: $hasNotifListener • ROLE_ASSISTANT: $isAssistantRoleHeld",
            data = mapOf(
                "notificationListener" to hasNotifListener.toString(),
                "assistantRole" to isAssistantRoleHeld.toString()
            )
        )
    }
}
