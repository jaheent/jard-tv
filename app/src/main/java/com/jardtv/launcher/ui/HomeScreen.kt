package com.jardtv.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.jardtv.launcher.data.AmbientTheme
import com.jardtv.launcher.data.BackgroundMotion
import com.jardtv.launcher.data.IconCache
import com.jardtv.launcher.data.LaunchableApp
import com.jardtv.launcher.data.LauncherSnapshot
import com.jardtv.launcher.data.UpdateInfo
import com.jardtv.launcher.ui.components.AppActionOverlay
import com.jardtv.launcher.ui.components.AppCard
import com.jardtv.launcher.ui.components.JardEmblemIcon
import com.jardtv.launcher.ui.components.LauncherSettingsOverlay
import com.jardtv.launcher.ui.components.RestoreUninstallOverlay
import com.jardtv.launcher.ui.components.TopUtilityBar
import com.jardtv.launcher.ui.components.UpdateAvailableOverlay
import com.jardtv.launcher.ui.components.UtilityPill
import com.jardtv.launcher.ui.theme.AmbientBackdrop

@Composable
fun HomeScreen(
    snapshot: LauncherSnapshot,
    theme: AmbientTheme,
    backgroundMotion: BackgroundMotion,
    adBlockEnabled: Boolean,
    installedVersion: String,
    isForeground: Boolean,
    homeVisitTick: Int,
    isColdBoot: Boolean,
    iconCache: IconCache,
    pendingUpdate: UpdateInfo?,
    updateProgress: Int?,
    updateStatusText: String,
    onLaunchApp: (LaunchableApp) -> Unit,
    onOpenPlayStore: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAppInfo: (String) -> Unit,
    onPinToggle: (LaunchableApp, Boolean) -> Unit,
    onMoveDockApp: (String, Int) -> Unit,
    onHideApp: (String) -> Unit,
    onUnhideApp: (String) -> Unit,
    onSelectTheme: (AmbientTheme) -> Unit,
    onSelectMotion: (BackgroundMotion) -> Unit,
    onToggleAdBlock: (Boolean) -> Unit,
    onCheckUpdates: () -> Unit,
    onInstallUpdate: (UpdateInfo) -> Unit,
    onDismissUpdate: (UpdateInfo) -> Unit,
    onOpenHomeSettings: () -> Unit,
    onUninstallSelf: () -> Unit
) {
    var showAllApps by remember { mutableStateOf(false) }
    var showThemeOverlay by remember { mutableStateOf(false) }
    var showRestoreOverlay by remember { mutableStateOf(false) }
    var actionTargetApp by remember { mutableStateOf<LaunchableApp?>(null) }
    var focusedApp by remember { mutableStateOf<LaunchableApp?>(snapshot.dockApps.firstOrNull()) }
    var focusedFraction by remember { mutableFloatStateOf(0.25f) }

    val firstDockFocus = remember { FocusRequester() }
    val firstGridFocus = remember { FocusRequester() }

    LaunchedEffect(snapshot.dockApps.size, showAllApps) {
        if (!showAllApps && actionTargetApp == null && !showThemeOverlay && !showRestoreOverlay && pendingUpdate == null) {
            if (focusedApp == null || snapshot.dockApps.none { it.packageName == focusedApp?.packageName }) {
                focusedApp = snapshot.dockApps.firstOrNull()
            }
            if (snapshot.dockApps.isNotEmpty()) {
                runCatching { firstDockFocus.requestFocus() }
            }
        } else if (showAllApps && snapshot.allApps.isNotEmpty()) {
            runCatching { firstGridFocus.requestFocus() }
        }
    }

    BackHandler(enabled = showAllApps && actionTargetApp == null && !showThemeOverlay && !showRestoreOverlay && pendingUpdate == null) {
        showAllApps = false
    }

    // Separate frame-driven transitions (immune to TV animator_duration_scale = 0.0):
    // Cold boot: 1.6s Emblem + Hero showcase -> Home lands in
    // App -> Home: 420ms App falls in (receding scrim) while Home lands in
    val totalDurationMs = if (isColdBoot) 1600f else 420f
    var entranceElapsedMs by remember { mutableFloatStateOf(totalDurationMs) }

    LaunchedEffect(homeVisitTick, isColdBoot) {
        if (homeVisitTick <= 0) return@LaunchedEffect
        val duration = if (isColdBoot) 1600f else 420f
        entranceElapsedMs = 0f
        var startMs = 0L
        while (entranceElapsedMs < duration) {
            withFrameMillis { now ->
                if (startMs == 0L) startMs = now
                entranceElapsedMs = (now - startMs).toFloat().coerceAtMost(duration)
            }
        }
    }

    fun easeOutCubic(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        val inv = 1f - c
        return 1f - inv * inv * inv
    }

    val bootAlpha = if (isColdBoot) {
        val inP = easeOutCubic(entranceElapsedMs / 420f)
        val outP = if (entranceElapsedMs > 1200f) (1f - (entranceElapsedMs - 1200f) / 400f).coerceIn(0f, 1f) else 1f
        minOf(inP, outP)
    } else 0f
    val bootScale = 0.90f + 0.10f * easeOutCubic(entranceElapsedMs / 420f)

    val returnProgress = if (!isColdBoot) easeOutCubic(entranceElapsedMs / 420f) else 1f
    val appFallAlpha = if (!isColdBoot && entranceElapsedMs < 420f) (1f - returnProgress) * 0.55f else 0f
    val appFallScale = 1.02f - 0.22f * returnProgress
    val appFallOffsetY = 18f * returnProgress

    val homeAlpha = if (isColdBoot) {
        if (entranceElapsedMs > 1250f) easeOutCubic((entranceElapsedMs - 1250f) / 350f) else 0f
    } else {
        returnProgress
    }
    val homeScale = if (isColdBoot) {
        1.04f - 0.04f * homeAlpha
    } else {
        1.08f - 0.08f * returnProgress
    }
    val homeOffsetY = if (isColdBoot) 0f else -12f * (1f - returnProgress)

    Box(modifier = Modifier.fillMaxSize()) {
        AmbientBackdrop(
            theme = theme,
            motion = backgroundMotion,
            focusedFraction = focusedFraction,
            isRunning = isForeground
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = homeAlpha
                    scaleX = homeScale
                    scaleY = homeScale
                    translationY = homeOffsetY
                }
                .padding(horizontal = 36.dp, vertical = 22.dp)
        ) {
            TopUtilityBar(
                theme = theme,
                networkStatus = snapshot.networkStatus,
                playStoreAvailable = snapshot.playStoreAvailable,
                onOpenPlayStore = onOpenPlayStore,
                onOpenSettings = onOpenSettings,
                onOpenLauncherSettings = { showThemeOverlay = true }
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (!showAllApps) {
                // Nx2 Horizontal Scrolling Dock
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    if (snapshot.dockApps.isEmpty()) {
                        Text(
                            text = "No apps pinned yet. Open Apps below to pin your favorites.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF94A3B8)
                        )
                    } else {
                        LazyHorizontalGrid(
                            rows = GridCells.Fixed(2),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(294.dp),
                            contentPadding = PaddingValues(horizontal = 42.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            itemsIndexed(
                                items = snapshot.dockApps,
                                key = { _, app -> app.packageName }
                            ) { index, app ->
                                AppCard(
                                    app = app,
                                    theme = theme,
                                    iconCache = iconCache,
                                    cardWidth = 220.dp,
                                    cardHeight = 104.dp,
                                    onClick = { onLaunchApp(app) },
                                    onMenuAction = { actionTargetApp = app },
                                    onFocused = {
                                        focusedApp = app
                                        val col = index / 2
                                        focusedFraction = (0.20f + (col % 3) * 0.30f).coerceIn(0.15f, 0.85f)
                                    },
                                    modifier = if (index == 0) {
                                        Modifier.focusRequester(firstDockFocus)
                                    } else {
                                        Modifier
                                    }
                                )
                            }
                        }
                    }
                }

                // Bottom center: [Apps] pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    UtilityPill(
                        label = "Apps (${snapshot.allApps.size})",
                        theme = theme,
                        onClick = { showAllApps = true }
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "All Installed Apps",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color(0xFFF8FAFC)
                        )
                        Text(
                            text = "Hold OK or press Menu on any app to Pin, Reorder, or Hide",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFF94A3B8)
                        )
                    }
                    UtilityPill(
                        label = "Back",
                        theme = theme,
                        onClick = { showAllApps = false }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                LazyVerticalGrid(
                    columns = GridCells.Fixed(5),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(
                        items = snapshot.allApps,
                        key = { _, app -> "grid_${app.packageName}" }
                    ) { index, app ->
                        AppCard(
                            app = app,
                            theme = theme,
                            iconCache = iconCache,
                            cardWidth = 154.dp,
                            cardHeight = 78.dp,
                            onClick = { onLaunchApp(app) },
                            onMenuAction = { actionTargetApp = app },
                            onFocused = { focusedApp = app },
                            modifier = if (index == 0) {
                                Modifier.focusRequester(firstGridFocus)
                            } else {
                                Modifier
                            }
                        )
                    }
                }
            }
        }

        // Receding "app falls in" layer on App -> Home return
        if (appFallAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 72.dp, vertical = 48.dp)
                    .graphicsLayer {
                        alpha = appFallAlpha
                        scaleX = appFallScale
                        scaleY = appFallScale
                        translationY = appFallOffsetY
                    }
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF0E1624))
            )
        }

        // 1.6s Cold Boot Emblem + Hero Showcase
        if (bootAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(theme.bgBottom.copy(alpha = bootAlpha))
                    .graphicsLayer {
                        alpha = bootAlpha
                        scaleX = bootScale
                        scaleY = bootScale
                    },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    JardEmblemIcon(accent = theme.accent, sizeDp = 68.dp)
                    Text(
                        text = "JardTV",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFF8FAFC)
                    )
                    Text(
                        text = "Clean TV  •  Zero Ads",
                        style = MaterialTheme.typography.labelMedium,
                        color = theme.accent
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = actionTargetApp != null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val target = actionTargetApp
            if (target != null) {
                val dockIdx = snapshot.dockApps.indexOfFirst { it.packageName == target.packageName }
                val isInDock = dockIdx >= 0
                AppActionOverlay(
                    app = target,
                    isInDock = isInDock,
                    dockIndex = dockIdx,
                    dockSize = snapshot.dockApps.size,
                    theme = theme,
                    onOpen = {
                        actionTargetApp = null
                        onLaunchApp(target)
                    },
                    onTogglePin = {
                        actionTargetApp = null
                        onPinToggle(target, !isInDock)
                    },
                    onMoveLeft = {
                        actionTargetApp = null
                        onMoveDockApp(target.packageName, -1)
                    },
                    onMoveRight = {
                        actionTargetApp = null
                        onMoveDockApp(target.packageName, +1)
                    },
                    onHide = {
                        actionTargetApp = null
                        onHideApp(target.packageName)
                    },
                    onAppInfo = {
                        actionTargetApp = null
                        onOpenAppInfo(target.packageName)
                    },
                    onDismiss = { actionTargetApp = null }
                )
            }
        }

        AnimatedVisibility(
            visible = showThemeOverlay,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            LauncherSettingsOverlay(
                currentTheme = theme,
                currentMotion = backgroundMotion,
                adBlockEnabled = adBlockEnabled,
                installedVersion = installedVersion,
                hiddenApps = snapshot.hiddenApps,
                deviceStats = snapshot.deviceStats,
                updateStatusText = updateStatusText,
                onSelectTheme = onSelectTheme,
                onSelectMotion = onSelectMotion,
                onToggleAdBlock = onToggleAdBlock,
                onCheckUpdates = onCheckUpdates,
                onUnhideApp = onUnhideApp,
                onOpenRestoreOptions = {
                    showThemeOverlay = false
                    showRestoreOverlay = true
                },
                onDismiss = { showThemeOverlay = false }
            )
        }

        AnimatedVisibility(
            visible = showRestoreOverlay,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            RestoreUninstallOverlay(
                theme = theme,
                onOpenHomeSettings = onOpenHomeSettings,
                onUninstallSelf = {
                    showRestoreOverlay = false
                    onUninstallSelf()
                },
                onDismiss = { showRestoreOverlay = false }
            )
        }

        AnimatedVisibility(
            visible = pendingUpdate != null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val info = pendingUpdate
            if (info != null) {
                UpdateAvailableOverlay(
                    info = info,
                    installedVersion = installedVersion,
                    theme = theme,
                    downloadProgress = updateProgress,
                    onInstallNow = { onInstallUpdate(info) },
                    onLater = { onDismissUpdate(info) }
                )
            }
        }
    }
}
