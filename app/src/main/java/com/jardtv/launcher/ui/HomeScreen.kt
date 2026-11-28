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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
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
import com.jardtv.launcher.ui.components.FocusedAppHero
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
    isForeground: Boolean,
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
    var focusedFraction by remember { mutableStateOf(0.18f) }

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
                .padding(horizontal = 36.dp, vertical = 24.dp)
        ) {
            TopUtilityBar(
                theme = theme,
                networkStatus = snapshot.networkStatus,
                playStoreAvailable = snapshot.playStoreAvailable,
                onOpenPlayStore = onOpenPlayStore,
                onOpenSettings = onOpenSettings,
                onOpenThemeOptions = { showThemeOverlay = true }
            )

            Spacer(modifier = Modifier.height(14.dp))

            if (!showAllApps) {
                FocusedAppHero(
                    focusedApp = focusedApp ?: snapshot.dockApps.firstOrNull(),
                    theme = theme,
                    isPinned = focusedApp?.packageName in dockPackageSet
                )

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Your Apps",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color(0xFFCBD5E1)
                    )
                    Text(
                        text = "${snapshot.dockApps.size} in dock",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF64748B)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (snapshot.dockApps.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(128.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = "No apps pinned yet. Open All Apps below to pin your favorites.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF94A3B8)
                        )
                    }
                } else {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        itemsIndexed(
                            items = snapshot.dockApps,
                            key = { _, app -> app.packageName }
                        ) { index, app ->
                            AppCard(
                                app = app,
                                theme = theme,
                                iconCache = iconCache,
                                cardWidth = 156.dp,
                                cardHeight = 88.dp,
                                onClick = { onLaunchApp(app) },
                                onMenuAction = { actionTargetApp = app },
                                onFocused = {
                                    focusedApp = app
                                    val denom = (snapshot.dockApps.size - 1).coerceAtLeast(1)
                                    focusedFraction = 0.14f + (index.toFloat() / denom) * 0.72f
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

                Spacer(modifier = Modifier.weight(1f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    UtilityPill(
                        label = "All Apps (${snapshot.allApps.size})",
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
                        label = "Back to Dock",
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
                hiddenApps = snapshot.hiddenApps,
                deviceStats = snapshot.deviceStats,
                updateStatusText = updateStatusText,
                onSelectTheme = onSelectTheme,
                onSelectMotion = onSelectMotion,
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
    }
}
