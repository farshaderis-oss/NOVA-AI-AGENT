package com.example.novaaiagent.platform.notifications

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class LocalNotificationSummary(
    val packageName: String,
    val title: String,
    val text: String,
    val postedAtMillis: Long
)

class NovaNotificationListenerService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val item = sbn ?: return
        val extras = item.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return
        val entry = LocalNotificationSummary(
            packageName = item.packageName,
            title = title.take(120),
            text = text.take(240),
            postedAtMillis = item.postTime
        )
        // Stored strictly in-memory on device; never transmitted without explicit user action.
        _recentNotifications.update { (listOf(entry) + it).take(MAX_BUFFER_SIZE) }
    }

    companion object {
        private const val MAX_BUFFER_SIZE = 20
        private val _recentNotifications = MutableStateFlow<List<LocalNotificationSummary>>(emptyList())
        val recentNotifications: StateFlow<List<LocalNotificationSummary>> = _recentNotifications.asStateFlow()

        fun clearBuffer() {
            _recentNotifications.value = emptyList()
        }
    }
}
