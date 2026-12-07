package com.samfoundsus.dayfall.data

import android.content.Context
import android.graphics.Bitmap

/**
 * Read-only facade used by [com.samfoundsus.dayfall.service.DayfallWallpaperService] in the
 * `:wallpaper` process. Reads strictly from [LiveWallpaperStore] and never touches draft files.
 */
class WallpaperRepository(context: Context) {

    private val liveStore = LiveWallpaperStore(context.applicationContext)

    fun getWallpaperFileStamp(isDark: Boolean): Long = liveStore.getLiveFileStamp(isDark)

    fun getAccentArgb(isDark: Boolean): Int? = liveStore.getLiveAccentArgb(isDark)

    fun isParallaxEnabled(): Boolean = liveStore.isLiveParallaxEnabled()

    fun getScreenSize(): Pair<Int, Int> = liveStore.getScreenSize()

    fun getImage(
        isDark: Boolean,
        targetWidth: Int = liveStore.getScreenSize().first,
        targetHeight: Int = liveStore.getScreenSize().second,
    ): Bitmap? = liveStore.getLiveImage(isDark, targetWidth, targetHeight)

    companion object {
        const val ACTION_WALLPAPER_UPDATED = LiveWallpaperStore.ACTION_WALLPAPER_UPDATED

        internal fun calculateInSampleSize(
            sourceWidth: Int,
            sourceHeight: Int,
            targetWidth: Int,
            targetHeight: Int,
        ): Int = LiveWallpaperStore.calculateInSampleSize(
            sourceWidth = sourceWidth,
            sourceHeight = sourceHeight,
            targetWidth = targetWidth,
            targetHeight = targetHeight,
        )

        internal fun calculateSampleSizeForMaxDim(
            sourceWidth: Int,
            sourceHeight: Int,
            maxDim: Int,
        ): Int = LiveWallpaperStore.calculateSampleSizeForMaxDim(
            sourceWidth = sourceWidth,
            sourceHeight = sourceHeight,
            maxDim = maxDim,
        )
    }
}
