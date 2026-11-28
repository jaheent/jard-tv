package com.jardtv.launcher.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray

/**
 * Pure JVM-testable ordering and deduplication rules for Dock and All Apps.
 */
object LauncherOrderLogic {
    const val PLAY_STORE_PACKAGE = "com.android.vending"

    fun deduplicateApps(
        leanbackApps: List<LaunchableApp>,
        standardApps: List<LaunchableApp>,
        selfPackage: String
    ): List<LaunchableApp> {
        val byPackage = LinkedHashMap<String, LaunchableApp>()
        for (app in leanbackApps) {
            if (app.packageName != selfPackage && !byPackage.containsKey(app.packageName)) {
                byPackage[app.packageName] = app
            }
        }
        for (app in standardApps) {
            if (app.packageName != selfPackage && !byPackage.containsKey(app.packageName)) {
                byPackage[app.packageName] = app
            }
        }
        return byPackage.values.sortedWith(
            compareBy<LaunchableApp> { !it.isPlayStore }
                .thenBy { it.label.lowercase() }
                .thenBy { it.packageName }
        )
    }

    fun seedDockOrder(installedApps: List<LaunchableApp>): List<String> {
        val playStore = installedApps.firstOrNull { it.packageName == PLAY_STORE_PACKAGE }
        val userApps = installedApps
            .filter { !it.isSystemApp && it.packageName != PLAY_STORE_PACKAGE }
            .sortedBy { it.label.lowercase() }

        return buildList {
            if (playStore != null) add(playStore.packageName)
            for (app in userApps) {
                add(app.packageName)
            }
        }
    }

    fun reconcileDockOrder(
        savedDock: List<String>,
        installedApps: List<LaunchableApp>,
        hiddenPackages: Set<String>,
        knownPackages: Set<String>,
        initialized: Boolean
    ): ReconcileResult {
        if (!initialized) {
            val initial = seedDockOrder(installedApps).filterNot { it in hiddenPackages }
            return ReconcileResult(
                dockOrder = initial,
                knownPackages = installedApps.map { it.packageName }.toSet()
            )
        }

        val installedByPkg = installedApps.associateBy { it.packageName }
        val updatedDock = savedDock
            .filter { it in installedByPkg && it !in hiddenPackages }
            .distinct()
            .toMutableList()

        val newlyInstalledUserApps = installedApps
            .filter {
                it.packageName !in knownPackages &&
                    it.packageName !in hiddenPackages &&
                    it.packageName !in updatedDock &&
                    (!it.isSystemApp || it.packageName == PLAY_STORE_PACKAGE)
            }
            .sortedBy { it.label.lowercase() }

        for (app in newlyInstalledUserApps) {
            if (app.packageName == PLAY_STORE_PACKAGE) {
                updatedDock.add(0, app.packageName)
            } else {
                updatedDock.add(app.packageName)
            }
        }

        return ReconcileResult(
            dockOrder = updatedDock,
            knownPackages = installedByPkg.keys.toSet()
        )
    }

    fun moveItem(list: List<String>, packageName: String, delta: Int): List<String> {
        val index = list.indexOf(packageName)
        if (index == -1) return list
        val target = (index + delta).coerceIn(0, list.lastIndex)
        if (target == index) return list
        val mutable = list.toMutableList()
        val item = mutable.removeAt(index)
        mutable.add(target, item)
        return mutable
    }

    data class ReconcileResult(
        val dockOrder: List<String>,
        val knownPackages: Set<String>
    )
}

class LauncherPrefs(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isInitialized(): Boolean = prefs.getBoolean(KEY_INITIALIZED, false)

    fun getDockOrder(): List<String> {
        val raw = prefs.getString(KEY_DOCK_ORDER, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    add(array.getString(i))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveDockState(dockOrder: List<String>, knownPackages: Set<String>) {
        val array = JSONArray()
        dockOrder.forEach { array.put(it) }
        prefs.edit()
            .putBoolean(KEY_INITIALIZED, true)
            .putString(KEY_DOCK_ORDER, array.toString())
            .putStringSet(KEY_KNOWN_PACKAGES, HashSet(knownPackages))
            .apply()
    }

    fun getKnownPackages(): Set<String> =
        HashSet(prefs.getStringSet(KEY_KNOWN_PACKAGES, emptySet()) ?: emptySet())

    fun getHiddenPackages(): Set<String> =
        HashSet(prefs.getStringSet(KEY_HIDDEN_PACKAGES, emptySet()) ?: emptySet())

    fun setPackageHidden(packageName: String, hidden: Boolean) {
        val updated = getHiddenPackages().toMutableSet()
        if (hidden) {
            updated.add(packageName)
            val dock = getDockOrder().filterNot { it == packageName }
            saveDockOrderOnly(dock)
        } else {
            updated.remove(packageName)
        }
        prefs.edit().putStringSet(KEY_HIDDEN_PACKAGES, updated).apply()
    }

    fun pinToDock(packageName: String) {
        val current = getDockOrder().toMutableList()
        if (packageName !in current) {
            current.add(packageName)
            saveDockOrderOnly(current)
        }
    }

    fun unpinFromDock(packageName: String) {
        val current = getDockOrder().filterNot { it == packageName }
        saveDockOrderOnly(current)
    }

    fun moveDockApp(packageName: String, delta: Int) {
        val moved = LauncherOrderLogic.moveItem(getDockOrder(), packageName, delta)
        saveDockOrderOnly(moved)
    }

    fun getThemeId(): String = prefs.getString(KEY_THEME_ID, AmbientThemes.Obsidian.id)
        ?: AmbientThemes.Obsidian.id

    fun setThemeId(themeId: String) {
        prefs.edit().putString(KEY_THEME_ID, themeId).apply()
    }

    fun getBackgroundMotionId(): String =
        prefs.getString(KEY_BG_MOTION, BackgroundMotion.GLOW_DRIFT.id)
            ?: BackgroundMotion.GLOW_DRIFT.id

    fun setBackgroundMotionId(motionId: String) {
        prefs.edit().putString(KEY_BG_MOTION, motionId).apply()
    }

    fun getLastUpdateCheckMillis(): Long = prefs.getLong(KEY_LAST_UPDATE_CHECK, 0L)

    fun setLastUpdateCheckMillis(millis: Long) {
        prefs.edit().putLong(KEY_LAST_UPDATE_CHECK, millis).apply()
    }

    fun getDismissedVersion(): String = prefs.getString(KEY_DISMISSED_VERSION, "") ?: ""

    fun setDismissedVersion(version: String) {
        prefs.edit().putString(KEY_DISMISSED_VERSION, version).apply()
    }

    fun isAdBlockEnabled(): Boolean = prefs.getBoolean(KEY_ADBLOCK_ENABLED, true)

    fun setAdBlockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ADBLOCK_ENABLED, enabled).apply()
    }

    private fun saveDockOrderOnly(dockOrder: List<String>) {
        val array = JSONArray()
        dockOrder.forEach { array.put(it) }
        prefs.edit()
            .putBoolean(KEY_INITIALIZED, true)
            .putString(KEY_DOCK_ORDER, array.toString())
            .apply()
    }

    private companion object {
        const val PREFS_NAME = "jard_tv_prefs"
        const val KEY_INITIALIZED = "initialized"
        const val KEY_DOCK_ORDER = "dock_order"
        const val KEY_KNOWN_PACKAGES = "known_packages"
        const val KEY_HIDDEN_PACKAGES = "hidden_packages"
        const val KEY_THEME_ID = "theme_id"
        const val KEY_BG_MOTION = "bg_motion"
        const val KEY_LAST_UPDATE_CHECK = "last_update_check"
        const val KEY_DISMISSED_VERSION = "dismissed_version"
        const val KEY_ADBLOCK_ENABLED = "adblock_enabled"
    }
}
