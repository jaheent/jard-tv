package com.jardtv.launcher.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.jardtv.launcher.data.AmbientTheme
import com.jardtv.launcher.data.NetworkStatus
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TopUtilityBar(
    theme: AmbientTheme,
    networkStatus: NetworkStatus,
    playStoreAvailable: Boolean,
    onOpenPlayStore: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLauncherSettings: () -> Unit,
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

    val (dateText, timeText) = remember(nowMillis) {
        val dateFmt = SimpleDateFormat("EEE, d MMM", Locale.getDefault())
        val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())
        dateFmt.format(Date(nowMillis)) to timeFmt.format(Date(nowMillis))
    }

    Box(modifier = modifier.fillMaxWidth()) {
        // Left: Time + subtle Date & Network dot
        Column(
            modifier = Modifier.align(Alignment.CenterStart),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = timeText,
                fontSize = 26.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFF8FAFC)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(
                            when (networkStatus) {
                                NetworkStatus.OFFLINE -> Color(0xFFF87171)
                                NetworkStatus.CONNECTING -> Color(0xFFFBBF24)
                                else -> theme.accent
                            }
                        )
                )
                Text(
                    text = "$dateText  •  ${networkStatus.label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF94A3B8)
                )
            }
        }

        // Center: Borderless Emblem + JardTV -> opens Launcher Settings (Themes / Updates / Uninstall)
        Surface(
            onClick = onOpenLauncherSettings,
            modifier = Modifier.align(Alignment.Center),
            shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(14.dp)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                focusedContainerColor = Color(0xFF233044).copy(alpha = 0.75f),
                contentColor = Color(0xFFF8FAFC),
                focusedContentColor = Color.White
            ),
            border = ClickableSurfaceDefaults.border(
                border = Border.None,
                focusedBorder = Border(BorderStroke(2.dp, theme.accent))
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                JardEmblemIcon(accent = theme.accent)
                Text(
                    text = "JardTV",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Right: Play Store & Sys. Setting pills
        Row(
            modifier = Modifier.align(Alignment.CenterEnd),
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
                label = "Sys. Setting",
                theme = theme,
                onClick = onOpenSettings,
                leadingIcon = { GearIcon(tint = Color(0xFFCBD5E1)) }
            )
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
fun JardEmblemIcon(accent: Color, sizeDp: androidx.compose.ui.unit.Dp = 30.dp) {
    Canvas(modifier = Modifier.size(sizeDp)) {
        val s = size.width / 108f
        val corner = 24f * s
        drawRoundRect(
            brush = androidx.compose.ui.graphics.Brush.radialGradient(
                colors = listOf(Color(0xFF162235), Color(0xFF0B0F17)),
                center = androidx.compose.ui.geometry.Offset(size.width * 0.5f, size.height * 0.35f),
                radius = size.width * 0.65f
            ),
            cornerRadius = CornerRadius(corner, corner)
        )

        val whiteTop = Path().apply {
            moveTo(35f * s, 32f * s)
            lineTo(73f * s, 32f * s)
            lineTo(73f * s, 39f * s)
            lineTo(53f * s, 51f * s)
            lineTo(73f * s, 51f * s)
            lineTo(73f * s, 57f * s)
            lineTo(41f * s, 57f * s)
            lineTo(41f * s, 51f * s)
            lineTo(60f * s, 39f * s)
            lineTo(35f * s, 39f * s)
            close()
        }
        drawPath(path = whiteTop, color = Color(0xFFF1F5F9))

        drawCircle(
            color = Color(0xFF34D399),
            radius = 3.5f * s,
            center = androidx.compose.ui.geometry.Offset(57f * s, 45f * s)
        )

        val emeraldCurve = Path().apply {
            moveTo(67f * s, 61f * s)
            lineTo(74f * s, 61f * s)
            lineTo(74f * s, 66f * s)
            cubicTo(74f * s, 74f * s, 67f * s, 80f * s, 58f * s, 81f * s)
            lineTo(58f * s, 74f * s)
            cubicTo(64f * s, 73f * s, 67f * s, 70f * s, 67f * s, 65f * s)
            close()
        }
        drawPath(path = emeraldCurve, color = Color(0xFF34D399))

        val whiteBottom = Path().apply {
            moveTo(34f * s, 62f * s)
            lineTo(47f * s, 62f * s)
            lineTo(51f * s, 66f * s)
            lineTo(51f * s, 78f * s)
            lineTo(34f * s, 78f * s)
            lineTo(34f * s, 72f * s)
            lineTo(44f * s, 72f * s)
            lineTo(44f * s, 68f * s)
            lineTo(34f * s, 68f * s)
            close()
        }
        drawPath(path = whiteBottom, color = Color(0xFFF1F5F9))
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
