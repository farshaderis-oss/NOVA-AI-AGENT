package com.example.novaaiagent.platform.notifications

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** On-device, opt-in notification capture policy. Empty allowlist denies all apps. */
object NotificationCapturePolicy {
    private const val PREFS_NAME = "nova_notification_capture"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_ALLOWED_PACKAGES = "allowed_packages"

    private fun preferences(context: android.content.Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)

    fun isEnabled(context: android.content.Context): Boolean =
        preferences(context).getBoolean(KEY_ENABLED, false)

    fun allowedPackages(context: android.content.Context): Set<String> =
        preferences(context).getStringSet(KEY_ALLOWED_PACKAGES, emptySet())?.toSet().orEmpty()

    fun hasListenerAccess(context: android.content.Context): Boolean {
        val expected = android.content.ComponentName(context, NovaNotificationListenerService::class.java)
        val enabled = android.provider.Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ).orEmpty()
        return enabled.split(':').any { android.content.ComponentName.unflattenFromString(it) == expected }
    }

    fun update(context: android.content.Context, enabled: Boolean, allowedPackages: Set<String>) {
        preferences(context).edit()
            .putBoolean(KEY_ENABLED, enabled)
            .putStringSet(KEY_ALLOWED_PACKAGES, allowedPackages.toSet())
            .apply()
    }
}

data class LocalNotificationSummary(
    val packageName: String,
    val title: String,
    val text: String,
    val postedAtMillis: Long
)

class NovaNotificationListenerService : NotificationListenerService() {

    override fun onListenerDisconnected() {
        clearBuffer()
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val item = sbn ?: return
        if (!NotificationCapturePolicy.isEnabled(this)) return
        val pkg = item.packageName.orEmpty()
        if (pkg in deniedPackages) return
        val allowed = NotificationCapturePolicy.allowedPackages(this)
        if (allowed.isEmpty() || pkg !in allowed) return

        val extras = item.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        // Drop sensitive OTP, verification, and banking alerts strictly on-device.
        val combinedLower = "$title $text".lowercase()
        if (sensitiveKeywords.any { combinedLower.contains(it) }) return

        val now = System.currentTimeMillis()
        val entry = LocalNotificationSummary(
            packageName = pkg,
            title = title.take(120),
            text = text.take(240),
            postedAtMillis = item.postTime
        )
        // Stored strictly in-memory on device; never transmitted automatically.
        _recentNotifications.update { current ->
            (listOf(entry) + current)
                .filter { now - it.postedAtMillis <= RETENTION_MS }
                .take(MAX_BUFFER_SIZE)
        }
    }

    companion object {
        private const val MAX_BUFFER_SIZE = 20
        private const val RETENTION_MS = 6L * 60L * 60L * 1000L // 6 hours

        @Volatile
        var deniedPackages: Set<String> = setOf(
            "com.android.mms",
            "com.google.android.apps.messaging",
            "com.android.phone"
        )

        private val sensitiveKeywords = listOf(
            "otp", "one-time", "verification code", "2fa", "cvv", "pin code",
            "password", "bank", "transaction", "withdraw", "debit", "credit card",
            "رمز", "یکبار مصرف", "کد تایید", "کد تأیید", "بانک", "واریز", "برداشت", "موجودی", "شماره کارت"
        )

        private val _recentNotifications = MutableStateFlow<List<LocalNotificationSummary>>(emptyList())
        val recentNotifications: StateFlow<List<LocalNotificationSummary>> = _recentNotifications.asStateFlow()

        fun clearBuffer() {
            _recentNotifications.value = emptyList()
        }
    }
}
