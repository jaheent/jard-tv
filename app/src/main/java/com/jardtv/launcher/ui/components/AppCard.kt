package com.jardtv.launcher.ui.components

import android.view.KeyEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.jardtv.launcher.data.AmbientTheme
import com.jardtv.launcher.data.AppVisual
import com.jardtv.launcher.data.IconCache
import com.jardtv.launcher.data.LaunchableApp

@Composable
fun AppCard(
    app: LaunchableApp,
    theme: AmbientTheme,
    iconCache: IconCache,
    cardWidth: Dp,
    cardHeight: Dp,
    onClick: () -> Unit,
    onMenuAction: () -> Unit,
    onFocused: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val visual by produceState<AppVisual?>(initialValue = null, key1 = app.packageName) {
        value = iconCache.getVisual(app)
    }

    val shape = RoundedCornerShape(14.dp)

    Column(
        modifier = modifier.width(cardWidth),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Card(
            onClick = onClick,
            onLongClick = onMenuAction,
            modifier = Modifier
                .fillMaxWidth()
                .height(cardHeight)
                .onFocusChanged { state ->
                    isFocused = state.isFocused
                    if (state.isFocused) {
                        onFocused()
                    }
                }
                .onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.type == KeyEventType.KeyUp &&
                        keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_MENU
                    ) {
                        onMenuAction()
                        true
                    } else {
                        false
                    }
                },
            shape = CardDefaults.shape(shape = shape),
            colors = CardDefaults.colors(
                containerColor = theme.cardSurface,
                focusedContainerColor = Color(0xFF1D2736)
            ),
            scale = CardDefaults.scale(focusedScale = 1.07f),
            border = CardDefaults.border(
                border = Border(
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                    shape = shape
                ),
                focusedBorder = Border(
                    border = BorderStroke(2.5.dp, theme.accent),
                    shape = shape
                )
            ),
            glow = CardDefaults.glow(
                focusedGlow = Glow(
                    elevationColor = theme.accent.copy(alpha = 0.28f),
                    elevation = 14.dp
                )
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(theme.cardSurface),
                contentAlignment = Alignment.Center
            ) {
                val loaded = visual
                if (loaded != null) {
                    if (loaded.isBanner) {
                        Image(
                            bitmap = loaded.image,
                            contentDescription = app.label,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Image(
                            bitmap = loaded.image,
                            contentDescription = app.label,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(48.dp)
                        )
                    }
                } else {
                    Text(
                        text = app.label.take(2).uppercase(),
                        style = MaterialTheme.typography.titleLarge,
                        color = theme.accent
                    )
                }
            }
        }

        Text(
            text = app.label,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (isFocused) FontWeight.SemiBold else FontWeight.Normal,
            color = if (isFocused) Color(0xFFF8FAFC) else Color(0xFF94A3B8),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
        )
    }
}
