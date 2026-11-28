package com.jardtv.launcher.data

import androidx.compose.ui.graphics.Color

data class LaunchableApp(
    val packageName: String,
    val activityName: String,
    val label: String,
    val isSystemApp: Boolean,
    val isPlayStore: Boolean,
    val hasTvBanner: Boolean
)

enum class NetworkStatus(val label: String) {
    WIFI("Wi-Fi"),
    ETHERNET("Ethernet"),
    CONNECTING("Connecting…"),
    OFFLINE("Offline")
}

enum class BackgroundMotion(val id: String, val label: String) {
    OFF("off", "Off (Static)"),
    GLOW_DRIFT("glow", "Glow Drift"),
    HORIZON_WAVE("wave", "Horizon Wave"),
    FOCUS_SHIFT("focus", "Focus Shift");

    companion object {
        fun byId(id: String?): BackgroundMotion = entries.firstOrNull { it.id == id } ?: GLOW_DRIFT
    }
}

data class DeviceStats(
    val freeRamMb: Long,
    val totalRamMb: Long,
    val freeStorageMb: Long,
    val totalStorageMb: Long
)

data class AmbientTheme(
    val id: String,
    val name: String,
    val bgTop: Color,
    val bgBottom: Color,
    val glowTint: Color,
    val accent: Color,
    val cardSurface: Color,
    val pillSurface: Color
)

object AmbientThemes {
    val Obsidian = AmbientTheme(
        id = "obsidian",
        name = "Obsidian",
        bgTop = Color(0xFF0A0D12),
        bgBottom = Color(0xFF040507),
        glowTint = Color(0xFF1A2940),
        accent = Color(0xFF7DD3FC),
        cardSurface = Color(0xFF141922),
        pillSurface = Color(0xFF1A212C)
    )

    val MidnightSlate = AmbientTheme(
        id = "slate",
        name = "Midnight Slate",
        bgTop = Color(0xFF0B1320),
        bgBottom = Color(0xFF05080F),
        glowTint = Color(0xFF16354D),
        accent = Color(0xFF38BDF8),
        cardSurface = Color(0xFF131D2D),
        pillSurface = Color(0xFF19263A)
    )

    val DeepForest = AmbientTheme(
        id = "forest",
        name = "Deep Forest",
        bgTop = Color(0xFF091410),
        bgBottom = Color(0xFF040806),
        glowTint = Color(0xFF16382C),
        accent = Color(0xFF6EE7B7),
        cardSurface = Color(0xFF111F1A),
        pillSurface = Color(0xFF172922)
    )

    val WarmCharcoal = AmbientTheme(
        id = "charcoal",
        name = "Warm Charcoal",
        bgTop = Color(0xFF15120E),
        bgBottom = Color(0xFF080705),
        glowTint = Color(0xFF362718),
        accent = Color(0xFFFBBF24),
        cardSurface = Color(0xFF201B16),
        pillSurface = Color(0xFF29221B)
    )

    val all: List<AmbientTheme> = listOf(Obsidian, MidnightSlate, DeepForest, WarmCharcoal)

    fun byId(id: String?): AmbientTheme = all.firstOrNull { it.id == id } ?: Obsidian
}
