package com.jardtv.launcher.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.jardtv.launcher.data.AmbientTheme
import com.jardtv.launcher.data.AmbientThemes
import com.jardtv.launcher.data.BackgroundMotion
import com.jardtv.launcher.data.DeviceStats
import com.jardtv.launcher.data.LaunchableApp
import com.jardtv.launcher.data.UpdateConfig
import com.jardtv.launcher.data.UpdateInfo

@Composable
fun AppActionOverlay(
    app: LaunchableApp,
    isInDock: Boolean,
    dockIndex: Int,
    dockSize: Int,
    theme: AmbientTheme,
    onOpen: () -> Unit,
    onTogglePin: () -> Unit,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
    onHide: () -> Unit,
    onAppInfo: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    val firstButtonFocus = remember { FocusRequester() }
    LaunchedEffect(app.packageName) {
        firstButtonFocus.requestFocus()
    }

    ModalScrim(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .width(380.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF101620))
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = app.label,
                style = MaterialTheme.typography.titleLarge,
                color = Color(0xFFF8FAFC),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = app.packageName,
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFF64748B),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))

            OverlayActionRow(
                label = "Open App",
                theme = theme,
                onClick = onOpen,
                modifier = Modifier.focusRequester(firstButtonFocus)
            )
            OverlayActionRow(
                label = if (isInDock) "Remove from Dock" else "Pin to Dock",
                theme = theme,
                onClick = onTogglePin
            )
            if (isInDock && dockIndex > 0) {
                OverlayActionRow(
                    label = "Move Left in Dock",
                    theme = theme,
                    onClick = onMoveLeft
                )
            }
            if (isInDock && dockIndex in 0 until dockSize - 1) {
                OverlayActionRow(
                    label = "Move Right in Dock",
                    theme = theme,
                    onClick = onMoveRight
                )
            }
            OverlayActionRow(
                label = "Hide from Launcher",
                theme = theme,
                onClick = onHide
            )
            OverlayActionRow(
                label = "App Info / Uninstall",
                theme = theme,
                onClick = onAppInfo
            )
        }
    }
}

@Composable
fun LauncherSettingsOverlay(
    currentTheme: AmbientTheme,
    currentMotion: BackgroundMotion,
    adBlockEnabled: Boolean,
    installedVersion: String,
    hiddenApps: List<LaunchableApp>,
    deviceStats: DeviceStats,
    updateStatusText: String,
    onSelectTheme: (AmbientTheme) -> Unit,
    onSelectMotion: (BackgroundMotion) -> Unit,
    onToggleAdBlock: (Boolean) -> Unit,
    onCheckUpdates: () -> Unit,
    onUnhideApp: (String) -> Unit,
    onOpenRestoreOptions: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        firstFocus.requestFocus()
    }

    ModalScrim(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .width(480.dp)
                .heightIn(max = 470.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF101620))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "JardTV Appearance & Updates",
                style = MaterialTheme.typography.titleLarge,
                color = Color(0xFFF8FAFC)
            )
            Text(
                text = "RAM free: ${deviceStats.freeRamMb} / ${deviceStats.totalRamMb} MiB   •   " +
                    "Storage free: ${deviceStats.freeStorageMb} / ${deviceStats.totalStorageMb} MiB",
                style = MaterialTheme.typography.labelMedium,
                color = currentTheme.accent
            )

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f, fill = false)
            ) {
                item {
                    Text(
                        text = "Ambient Theme",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color(0xFFCBD5E1)
                    )
                }
                items(AmbientThemes.all, key = { it.id }) { preset ->
                    val isSelected = preset.id == currentTheme.id
                    SelectionRow(
                        label = preset.name,
                        selected = isSelected,
                        accent = currentTheme.accent,
                        swatchColor = preset.accent,
                        onClick = { onSelectTheme(preset) },
                        modifier = if (preset == AmbientThemes.all.first()) {
                            Modifier.focusRequester(firstFocus)
                        } else {
                            Modifier
                        }
                    )
                }

                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Background Animation",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color(0xFFCBD5E1)
                    )
                }
                items(BackgroundMotion.entries, key = { "motion_${it.id}" }) { mode ->
                    SelectionRow(
                        label = mode.label,
                        selected = mode == currentMotion,
                        accent = currentTheme.accent,
                        swatchColor = null,
                        onClick = { onSelectMotion(mode) }
                    )
                }

                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "AdBlock (Private DNS • uBlock-style)",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color(0xFFCBD5E1)
                    )
                }
                item {
                    SelectionRow(
                        label = if (adBlockEnabled) "System AdBlock DNS: On (dns.adguard-dns.com)" else "System AdBlock DNS: Off",
                        selected = adBlockEnabled,
                        accent = currentTheme.accent,
                        swatchColor = if (adBlockEnabled) Color(0xFF34D399) else Color(0xFF64748B),
                        onClick = { onToggleAdBlock(!adBlockEnabled) }
                    )
                }

                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Launcher Updates (v$installedVersion)",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color(0xFFCBD5E1)
                    )
                }
                item {
                    OverlayActionRow(
                        label = "Check for Updates  •  $updateStatusText",
                        theme = currentTheme,
                        onClick = onCheckUpdates
                    )
                }

                if (hiddenApps.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Hidden Apps (Select to Unhide)",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color(0xFFCBD5E1)
                        )
                    }
                    items(hiddenApps, key = { "hidden_${it.packageName}" }) { app ->
                        OverlayActionRow(
                            label = "Unhide ${app.label}",
                            theme = currentTheme,
                            onClick = { onUnhideApp(app.packageName) }
                        )
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Revert & Uninstall",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color(0xFFCBD5E1)
                    )
                }
                item {
                    OverlayActionRow(
                        label = "Restore TV & Uninstall JardTV",
                        theme = currentTheme,
                        onClick = onOpenRestoreOptions
                    )
                }
            }

            OverlayActionRow(
                label = "Close",
                theme = currentTheme,
                onClick = onDismiss
            )
        }
    }
}

@Composable
fun RestoreUninstallOverlay(
    theme: AmbientTheme,
    onOpenHomeSettings: () -> Unit,
    onUninstallSelf: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        firstFocus.requestFocus()
    }

    ModalScrim(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .width(470.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF101620))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Restore TV & Uninstall JardTV",
                style = MaterialTheme.typography.titleLarge,
                color = Color(0xFFF8FAFC)
            )
            Text(
                text = "1. Switch Default Home back to your stock launcher.\n" +
                    "2. Uninstall JardTV.\n" +
                    "3. If bloat was disabled via ADB, run from phone/PC to re-enable:\n" +
                    "   ./scripts/jard-tv.sh restore --restore-google-home --uninstall-jardtv",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFCBD5E1)
            )
            Spacer(modifier = Modifier.height(4.dp))
            OverlayActionRow(
                label = "1. Open Default Home Settings",
                theme = theme,
                onClick = onOpenHomeSettings,
                modifier = Modifier.focusRequester(firstFocus)
            )
            OverlayActionRow(
                label = "2. Uninstall JardTV",
                theme = theme,
                onClick = onUninstallSelf
            )
            OverlayActionRow(
                label = "Cancel",
                theme = theme,
                onClick = onDismiss
            )
        }
    }
}

@Composable
fun UpdateAvailableOverlay(
    info: UpdateInfo,
    installedVersion: String,
    theme: AmbientTheme,
    downloadProgress: Int?,
    onInstallNow: () -> Unit,
    onLater: () -> Unit
) {
    BackHandler(enabled = downloadProgress == null, onBack = onLater)
    val installFocus = remember { FocusRequester() }
    LaunchedEffect(info.version) {
        installFocus.requestFocus()
    }

    ModalScrim(onDismiss = { if (downloadProgress == null) onLater() }) {
        Column(
            modifier = Modifier
                .width(440.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF101620))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Update Available (v${info.version})",
                style = MaterialTheme.typography.titleLarge,
                color = Color(0xFFF8FAFC)
            )
            Text(
                text = "Current: v$installedVersion   •   New: v${info.version}",
                style = MaterialTheme.typography.labelMedium,
                color = theme.accent
            )
            Text(
                text = info.notes,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFCBD5E1),
                maxLines = 5,
                overflow = TextOverflow.Ellipsis
            )

            if (downloadProgress != null) {
                Text(
                    text = "Downloading update… $downloadProgress%",
                    style = MaterialTheme.typography.bodyMedium,
                    color = theme.accent
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFF1E293B))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction = (downloadProgress / 100f).coerceIn(0.02f, 1f))
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(theme.accent)
                    )
                }
            } else {
                OverlayActionRow(
                    label = "Install Now",
                    theme = theme,
                    onClick = onInstallNow,
                    modifier = Modifier.focusRequester(installFocus)
                )
                OverlayActionRow(
                    label = "Later",
                    theme = theme,
                    onClick = onLater
                )
            }
        }
    }
}

@Composable
private fun SelectionRow(
    label: String,
    selected: Boolean,
    accent: Color,
    swatchColor: Color?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) Color(0xFF1D283A) else Color(0xFF161E2B),
            focusedContainerColor = Color(0xFF25344A),
            contentColor = Color(0xFFE2E8F0),
            focusedContentColor = Color.White
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(2.dp, accent))
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (swatchColor != null) {
                    Box(
                        modifier = Modifier
                            .size(13.dp)
                            .clip(CircleShape)
                            .background(swatchColor)
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                )
            }
            if (selected) {
                Text(
                    text = "Active",
                    style = MaterialTheme.typography.labelMedium,
                    color = accent
                )
            }
        }
    }
}

@Composable
private fun OverlayActionRow(
    label: String,
    theme: AmbientTheme,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color(0xFF18202D),
            focusedContainerColor = Color(0xFF26354B),
            contentColor = Color(0xFFE2E8F0),
            focusedContentColor = Color.White
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(2.dp, theme.accent))
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        )
    }
}

@Composable
private fun ModalScrim(
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier.clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
        ) {
            content()
        }
    }
}
