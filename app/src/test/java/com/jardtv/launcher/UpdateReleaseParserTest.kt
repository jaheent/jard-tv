package com.jardtv.launcher

import com.jardtv.launcher.data.BackgroundMotion
import com.jardtv.launcher.data.UpdateCheckResult
import com.jardtv.launcher.data.UpdateConfig
import com.jardtv.launcher.data.UpdateReleaseParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateReleaseParserTest {

    @Test
    fun configCheck_detectsConfiguredVsPlaceholder() {
        assertFalse(UpdateConfig.isConfigured(""))
        assertFalse(UpdateConfig.isConfigured("YOUR_USER/JardTV"))
        assertFalse(UpdateConfig.isConfigured("invalid-no-slash"))
        assertTrue(UpdateConfig.isConfigured("jaheen/JardTV"))
    }

    @Test
    fun isNewerVersion_comparesSemverNumerically() {
        assertTrue(UpdateReleaseParser.isNewerVersion("1.0.0", "v1.0.1"))
        assertTrue(UpdateReleaseParser.isNewerVersion("1.2.0", "v1.10.0"))
        assertTrue(UpdateReleaseParser.isNewerVersion("1.0.0", "2.0"))
        assertFalse(UpdateReleaseParser.isNewerVersion("1.0.0", "v1.0.0"))
        assertFalse(UpdateReleaseParser.isNewerVersion("1.2.0", "v1.1.9"))
        assertFalse(UpdateReleaseParser.isNewerVersion("1.0.0", ""))
    }

    @Test
    fun parseLatestRelease_returnsAvailableWhenNewerWithApk() {
        val json = """
            {
              "tag_name": "v1.1.0",
              "draft": false,
              "prerelease": false,
              "body": "Added background animations and offline TUI wizard.",
              "html_url": "https://github.com/jaheen/JardTV/releases/tag/v1.1.0",
              "assets": [
                {
                  "name": "JardTV-1.1.0.apk",
                  "size": 910000,
                  "browser_download_url": "https://github.com/jaheen/JardTV/releases/download/v1.1.0/JardTV-1.1.0.apk"
                }
              ]
            }
        """.trimIndent()

        val result = UpdateReleaseParser.parseLatestRelease(json, "1.0.0")
        assertTrue(result is UpdateCheckResult.Available)
        val info = (result as UpdateCheckResult.Available).info
        assertEquals("1.1.0", info.version)
        assertEquals(910000L, info.apkSizeBytes)
        assertTrue(info.apkDownloadUrl.endsWith(".apk"))
    }

    @Test
    fun parseLatestRelease_ignoresPrereleaseAndHandlesMissingApk() {
        val prereleaseJson = """
            {"tag_name":"v2.0.0","draft":false,"prerelease":true,"assets":[]}
        """.trimIndent()
        assertEquals(
            UpdateCheckResult.UpToDate,
            UpdateReleaseParser.parseLatestRelease(prereleaseJson, "1.0.0")
        )

        val missingApkJson = """
            {"tag_name":"v1.2.0","draft":false,"prerelease":false,"assets":[{"name":"notes.txt","browser_download_url":"https://example.com/notes.txt"}]}
        """.trimIndent()
        val res = UpdateReleaseParser.parseLatestRelease(missingApkJson, "1.0.0")
        assertTrue(res is UpdateCheckResult.Error)
    }

    @Test
    fun backgroundMotion_resolvesAllFourModes() {
        assertEquals(BackgroundMotion.OFF, BackgroundMotion.byId("off"))
        assertEquals(BackgroundMotion.GLOW_DRIFT, BackgroundMotion.byId("glow"))
        assertEquals(BackgroundMotion.HORIZON_WAVE, BackgroundMotion.byId("wave"))
        assertEquals(BackgroundMotion.FOCUS_SHIFT, BackgroundMotion.byId("focus"))
        assertEquals(BackgroundMotion.GLOW_DRIFT, BackgroundMotion.byId("unknown"))
    }
}
