package com.jardtv.launcher.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme
import com.jardtv.launcher.data.AmbientTheme
import com.jardtv.launcher.data.BackgroundMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val TvTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Normal
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.2.sp
    )
)

@Composable
fun JardTheme(
    ambientTheme: AmbientTheme,
    content: @Composable () -> Unit
) {
    val colorScheme = darkColorScheme(
        primary = ambientTheme.accent,
        onPrimary = Color(0xFF061018),
        background = ambientTheme.bgBottom,
        onBackground = Color(0xFFF1F5F9),
        surface = ambientTheme.cardSurface,
        onSurface = Color(0xFFF1F5F9),
        surfaceVariant = ambientTheme.pillSurface,
        onSurfaceVariant = Color(0xFF94A3B8)
    )

    MaterialTheme(
        colorScheme = colorScheme,
        typography = TvTypography,
        content = content
    )
}

/**
 * Uses a throttled ~30 fps frame loop instead of InfiniteTransition so background
 * motion still renders smoothly even when TV animator_duration_scale is 0.0.
 */
@Composable
fun AmbientBackdrop(
    theme: AmbientTheme,
    motion: BackgroundMotion,
    focusedFraction: Float,
    isRunning: Boolean,
    modifier: Modifier = Modifier
) {
    val continuous = isRunning &&
        (motion == BackgroundMotion.GLOW_DRIFT || motion == BackgroundMotion.HORIZON_WAVE)

    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(continuous) {
        if (!continuous) return@LaunchedEffect
        var lastFrameMs = 0L
        val twoPi = (2.0 * PI).toFloat()
        val cycleMs = 9_500f
        while (true) {
            withFrameMillis { now ->
                if (lastFrameMs == 0L) {
                    lastFrameMs = now
                } else {
                    val dt = now - lastFrameMs
                    if (dt >= 32L) {
                        lastFrameMs = now
                        phase = (phase + (dt / cycleMs) * twoPi) % twoPi
                    }
                }
            }
        }
    }

    val smoothFocusX by animateFloatAsState(
        targetValue = focusedFraction.coerceIn(0.15f, 0.85f),
        animationSpec = tween(durationMillis = 320),
        label = "FocusShiftX"
    )

    val wavePath = remember { Path() }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(theme.bgTop, theme.bgBottom)
            )
        )

        when (motion) {
            BackgroundMotion.OFF -> {
                val center = Offset(w * 0.28f, h * 0.22f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(theme.glowTint.copy(alpha = 0.55f), Color.Transparent),
                        center = center,
                        radius = w * 0.65f
                    ),
                    radius = w * 0.65f,
                    center = center
                )
            }

            BackgroundMotion.GLOW_DRIFT -> {
                val c1 = Offset(
                    x = w * (0.34f + 0.20f * sin(phase)),
                    y = h * (0.28f + 0.14f * cos(phase))
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(theme.glowTint.copy(alpha = 0.85f), Color.Transparent),
                        center = c1,
                        radius = w * 0.58f
                    ),
                    radius = w * 0.58f,
                    center = c1
                )

                val c2 = Offset(
                    x = w * (0.70f - 0.18f * cos(phase)),
                    y = h * (0.70f + 0.12f * sin(phase))
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(theme.accent.copy(alpha = 0.22f), Color.Transparent),
                        center = c2,
                        radius = w * 0.46f
                    ),
                    radius = w * 0.46f,
                    center = c2
                )
            }

            BackgroundMotion.HORIZON_WAVE -> {
                val topGlow = Offset(w * 0.30f, h * 0.22f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(theme.glowTint.copy(alpha = 0.52f), Color.Transparent),
                        center = topGlow,
                        radius = w * 0.60f
                    ),
                    radius = w * 0.60f,
                    center = topGlow
                )

                val segments = 18
                val step = w / segments
                for (layer in 0..1) {
                    wavePath.reset()
                    val baseY = h * (0.50f + layer * 0.14f)
                    val amp = h * 0.065f
                    val speed = if (layer == 0) 1f else -1f
                    wavePath.moveTo(0f, h)
                    for (i in 0..segments) {
                        val x = i * step
                        val y = baseY + sin((i.toFloat() / segments) * 4.2f + phase * speed + layer * 1.5f) * amp
                        wavePath.lineTo(x, y)
                    }
                    wavePath.lineTo(w, h)
                    wavePath.close()
                    drawPath(
                        path = wavePath,
                        color = if (layer == 0) {
                            theme.glowTint.copy(alpha = 0.42f)
                        } else {
                            theme.accent.copy(alpha = 0.12f)
                        }
                    )
                }
            }

            BackgroundMotion.FOCUS_SHIFT -> {
                val focusCenter = Offset(w * smoothFocusX, h * 0.52f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            theme.accent.copy(alpha = 0.24f),
                            theme.glowTint.copy(alpha = 0.42f),
                            Color.Transparent
                        ),
                        center = focusCenter,
                        radius = w * 0.52f
                    ),
                    radius = w * 0.52f,
                    center = focusCenter
                )
            }
        }
    }
}
