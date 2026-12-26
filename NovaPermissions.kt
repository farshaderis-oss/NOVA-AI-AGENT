package com.example.novaaiagent.platform

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat

data class PermissionStatus(
    val permission: String,
    val labelFa: String,
    val labelEn: String,
    val isGranted: Boolean
)

object NovaPermissions {
    fun isGranted(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            permission
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun getAllStatuses(context: Context): List<PermissionStatus> {
        val list = mutableListOf(
            PermissionStatus(
                permission = Manifest.permission.RECORD_AUDIO,
                labelFa = "میکروفون (RECORD_AUDIO)",
                labelEn = "Microphone (RECORD_AUDIO)",
                isGranted = isGranted(context, Manifest.permission.RECORD_AUDIO)
            ),
            PermissionStatus(
                permission = Manifest.permission.CAMERA,
                labelFa = "دوربین (CAMERA)",
                labelEn = "Camera (CAMERA)",
                isGranted = isGranted(context, Manifest.permission.CAMERA)
            )
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            list.add(
                PermissionStatus(
                    permission = Manifest.permission.POST_NOTIFICATIONS,
                    labelFa = "اعلان‌ها (POST_NOTIFICATIONS)",
                    labelEn = "Notifications (POST_NOTIFICATIONS)",
                    isGranted = isGranted(context, Manifest.permission.POST_NOTIFICATIONS)
                )
            )
        }
        return list
    }

    fun openAppSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun getDeviceDiagnostics(): Map<String, String> {
        return linkedMapOf(
            "Manufacturer" to Build.MANUFACTURER,
            "Model" to Build.MODEL,
            "Android Version" to Build.VERSION.RELEASE,
            "API Level" to Build.VERSION.SDK_INT.toString(),
            "Supported ABIs" to Build.SUPPORTED_ABIS.joinToString(", ")
        )
    }
}
