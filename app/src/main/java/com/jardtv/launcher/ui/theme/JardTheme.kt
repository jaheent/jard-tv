package com.jardtv.launcher.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
        fontSize = 30.sp,
        lineHeight = 36.sp,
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

@Composable
fun AmbientBackdrop(
    theme: AmbientTheme,
    motion: BackgroundMotion,
    focusedFraction: Float,
    isRunning: Boolean,
    modifier: Modifier = Modifier
) {
    val continuous = isRunning && (motion == BackgroundMotion.GLOW_DRIFT || motion == BackgroundMotion.HORIZON_WAVE)
    val phase = if (continuous) {
        val transition = rememberInfiniteTransition(label = "AmbientMotion")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 18_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "Phase"
        )
        animated
    } else {
        0f
    }

    val smoothFocusX by animateFloatAsState(
        targetValue = focusedFraction.coerceIn(0.12f, 0.88f),
        animationSpec = tween(durationMillis = 420),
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
                    x = w * (0.28f + 0.12f * sin(phase)),
                    y = h * (0.24f + 0.08f * cos(phase))
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(theme.glowTint.copy(alpha = 0.68f), Color.Transparent),
                        center = c1,
                        radius = w * 0.58f
                    ),
                    radius = w * 0.58f,
                    center = c1
                )

                val c2 = Offset(
                    x = w * (0.76f - 0.10f * cos(phase)),
                    y = h * (0.72f + 0.08f * sin(phase))
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(theme.accent.copy(alpha = 0.14f), Color.Transparent),
                        center = c2,
                        radius = w * 0.44f
                    ),
                    radius = w * 0.44f,
                    center = c2
                )
            }

            BackgroundMotion.HORIZON_WAVE -> {
                val topGlow = Offset(w * 0.30f, h * 0.22f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(theme.glowTint.copy(alpha = 0.48f), Color.Transparent),
                        center = topGlow,
                        radius = w * 0.60f
                    ),
                    radius = w * 0.60f,
                    center = topGlow
                )

                val segments = 16
                val step = w / segments
                for (layer in 0..1) {
                    wavePath.reset()
                    val baseY = h * (0.50f + layer * 0.13f)
                    val amp = h * 0.05f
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
                            theme.glowTint.copy(alpha = 0.32f)
                        } else {
                            theme.accent.copy(alpha = 0.07f)
                        }
                    )
                }
            }

            BackgroundMotion.FOCUS_SHIFT -> {
                val focusCenter = Offset(w * smoothFocusX, h * 0.56f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            theme.accent.copy(alpha = 0.18f),
                            theme.glowTint.copy(alpha = 0.36f),
                            Color.Transparent
                        ),
                        center = focusCenter,
                        radius = w * 0.54f
                    ),
                    radius = w * 0.54f,
                    center = focusCenter
                )
            }
        }
    }
}
