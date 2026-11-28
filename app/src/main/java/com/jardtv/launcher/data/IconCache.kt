package com.jardtv.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AppVisual(
    val image: ImageBitmap,
    val isBanner: Boolean
)

/**
 * Bounded 4 MiB image cache sized for 918 MiB / 32-bit Android TV hardware.
 * Stores pre-downsampled bitmaps instead of holding raw Android Drawables.
 */
class IconCache(context: Context) {
    private val pm: PackageManager = context.packageManager

    private val cache = object : LruCache<String, AppVisual>(4096) {
        override fun sizeOf(key: String, value: AppVisual): Int {
            val bytes = value.image.width * value.image.height * 4
            return (bytes / 1024).coerceAtLeast(1)
        }
    }

    suspend fun getVisual(app: LaunchableApp): AppVisual? {
        cache.get(app.packageName)?.let { return it }
        return withContext(Dispatchers.IO) {
            cache.get(app.packageName)?.let { return@withContext it }
            val loaded = decodeAppVisual(app) ?: return@withContext null
            cache.put(app.packageName, loaded)
            loaded
        }
    }

    fun evict(packageName: String) {
        cache.remove(packageName)
    }

    fun trim() {
        cache.evictAll()
    }

    private fun decodeAppVisual(app: LaunchableApp): AppVisual? {
        val component = ComponentName(app.packageName, app.activityName)
        val bannerDrawable: Drawable? = runCatching {
            pm.getActivityBanner(component) ?: pm.getApplicationBanner(app.packageName)
        }.getOrNull()

        if (bannerDrawable != null) {
            val bmp = renderDrawable(bannerDrawable, BANNER_WIDTH_PX, BANNER_HEIGHT_PX)
            return AppVisual(image = bmp.asImageBitmap(), isBanner = true)
        }

        val iconDrawable: Drawable = runCatching {
            pm.getActivityIcon(component)
        }.getOrElse {
            runCatching { pm.getApplicationIcon(app.packageName) }.getOrNull()
        } ?: return null

        val bmp = renderDrawable(iconDrawable, ICON_SIZE_PX, ICON_SIZE_PX)
        return AppVisual(image = bmp.asImageBitmap(), isBanner = false)
    }

    private fun renderDrawable(drawable: Drawable, width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, width, height)
        drawable.draw(canvas)
        return bitmap
    }

    private companion object {
        const val BANNER_WIDTH_PX = 256
        const val BANNER_HEIGHT_PX = 144
        const val ICON_SIZE_PX = 96
    }
}
