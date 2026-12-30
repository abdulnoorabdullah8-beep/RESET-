package com.example.focus

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.telecom.TelecomManager
import com.example.data.model.InstalledAppInfo
import com.example.data.model.SafetyPackageFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Discovers user-launchable distracting applications using standard <queries> package
 * visibility (no QUERY_ALL_PACKAGES required). Always excludes system, Phone/Dialer,
 * Settings, Emergency, Launcher, and RESET itself.
 */
object DeepFocusAppCatalog {

    suspend fun loadLaunchableApps(context: Context): List<InstalledAppInfo> =
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val activities = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(launcherIntent, 0)
            }

            val extraProtected = buildDynamicProtectedPackages(context, pm)
            val seen = HashSet<String>()

            activities.mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (!seen.add(pkg)) return@mapNotNull null
                if (SafetyPackageFilter.isProtected(pkg, context.packageName, extraProtected)) {
                    return@mapNotNull null
                }
                val label = runCatching { info.loadLabel(pm).toString() }
                    .getOrDefault(pkg)
                    .trim()
                    .ifEmpty { pkg }
                val icon = runCatching { info.loadIcon(pm) }.getOrNull()
                InstalledAppInfo(
                    packageName = pkg,
                    label = label,
                    icon = icon,
                )
            }.sortedBy { it.label.lowercase() }
        }

    fun getDynamicProtectedPackages(context: Context): Set<String> =
        buildDynamicProtectedPackages(context, context.packageManager)

    fun resolveAppLabel(context: Context, packageName: String): String =
        runCatching {
            val pm = context.packageManager
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            pm.getApplicationLabel(appInfo).toString().trim().ifEmpty { packageName }
        }.getOrDefault(packageName)

    private fun buildDynamicProtectedPackages(context: Context, pm: PackageManager): Set<String> =
        buildSet {
            // Default Phone/Dialer app
            runCatching {
                context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage?.let {
                    if (it.isNotBlank()) add(it.lowercase())
                }
            }
            // Home/Launcher apps so user is never locked out of navigating Android
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val homeApps = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.queryIntentActivities(homeIntent, PackageManager.ResolveInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.queryIntentActivities(homeIntent, 0)
                }
            }.getOrDefault(emptyList())
            homeApps.forEach { info ->
                info.activityInfo?.packageName?.lowercase()?.let(::add)
            }
            // Dialer & Settings handlers
            listOf(
                Intent(Intent.ACTION_DIAL),
                Intent(android.provider.Settings.ACTION_SETTINGS),
            ).forEach { intent ->
                runCatching {
                    val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        pm.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(0L))
                    } else {
                        @Suppress("DEPRECATION")
                        pm.resolveActivity(intent, 0)
                    }
                    resolved?.activityInfo?.packageName?.lowercase()?.let(::add)
                }
            }
        }
}
