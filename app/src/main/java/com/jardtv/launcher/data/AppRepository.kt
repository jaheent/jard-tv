package com.jardtv.launcher.data

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class LauncherSnapshot(
    val dockApps: List<LaunchableApp>,
    val allApps: List<LaunchableApp>,
    val hiddenApps: List<LaunchableApp>,
    val playStoreAvailable: Boolean,
    val networkStatus: NetworkStatus,
    val deviceStats: DeviceStats
)

class AppRepository(
    private val context: Context,
    private val prefs: LauncherPrefs
) {
    private val pm: PackageManager = context.packageManager

    suspend fun loadSnapshot(): LauncherSnapshot = withContext(Dispatchers.IO) {
        val leanback = queryCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        val standard = queryCategory(Intent.CATEGORY_LAUNCHER)
        val installed = LauncherOrderLogic.deduplicateApps(
            leanbackApps = leanback,
            standardApps = standard,
            selfPackage = context.packageName
        )

        val hiddenSet = prefs.getHiddenPackages()
        val reconciled = LauncherOrderLogic.reconcileDockOrder(
            savedDock = prefs.getDockOrder(),
            installedApps = installed,
            hiddenPackages = hiddenSet,
            knownPackages = prefs.getKnownPackages(),
            initialized = prefs.isInitialized()
        )
        prefs.saveDockState(reconciled.dockOrder, reconciled.knownPackages)

        val byPkg = installed.associateBy { it.packageName }
        val dockApps = reconciled.dockOrder.mapNotNull { byPkg[it] }
        val visibleAll = installed.filterNot { it.packageName in hiddenSet }
        val hiddenList = installed.filter { it.packageName in hiddenSet }

        LauncherSnapshot(
            dockApps = dockApps,
            allApps = visibleAll,
            hiddenApps = hiddenList,
            playStoreAvailable = byPkg.containsKey(LauncherOrderLogic.PLAY_STORE_PACKAGE),
            networkStatus = readNetworkStatus(),
            deviceStats = readDeviceStats()
        )
    }

    private fun queryCategory(category: String): List<LaunchableApp> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(category)
        val resolved: List<ResolveInfo> = pm.queryIntentActivities(intent, 0)
        return resolved.mapNotNull { info ->
            val activityInfo = info.activityInfo ?: return@mapNotNull null
            val appInfo = activityInfo.applicationInfo
            val pkg = activityInfo.packageName
            val label = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { pkg }
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
            val hasBanner = activityInfo.banner != 0 || appInfo.banner != 0
            LaunchableApp(
                packageName = pkg,
                activityName = activityInfo.name,
                label = label,
                isSystemApp = isSystem,
                isPlayStore = pkg == LauncherOrderLogic.PLAY_STORE_PACKAGE,
                hasTvBanner = hasBanner
            )
        }
    }

    fun launchApp(app: LaunchableApp): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            component = ComponentName(app.packageName, app.activityName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrElse {
            val fallback = pm.getLeanbackLaunchIntentForPackage(app.packageName)
                ?: pm.getLaunchIntentForPackage(app.packageName)
                ?: return false
            fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching {
                context.startActivity(fallback)
                true
            }.getOrDefault(false)
        }
    }

    fun launchPlayStore(): Boolean {
        val intent = pm.getLeanbackLaunchIntentForPackage(LauncherOrderLogic.PLAY_STORE_PACKAGE)
            ?: pm.getLaunchIntentForPackage(LauncherOrderLogic.PLAY_STORE_PACKAGE)
            ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openTvSettings(): Boolean {
        val intent = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openAppInfo(packageName: String): Boolean {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openHomeSettings(): Boolean {
        val candidates = listOf(
            Intent(Settings.ACTION_HOME_SETTINGS),
            Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(intent) }.isSuccess) {
                return true
            }
        }
        return false
    }

    fun requestUninstallSelf(): Boolean {
        val intent = Intent(Intent.ACTION_DELETE).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    /**
     * Toggles Android Private DNS ad-blocking (requires WRITE_SECURE_SETTINGS via ADB).
     */
    fun applyAdBlockDns(enabled: Boolean): Boolean {
        return runCatching {
            val resolver = context.contentResolver
            if (enabled) {
                Settings.Global.putString(resolver, "private_dns_mode", "hostname")
                Settings.Global.putString(resolver, "private_dns_specifier", ADBLOCK_DNS_HOST)
            } else {
                Settings.Global.putString(resolver, "private_dns_mode", "opportunistic")
            }
            true
        }.getOrDefault(false)
    }

    fun openNetworkSettings(): Boolean {
        val intent = Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrElse { openTvSettings() }
    }

    companion object {
        const val ADBLOCK_DNS_HOST = "dns.adguard-dns.com"
    }

    fun getInstalledVersionName(): String {
        return runCatching {
            pm.getPackageInfo(context.packageName, 0).versionName?.trim().orEmpty()
        }.getOrDefault("").ifEmpty { UpdateConfig.CURRENT_VERSION }
    }

    fun readNetworkStatus(): NetworkStatus {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return NetworkStatus.OFFLINE
        val network = cm.activeNetwork ?: return NetworkStatus.OFFLINE
        val caps = cm.getNetworkCapabilities(network) ?: return NetworkStatus.CONNECTING
        val isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ->
                if (isValidated) NetworkStatus.ETHERNET else NetworkStatus.CONNECTING
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ->
                if (isValidated) NetworkStatus.WIFI else NetworkStatus.CONNECTING
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) -> NetworkStatus.CONNECTING
            else -> NetworkStatus.OFFLINE
        }
    }

    private fun readDeviceStats(): DeviceStats {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)

        val stat = StatFs(Environment.getDataDirectory().path)
        val freeBytes = stat.availableBytes
        val totalBytes = stat.totalBytes

        return DeviceStats(
            freeRamMb = memInfo.availMem / (1024L * 1024L),
            totalRamMb = memInfo.totalMem / (1024L * 1024L),
            freeStorageMb = freeBytes / (1024L * 1024L),
            totalStorageMb = totalBytes / (1024L * 1024L)
        )
    }
}
