package com.jardtv.launcher.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.jardtv.launcher.data.AmbientTheme
import com.jardtv.launcher.data.LaunchableApp
import com.jardtv.launcher.data.NetworkStatus
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun TopUtilityBar(
    theme: AmbientTheme,
    networkStatus: NetworkStatus,
    playStoreAvailable: Boolean,
    onOpenPlayStore: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenThemeOptions: () -> Unit,
    modifier: Modifier = Modifier
) {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            val delayMs = 60_000L - (nowMillis % 60_000L)
            delay(delayMs.coerceAtLeast(1_000L))
        }
    }

    val (greeting, dateText, timeText) = remember(nowMillis) {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val greet = when (hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            else -> "Good evening"
        }
        val dateFmt = SimpleDateFormat("EEE, d MMM", Locale.getDefault())
        val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())
        Triple(greet, dateFmt.format(Date(nowMillis)), timeFmt.format(Date(nowMillis)))
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = greeting,
                style = MaterialTheme.typography.titleLarge,
                color = Color(0xFFF8FAFC)
            )
            Text(
                text = "•  $dateText",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF94A3B8)
            )
            NetworkBadge(status = networkStatus, accent = theme.accent)
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (playStoreAvailable) {
                UtilityPill(
                    label = "Play Store",
                    theme = theme,
                    onClick = onOpenPlayStore,
                    leadingIcon = { PlayTriangleIcon(tint = theme.accent) }
                )
            }
            UtilityPill(
                label = "Settings",
                theme = theme,
                onClick = onOpenSettings,
                leadingIcon = { GearIcon(tint = Color(0xFFCBD5E1)) }
            )
            UtilityPill(
                label = "Theme",
                theme = theme,
                onClick = onOpenThemeOptions,
                leadingIcon = { PaletteDotIcon(tint = theme.accent) }
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = timeText,
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFFF8FAFC)
            )
        }
    }
}

@Composable
fun FocusedAppHero(
    focusedApp: LaunchableApp?,
    theme: AmbientTheme,
    isPinned: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(112.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        AnimatedContent(
            targetState = focusedApp,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "HeroAppTransition"
        ) { app ->
            if (app == null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Welcome Home",
                        style = MaterialTheme.typography.displaySmall,
                        color = Color(0xFFF8FAFC)
                    )
                    Text(
                        text = "Clean, distraction-free TV. Open Play Store or install apps to fill your dock.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF94A3B8)
                    )
                }
            } else {
                val badge = when {
                    app.isPlayStore -> "App Store"
                    isPinned -> "Pinned to Dock"
                    app.isSystemApp -> "System App"
                    else -> "Installed App"
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(theme.accent.copy(alpha = 0.16f))
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelMedium,
                                color = theme.accent
                            )
                        }
                        Text(
                            text = app.packageName,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFF64748B),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = app.label,
                        style = MaterialTheme.typography.displaySmall,
                        color = Color(0xFFF8FAFC),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "OK to open   •   Hold OK or press Menu for options",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF94A3B8)
                    )
                }
            }
        }
    }
}

@Composable
fun UtilityPill(
    label: String,
    theme: AmbientTheme,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(999.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = theme.pillSurface.copy(alpha = 0.85f),
            focusedContainerColor = Color(0xFF283548),
            contentColor = Color(0xFFE2E8F0),
            focusedContentColor = Color.White
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))),
            focusedBorder = Border(BorderStroke(2.dp, theme.accent))
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (leadingIcon != null) {
                leadingIcon()
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun NetworkBadge(status: NetworkStatus, accent: Color) {
    val dotColor = if (status == NetworkStatus.OFFLINE) Color(0xFFF87171) else accent
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelMedium,
            color = Color(0xFFCBD5E1)
        )
    }
}

@Composable
private fun PlayTriangleIcon(tint: Color) {
    Canvas(modifier = Modifier.size(12.dp)) {
        val path = Path().apply {
            moveTo(size.width * 0.2f, size.height * 0.1f)
            lineTo(size.width * 0.9f, size.height * 0.5f)
            lineTo(size.width * 0.2f, size.height * 0.9f)
            close()
        }
        drawPath(path = path, color = tint)
    }
}

@Composable
private fun GearIcon(tint: Color) {
    Canvas(modifier = Modifier.size(13.dp)) {
        drawCircle(
            color = tint,
            radius = size.minDimension * 0.32f,
            style = Stroke(width = 2.2f, cap = StrokeCap.Round)
        )
        drawCircle(
            color = tint,
            radius = size.minDimension * 0.11f
        )
    }
}

@Composable
private fun PaletteDotIcon(tint: Color) {
    Canvas(modifier = Modifier.size(12.dp)) {
        drawCircle(color = tint, radius = size.minDimension * 0.42f)
    }
}
