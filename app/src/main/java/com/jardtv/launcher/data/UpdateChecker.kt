package com.jardtv.launcher.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

object UpdateConfig {
    const val CURRENT_VERSION = "1.1.0"
    // Set to "<github-user>/<repo>" once published to GitHub Releases.
    const val GITHUB_REPO = "jaheent/jard-tv"
    const val AUTO_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L

    fun isConfigured(repo: String = GITHUB_REPO): Boolean {
        val trimmed = repo.trim()
        return trimmed.isNotEmpty() &&
            trimmed.contains("/") &&
            !trimmed.startsWith("YOUR_")
    }

    fun latestReleaseApiUrl(repo: String = GITHUB_REPO): String =
        "https://api.github.com/repos/${repo.trim()}/releases/latest"
}

data class UpdateInfo(
    val version: String,
    val notes: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val htmlUrl: String
)

sealed interface UpdateCheckResult {
    data object NotConfigured : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data class Available(val info: UpdateInfo) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

/**
 * Pure JVM-testable semver comparison and GitHub Releases JSON parser.
 */
object UpdateReleaseParser {
    fun normalizeVersion(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V").substringBefore("-")

    fun isNewerVersion(current: String, candidate: String): Boolean {
        val curParts = parseNumericParts(current)
        val candParts = parseNumericParts(candidate)
        if (candParts.isEmpty()) return false
        val maxLen = maxOf(curParts.size, candParts.size)
        for (i in 0 until maxLen) {
            val c = curParts.getOrElse(i) { 0 }
            val n = candParts.getOrElse(i) { 0 }
            if (n != c) return n > c
        }
        return false
    }

    fun parseLatestRelease(jsonBody: String, currentVersion: String): UpdateCheckResult {
        return runCatching {
            val root = JSONObject(jsonBody)
            if (root.optBoolean("draft", false) || root.optBoolean("prerelease", false)) {
                return UpdateCheckResult.UpToDate
            }
            val tag = root.optString("tag_name", "").trim()
            if (!isNewerVersion(currentVersion, tag)) {
                return UpdateCheckResult.UpToDate
            }
            val assets = root.optJSONArray("assets")
            var apkUrl = ""
            var apkSize = 0L
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url", "")
                        apkSize = asset.optLong("size", 0L)
                        break
                    }
                }
            }
            if (apkUrl.isBlank()) {
                return UpdateCheckResult.Error("Release $tag has no APK asset")
            }
            val notes = root.optString("body", "").trim().ifEmpty { "Bug fixes and improvements." }
            val htmlUrl = root.optString("html_url", "")
            UpdateCheckResult.Available(
                UpdateInfo(
                    version = normalizeVersion(tag),
                    notes = notes.take(280),
                    apkDownloadUrl = apkUrl,
                    apkSizeBytes = apkSize,
                    htmlUrl = htmlUrl
                )
            )
        }.getOrElse { err ->
            UpdateCheckResult.Error(err.message ?: "Failed to parse release metadata")
        }
    }

    private fun parseNumericParts(version: String): List<Int> {
        val clean = normalizeVersion(version)
        if (clean.isEmpty()) return emptyList()
        return clean.split(".").map { part -> part.toIntOrNull() ?: 0 }
    }
}

class UpdateChecker(
    private val context: Context,
    private val prefs: LauncherPrefs,
    private val githubRepo: String = UpdateConfig.GITHUB_REPO,
    private val currentVersion: String = UpdateConfig.CURRENT_VERSION
) {
    fun shouldAutoCheck(nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (!UpdateConfig.isConfigured(githubRepo)) return false
        val elapsed = nowMillis - prefs.getLastUpdateCheckMillis()
        return elapsed >= UpdateConfig.AUTO_CHECK_INTERVAL_MS
    }

    fun cleanupOldApks() {
        val dir = File(context.cacheDir, UPDATES_DIR)
        if (dir.exists()) {
            dir.listFiles()?.forEach { file ->
                if (file.name.endsWith(".apk", ignoreCase = true)) {
                    file.delete()
                }
            }
        }
    }

    suspend fun checkForUpdate(respectDismissed: Boolean): UpdateCheckResult =
        withContext(Dispatchers.IO) {
            if (!UpdateConfig.isConfigured(githubRepo)) {
                return@withContext UpdateCheckResult.NotConfigured
            }
            val url = URL(UpdateConfig.latestReleaseApiUrl(githubRepo))
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5_000
                readTimeout = 8_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "JardTV-Launcher/$currentVersion")
            }
            try {
                val code = conn.responseCode
                if (code == 404) {
                    return@withContext UpdateCheckResult.UpToDate
                }
                if (code !in 200..299) {
                    return@withContext UpdateCheckResult.Error("GitHub API HTTP $code")
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                prefs.setLastUpdateCheckMillis(System.currentTimeMillis())
                val parsed = UpdateReleaseParser.parseLatestRelease(body, currentVersion)
                if (respectDismissed && parsed is UpdateCheckResult.Available) {
                    if (prefs.getDismissedVersion() == parsed.info.version) {
                        return@withContext UpdateCheckResult.UpToDate
                    }
                }
                parsed
            } catch (e: Exception) {
                UpdateCheckResult.Error(e.message ?: "Network error")
            } finally {
                conn.disconnect()
            }
        }

    suspend fun downloadApk(
        info: UpdateInfo,
        onProgress: (Int) -> Unit
    ): File? = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, UPDATES_DIR).apply { mkdirs() }
        val target = File(dir, "jardtv-${info.version}.apk")
        val conn = (URL(info.apkDownloadUrl).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 8_000
            readTimeout = 20_000
            setRequestProperty("User-Agent", "JardTV-Launcher/$currentVersion")
        }
        try {
            if (conn.responseCode !in 200..299) return@withContext null
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: info.apkSizeBytes
            var downloaded = 0L
            conn.inputStream.use { input ->
                FileOutputStream(target).use { output ->
                    val buffer = ByteArray(8 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (total > 0) {
                            val pct = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                            onProgress(pct)
                        }
                    }
                }
            }
            onProgress(100)
            target
        } catch (_: Exception) {
            target.delete()
            null
        } finally {
            conn.disconnect()
        }
    }

    fun triggerInstall(apkFile: File): Boolean {
        if (!context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return runCatching {
                context.startActivity(permIntent)
                false
            }.getOrDefault(false)
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(installIntent)
            true
        }.getOrDefault(false)
    }

    private companion object {
        const val UPDATES_DIR = "updates"
    }
}
