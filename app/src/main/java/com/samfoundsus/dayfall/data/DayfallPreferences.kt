package com.samfoundsus.dayfall.data

import android.content.Context

enum class WallpaperMode {
    TWO_IMAGES,
    ONE_IMAGE,
}

enum class AutoStyle {
    SOFT,
    FLIP,
}

/**
 * Persists Dayfall's mode selection, auto-generation parameters, and update-check timestamp.
 */
class DayfallPreferences(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var wallpaperMode: WallpaperMode
        get() = when (prefs.getString(KEY_MODE, WallpaperMode.TWO_IMAGES.name)) {
            WallpaperMode.ONE_IMAGE.name -> WallpaperMode.ONE_IMAGE
            else -> WallpaperMode.TWO_IMAGES
        }
        set(value) {
            prefs.edit().putString(KEY_MODE, value.name).apply()
        }

    /** True if the one-image source photo was detected as dark (meaning Light is auto-generated). */
    var autoSourceIsDark: Boolean
        get() = prefs.getBoolean(KEY_AUTO_SOURCE_IS_DARK, false)
        set(value) {
            prefs.edit().putBoolean(KEY_AUTO_SOURCE_IS_DARK, value).apply()
        }

    var autoStyle: AutoStyle
        get() = when (prefs.getString(KEY_AUTO_STYLE, AutoStyle.SOFT.name)) {
            AutoStyle.FLIP.name -> AutoStyle.FLIP
            else -> AutoStyle.SOFT
        }
        set(value) {
            prefs.edit().putString(KEY_AUTO_STYLE, value.name).apply()
        }

    var autoStrength: Int
        get() = prefs.getInt(KEY_AUTO_STRENGTH, DEFAULT_AUTO_STRENGTH).coerceIn(0, 100)
        set(value) {
            prefs.edit().putInt(KEY_AUTO_STRENGTH, value.coerceIn(0, 100)).apply()
        }

    var lastUpdateCheckTimestampMs: Long
        get() = prefs.getLong(KEY_LAST_UPDATE_CHECK_MS, 0L)
        set(value) {
            prefs.edit().putLong(KEY_LAST_UPDATE_CHECK_MS, value).apply()
        }

    fun shouldRunAutomaticUpdateCheck(nowMs: Long = System.currentTimeMillis()): Boolean {
        val last = lastUpdateCheckTimestampMs
        return last == 0L || (nowMs - last) >= AUTO_UPDATE_INTERVAL_MS
    }

    companion object {
        private const val PREFS_NAME = "dayfall_prefs"
        private const val KEY_MODE = "wallpaper_mode"
        private const val KEY_AUTO_SOURCE_IS_DARK = "auto_source_is_dark"
        private const val KEY_AUTO_STYLE = "auto_style"
        private const val KEY_AUTO_STRENGTH = "auto_strength"
        private const val KEY_LAST_UPDATE_CHECK_MS = "last_update_check_ms"

        const val DEFAULT_AUTO_STRENGTH = 80
        private const val AUTO_UPDATE_INTERVAL_MS = 24L * 60L * 60L * 1000L
    }
}
