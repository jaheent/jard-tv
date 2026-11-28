package com.jardtv.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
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
    isForeground: Boolean,
    homeVisitTick: Int,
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

    val dockPackageSet = remember(snapshot.dockApps) {
        snapshot.dockApps.map { it.packageName }.toSet()
    }

    // Frame-driven Splash Reveal (~560ms) immune to TV animator_duration_scale = 0.0
    var entranceElapsedMs by remember { mutableFloatStateOf(560f) }
    LaunchedEffect(homeVisitTick) {
        if (homeVisitTick <= 0) return@LaunchedEffect
        entranceElapsedMs = 0f
        var startMs = 0L
        while (entranceElapsedMs < 560f) {
            withFrameMillis { now ->
                if (startMs == 0L) startMs = now
                entranceElapsedMs = (now - startMs).toFloat().coerceAtMost(560f)
            }
        }
    }

    val splashAlpha = when {
        entranceElapsedMs < 220f -> (entranceElapsedMs / 220f).coerceIn(0f, 1f)
        entranceElapsedMs < 380f -> 1f
        entranceElapsedMs < 480f -> (1f - (entranceElapsedMs - 380f) / 100f).coerceIn(0f, 1f)
        else -> 0f
    }
    val splashScale = 0.90f + 0.10f * (entranceElapsedMs / 260f).coerceIn(0f, 1f)
    val contentProgress = ((entranceElapsedMs - 340f) / 220f).coerceIn(0f, 1f)
    val contentAlpha = 1f - (1f - contentProgress) * (1f - contentProgress) * (1f - contentProgress)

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
                    alpha = contentAlpha
                    translationY = (1f - contentAlpha) * 18f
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

            Spacer(modifier = Modifier.height(18.dp))

            if (!showAllApps) {
                // Centered 2x3 Dock Grid matching sketch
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
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier.widthIn(max = 690.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            itemsIndexed(
                                items = snapshot.dockApps,
                                key = { _, app -> app.packageName }
                            ) { index, app ->
                                AppCard(
                                    app = app,
                                    theme = theme,
                                    iconCache = iconCache,
                                    cardWidth = 196.dp,
                                    cardHeight = 106.dp,
                                    onClick = { onLaunchApp(app) },
                                    onMenuAction = { actionTargetApp = app },
                                    onFocused = {
                                        focusedApp = app
                                        val col = index % 3
                                        focusedFraction = 0.22f + col * 0.28f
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

                // Bottom center: subtle hint + [Apps] pill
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
                    theme = theme,
                    downloadProgress = updateProgress,
                    onInstallNow = { onInstallUpdate(info) },
                    onLater = { onDismissUpdate(info) }
                )
            }
        }

        if (splashAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = splashAlpha
                        scaleX = splashScale
                        scaleY = splashScale
                    },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    JardEmblemIcon(accent = theme.accent, sizeDp = 58.dp)
                    Text(
                        text = "JardTV",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFF1F5F9)
                    )
                }
            }
        }
    }
}
