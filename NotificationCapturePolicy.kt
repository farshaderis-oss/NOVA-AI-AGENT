package com.example.novaaiagent.platform.notifications

import android.content.ComponentName
import android.content.Context
import android.provider.Settings

/** Explicit local-only notification capture consent and package allowlist. */
object NotificationCapturePolicy {
    private const val PREFS = "nova_notification_policy"
    private const val KEY_ENABLED = "capture_enabled"
    private const val KEY_ALLOWLIST = "allowed_packages"

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, false)
    fun allowedPackages(context: Context): Set<String> = prefs(context).getStringSet(KEY_ALLOWLIST, emptySet())
        ?.map { it.trim() }?.filter { it.isNotBlank() }?.toSet().orEmpty()

    fun update(context: Context, enabled: Boolean, packages: Set<String>) {
        val sanitized = packages.map { it.trim() }.filter { it.matches(Regex("[A-Za-z0-9_.]+")) }.toSet()
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).putStringSet(KEY_ALLOWLIST, sanitized).apply()
        // A policy change invalidates previously captured context under the old consent scope.
        NovaNotificationListenerService.clearBuffer()
    }

    fun hasListenerAccess(context: Context): Boolean {
        val raw = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
        val expected = ComponentName(context, NovaNotificationListenerService::class.java).flattenToString()
        return raw.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
