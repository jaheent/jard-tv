package com.jardtv.launcher

import android.content.BroadcastReceiver
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.jardtv.launcher.data.AmbientThemes
import com.jardtv.launcher.data.AppRepository
import com.jardtv.launcher.data.BackgroundMotion
import com.jardtv.launcher.data.DeviceStats
import com.jardtv.launcher.data.IconCache
import com.jardtv.launcher.data.LauncherPrefs
import com.jardtv.launcher.data.LauncherSnapshot
import com.jardtv.launcher.data.NetworkStatus
import com.jardtv.launcher.data.UpdateCheckResult
import com.jardtv.launcher.data.UpdateChecker
import com.jardtv.launcher.data.UpdateConfig
import com.jardtv.launcher.data.UpdateInfo
import com.jardtv.launcher.ui.HomeScreen
import com.jardtv.launcher.ui.theme.JardTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var prefs: LauncherPrefs
    private lateinit var repository: AppRepository
    private lateinit var iconCache: IconCache
    private lateinit var updateChecker: UpdateChecker

    private var snapshot by mutableStateOf(
        LauncherSnapshot(
            dockApps = emptyList(),
            allApps = emptyList(),
            hiddenApps = emptyList(),
            playStoreAvailable = false,
            networkStatus = NetworkStatus.OFFLINE,
            deviceStats = DeviceStats(0, 0, 0, 0)
        )
    )
    private var activeTheme by mutableStateOf(AmbientThemes.Obsidian)
    private var activeMotion by mutableStateOf(BackgroundMotion.GLOW_DRIFT)
    private var adBlockEnabled by mutableStateOf(true)
    private var installedVersion by mutableStateOf(UpdateConfig.CURRENT_VERSION)
    private var isForeground by mutableStateOf(true)
    private var homeVisitTick by mutableIntStateOf(0)
    private var isColdBoot by mutableStateOf(true)
    private var pendingUpdate by mutableStateOf<UpdateInfo?>(null)
    private var updateProgress by mutableStateOf<Int?>(null)
    private var updateStatusText by mutableStateOf(
        if (UpdateConfig.isConfigured()) "Ready" else "Set GitHub repo first"
    )

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = updateNetworkStatus()
        override fun onLost(network: Network) = updateNetworkStatus()
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = updateNetworkStatus()
    }

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val pkg = intent?.data?.schemeSpecificPart
            if (!pkg.isNullOrEmpty()) {
                iconCache.evict(pkg)
            }
            refreshApps()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        prefs = LauncherPrefs(this)
        repository = AppRepository(this, prefs)
        iconCache = IconCache(this)
        installedVersion = repository.getInstalledVersionName()
        updateChecker = UpdateChecker(this, prefs, currentVersion = installedVersion)
        updateChecker.cleanupOldApks()

        activeTheme = AmbientThemes.byId(prefs.getThemeId())
        activeMotion = BackgroundMotion.byId(prefs.getBackgroundMotionId())
        adBlockEnabled = prefs.isAdBlockEnabled()
        repository.applyAdBlockDns(adBlockEnabled)

        setContent {
            JardTheme(ambientTheme = activeTheme) {
                HomeScreen(
                    snapshot = snapshot,
                    theme = activeTheme,
                    backgroundMotion = activeMotion,
                    adBlockEnabled = adBlockEnabled,
                    installedVersion = installedVersion,
                    isForeground = isForeground,
                    homeVisitTick = homeVisitTick,
                    isColdBoot = isColdBoot,
                    iconCache = iconCache,
                    pendingUpdate = pendingUpdate,
                    updateProgress = updateProgress,
                    updateStatusText = updateStatusText,
                    onLaunchApp = { app ->
                        if (!repository.launchApp(app)) {
                            showToast("Unable to open ${app.label}")
                        }
                    },
                    onOpenPlayStore = {
                        if (!repository.launchPlayStore()) {
                            showToast("Play Store is not installed or disabled")
                        }
                    },
                    onOpenSettings = {
                        if (!repository.openTvSettings()) {
                            showToast("Unable to open TV Settings")
                        }
                    },
                    onOpenAppInfo = { pkg ->
                        if (!repository.openAppInfo(pkg)) {
                            showToast("Unable to open App Info")
                        }
                    },
                    onPinToggle = { app, pin ->
                        if (pin) prefs.pinToDock(app.packageName) else prefs.unpinFromDock(app.packageName)
                        refreshApps()
                    },
                    onMoveDockApp = { pkg, delta ->
                        prefs.moveDockApp(pkg, delta)
                        refreshApps()
                    },
                    onHideApp = { pkg ->
                        prefs.setPackageHidden(pkg, true)
                        refreshApps()
                    },
                    onUnhideApp = { pkg ->
                        prefs.setPackageHidden(pkg, false)
                        refreshApps()
                    },
                    onSelectTheme = { chosen ->
                        activeTheme = chosen
                        prefs.setThemeId(chosen.id)
                    },
                    onSelectMotion = { chosen ->
                        activeMotion = chosen
                        prefs.setBackgroundMotionId(chosen.id)
                    },
                    onToggleAdBlock = { enabled ->
                        adBlockEnabled = enabled
                        prefs.setAdBlockEnabled(enabled)
                        if (repository.applyAdBlockDns(enabled)) {
                            showToast(if (enabled) "AdBlock DNS enabled" else "AdBlock DNS disabled")
                        } else {
                            showToast("Set Private DNS to ${AppRepository.ADBLOCK_DNS_HOST} in Network Settings")
                            repository.openNetworkSettings()
                        }
                    },
                    onCheckUpdates = { runUpdateCheck(manual = true) },
                    onInstallUpdate = { info -> startUpdateInstall(info) },
                    onDismissUpdate = { info ->
                        prefs.setDismissedVersion(info.version)
                        pendingUpdate = null
                    },
                    onOpenHomeSettings = {
                        if (!repository.openHomeSettings()) {
                            showToast("Unable to open Default Home Settings")
                        }
                    },
                    onUninstallSelf = {
                        if (!repository.requestUninstallSelf()) {
                            showToast("Unable to launch uninstaller")
                        }
                    }
                )
            }
        }

        if (updateChecker.shouldAutoCheck()) {
            runUpdateCheck(manual = false)
        }
    }

    override fun onStart() {
        super.onStart()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        registerReceiver(packageReceiver, filter)
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        runCatching { cm?.registerDefaultNetworkCallback(networkCallback) }
        refreshApps()
    }

    override fun onResume() {
        super.onResume()
        isForeground = true
        isColdBoot = (homeVisitTick == 0)
        homeVisitTick++
    }

    override fun onPause() {
        super.onPause()
        isForeground = false
    }

    override fun onStop() {
        super.onStop()
        runCatching { unregisterReceiver(packageReceiver) }
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        runCatching { cm?.unregisterNetworkCallback(networkCallback) }
    }

    private fun updateNetworkStatus() {
        runOnUiThread {
            snapshot = snapshot.copy(networkStatus = repository.readNetworkStatus())
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            iconCache.trim()
        }
    }

    private fun refreshApps() {
        lifecycleScope.launch {
            snapshot = repository.loadSnapshot()
        }
    }

    private fun runUpdateCheck(manual: Boolean) {
        lifecycleScope.launch {
            if (manual) updateStatusText = "Checking…"
            when (val result = updateChecker.checkForUpdate(respectDismissed = !manual)) {
                UpdateCheckResult.NotConfigured -> {
                    updateStatusText = "Set GITHUB_REPO in UpdateConfig"
                    if (manual) showToast("Set UpdateConfig.GITHUB_REPO after publishing to GitHub")
                }

                UpdateCheckResult.UpToDate -> {
                    updateStatusText = "Up to date"
                    if (manual) showToast("JardTV is up to date")
                }

                is UpdateCheckResult.Available -> {
                    updateStatusText = "v${result.info.version} available"
                    pendingUpdate = result.info
                }

                is UpdateCheckResult.Error -> {
                    updateStatusText = "Check failed"
                    if (manual) showToast("Update check failed: ${result.message}")
                }
            }
        }
    }

    private fun startUpdateInstall(info: UpdateInfo) {
        if (updateProgress != null) return
        lifecycleScope.launch {
            updateProgress = 0
            val apk = updateChecker.downloadApk(info) { pct ->
                updateProgress = pct
            }
            updateProgress = null
            if (apk == null) {
                showToast("Download failed")
                return@launch
            }
            pendingUpdate = null
            if (!updateChecker.triggerInstall(apk)) {
                showToast("Enable 'Install unknown apps' for JardTV, then retry")
            }
        }
    }

    private fun showToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}
