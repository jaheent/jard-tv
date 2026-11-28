package com.jardtv.launcher

import com.jardtv.launcher.data.LaunchableApp
import com.jardtv.launcher.data.LauncherOrderLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherOrderLogicTest {

    private fun app(
        pkg: String,
        label: String,
        system: Boolean = false,
        banner: Boolean = true
    ) = LaunchableApp(
        packageName = pkg,
        activityName = "$pkg.MainActivity",
        label = label,
        isSystemApp = system,
        isPlayStore = pkg == LauncherOrderLogic.PLAY_STORE_PACKAGE,
        hasTvBanner = banner
    )

    @Test
    fun deduplicateApps_prefersLeanbackAndExcludesSelf() {
        val leanback = listOf(
            app("org.videolan.vlc", "VLC"),
            app("com.jardtv.launcher", "JardTV")
        )
        val standard = listOf(
            app("org.videolan.vlc", "VLC Mobile", banner = false),
            app("com.android.vending", "Play Store", system = true),
            app("com.sonyliv", "SonyLIV")
        )

        val result = LauncherOrderLogic.deduplicateApps(
            leanbackApps = leanback,
            standardApps = standard,
            selfPackage = "com.jardtv.launcher"
        )

        assertEquals(3, result.size)
        assertEquals("com.android.vending", result[0].packageName)
        assertEquals("SonyLIV", result[1].label)
        assertEquals("VLC", result[2].label)
        assertTrue(result[2].hasTvBanner)
        assertFalse(result.any { it.packageName == "com.jardtv.launcher" })
    }

    @Test
    fun seedDockOrder_putsPlayStoreFirstThenUserApps() {
        val installed = listOf(
            app("com.android.tv.settings", "Settings", system = true),
            app("org.videolan.vlc", "VLC"),
            app("com.android.vending", "Play Store", system = true),
            app("in.startv.hotstar", "JioHotstar")
        )

        val dock = LauncherOrderLogic.seedDockOrder(installed)
        assertEquals(
            listOf("com.android.vending", "in.startv.hotstar", "org.videolan.vlc"),
            dock
        )
    }

    @Test
    fun reconcileDockOrder_preservesUnpinnedUserChoiceAndAddsNewApps() {
        val initialApps = listOf(
            app("com.android.vending", "Play Store", system = true),
            app("org.videolan.vlc", "VLC"),
            app("com.sonyliv", "SonyLIV")
        )

        // User previously unpinned SonyLIV, so it is in knownPackages but not savedDock
        val updatedApps = initialApps + app("com.mxtech.videoplayer.television", "MX Player")
        val result = LauncherOrderLogic.reconcileDockOrder(
            savedDock = listOf("org.videolan.vlc", "com.android.vending"),
            installedApps = updatedApps,
            hiddenPackages = emptySet(),
            knownPackages = setOf("com.android.vending", "org.videolan.vlc", "com.sonyliv"),
            initialized = true
        )

        assertEquals(
            listOf("org.videolan.vlc", "com.android.vending", "com.mxtech.videoplayer.television"),
            result.dockOrder
        )
        assertTrue("com.mxtech.videoplayer.television" in result.knownPackages)
    }

    @Test
    fun reconcileDockOrder_removesHiddenAndUninstalledApps() {
        val installed = listOf(
            app("com.android.vending", "Play Store", system = true),
            app("org.videolan.vlc", "VLC")
        )

        val result = LauncherOrderLogic.reconcileDockOrder(
            savedDock = listOf("com.android.vending", "com.sonyliv", "org.videolan.vlc"),
            installedApps = installed,
            hiddenPackages = setOf("org.videolan.vlc"),
            knownPackages = setOf("com.android.vending", "com.sonyliv", "org.videolan.vlc"),
            initialized = true
        )

        assertEquals(listOf("com.android.vending"), result.dockOrder)
    }

    @Test
    fun moveItem_respectsListBounds() {
        val start = listOf("a", "b", "c")
        assertEquals(listOf("b", "a", "c"), LauncherOrderLogic.moveItem(start, "a", +1))
        assertEquals(listOf("a", "b", "c"), LauncherOrderLogic.moveItem(start, "a", -1))
        assertEquals(listOf("a", "c", "b"), LauncherOrderLogic.moveItem(start, "c", -1))
        assertEquals(listOf("a", "b", "c"), LauncherOrderLogic.moveItem(start, "c", +1))
    }
}
