package com.example.focus

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.content.ContextCompat

data class DeepFocusPermissionStatus(
    val usageAccessGranted: Boolean = false,
    val dndAccessGranted: Boolean = false,
    val notificationsGranted: Boolean = true,
    val accessibilityServiceEnabled: Boolean = false,
    val accessibilityDisclosureAccepted: Boolean = false,
    val exactAlarmsGranted: Boolean = true,
) {
    val canDetectBlockedApps: Boolean
        get() = usageAccessGranted || (accessibilityServiceEnabled && accessibilityDisclosureAccepted)

    val blockingEngineLabel: String
        get() = when {
            accessibilityServiceEnabled && accessibilityDisclosureAccepted -> "Accessibility + Usage Access (strongest)"
            usageAccessGranted -> "Usage Access (standard)"
            else -> "Not enabled — blocking paused"
        }
}

object DeepFocusPermissions {

    fun check(context: Context, store: DeepFocusStore): DeepFocusPermissionStatus {
        val usageGranted = hasUsageStatsPermission(context)
        val nm = context.getSystemService(NotificationManager::class.java)
        val dndGranted = nm?.isNotificationPolicyAccessGranted == true
        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val accessibilityEnabled = isAccessibilityServiceEnabled(context)
        val exactAlarms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true
        } else {
            true
        }
        return DeepFocusPermissionStatus(
            usageAccessGranted = usageGranted,
            dndAccessGranted = dndGranted,
            notificationsGranted = notifGranted,
            accessibilityServiceEnabled = accessibilityEnabled,
            accessibilityDisclosureAccepted = store.hasAcceptedAccessibilityDisclosure(),
            exactAlarmsGranted = exactAlarms,
        )
    }

    fun hasUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val am = context.getSystemService(AccessibilityManager::class.java) ?: return false
        val expected = ComponentName(context, FocusAccessibilityService::class.java)
        val enabledServices = runCatching {
            am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        }.getOrDefault(emptyList())
        return enabledServices.any { info ->
            val si = info.resolveInfo?.serviceInfo ?: return@any false
            si.packageName == expected.packageName && si.name == expected.className
        }
    }

    fun usageAccessSettingsIntent(): Intent =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun dndPolicySettingsIntent(): Intent =
        Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun accessibilitySettingsIntent(): Intent =
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun exactAlarmSettingsIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

    fun appSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun dialIntent(number: String? = null): Intent {
        val clean = number?.trim().orEmpty()
        return Intent(Intent.ACTION_DIAL).apply {
            if (clean.isNotEmpty()) {
                data = Uri.parse("tel:$clean")
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun emergencyDialIntent(): Intent =
        Intent(Intent.ACTION_DIAL).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun safeStartActivity(context: Context, intent: Intent): Boolean =
        runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
}
