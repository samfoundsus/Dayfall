package com.samfoundsus.dayfall.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import androidx.annotation.DrawableRes
import com.example.R
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

sealed interface LiveSlotCommit {
    data class RenderedBitmap(val bitmap: Bitmap) : LiveSlotCommit
    data object UsePlaceholder : LiveSlotCommit
}

/**
 * Owns the LIVE wallpaper files (`light.jpg`, `dark.jpg`, and their thumbnails) in internal
 * storage. Read by the `:wallpaper` service and written ONLY by the Apply / Set wallpaper action.
 * Never reads the `draft/` directory or draft settings.
 */
class LiveWallpaperStore(private val context: Context) {

    @DrawableRes
    fun getPlaceholderResource(isDark: Boolean): Int {
        return if (isDark) {
            R.drawable.img_wallpaper_dark_1796614078647
        } else {
            R.drawable.img_wallpaper_light_1796614077937
        }
    }

    fun getLiveFile(isDark: Boolean): File {
        val name = if (isDark) DARK_FILE_NAME else LIGHT_FILE_NAME
        return File(context.filesDir, name)
    }

    fun getLiveThumbnailFile(isDark: Boolean): File {
        val name = if (isDark) DARK_THUMB_FILE_NAME else LIGHT_THUMB_FILE_NAME
        return File(context.filesDir, name)
    }

    fun hasLiveWallpaper(isDark: Boolean): Boolean {
        val file = getLiveFile(isDark)
        return file.exists() && file.length() > 0L
    }

    fun getLiveAccentsFile(): File = File(context.filesDir, LIVE_ACCENTS_FILE_NAME)

    fun getLiveAccentArgb(isDark: Boolean): Int? {
        val file = getLiveAccentsFile()
        if (!file.exists() || file.length() == 0L) return null
        val key = if (isDark) "dark=" else "light="
        return try {
            val line = file.readLines().firstOrNull { it.startsWith(key) } ?: return null
            val raw = line.substring(key.length).trim()
            if (raw.isEmpty() || raw.equals(ACCENT_AUTO_VALUE, ignoreCase = true)) {
                null
            } else {
                val parsed = raw.removePrefix("#").toLong(16).toInt()
                AccentColors.opaqueArgb(parsed)
            }
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Failed reading live accent for ${modeName(isDark)}", e)
            null
        }
    }

    fun isLiveParallaxEnabled(): Boolean {
        val file = getLiveAccentsFile()
        if (!file.exists() || file.length() == 0L) return false
        return try {
            val line = file.readLines().firstOrNull { it.startsWith(PARALLAX_KEY_PREFIX) } ?: return false
            line.substring(PARALLAX_KEY_PREFIX.length).trim().equals("true", ignoreCase = true)
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Failed reading live parallax flag", e)
            false
        }
    }

    fun getLiveFileStamp(isDark: Boolean): Long {
        val file = getLiveFile(isDark)
        val filePart = if (!file.exists()) 0L else (file.lastModified() * 31L) xor file.length()
        val accentPart = (getLiveAccentArgb(isDark)?.toLong() ?: -1L) * 131L
        val parallaxPart = if (isLiveParallaxEnabled()) 1_000_003L else 0L
        return filePart xor accentPart xor parallaxPart
    }

    /**
     * Decodes the live wallpaper for [isDark] at exact target screen size using [inSampleSize]
     * followed by a single downscale pass if still oversized.
     */
    fun getLiveImage(
        isDark: Boolean,
        targetWidth: Int = getScreenSize().first,
        targetHeight: Int = getScreenSize().second,
    ): Bitmap? {
        val safeWidth = targetWidth.coerceAtLeast(1)
        val safeHeight = targetHeight.coerceAtLeast(1)

        val liveFile = getLiveFile(isDark)
        val rawBitmap = if (liveFile.exists() && liveFile.length() > 0L) {
            decodeFileDownsampled(liveFile, safeWidth, safeHeight)
        } else {
            null
        } ?: decodeResourceDownsampled(
            resId = getPlaceholderResource(isDark),
            targetWidth = safeWidth,
            targetHeight = safeHeight,
        ) ?: return null

        val fitted = scaleDownToFillTarget(rawBitmap, safeWidth, safeHeight)
        Log.d(
            LOG_TAG,
            "Loaded ${modeName(isDark)} bitmap: ${fitted.width}x${fitted.height}, ${fitted.byteCount} bytes",
        )
        return fitted
    }

    /**
     * Atomically writes both Light and Dark live wallpapers via `.tmp` files, renaming BOTH
     * only after both succeed so a failure never leaves a half-updated live wallpaper.
     *
     * Renders Light first and recycles it before rendering Dark so at most one output bitmap
     * exists in memory at a time. Sends the package-scoped reload broadcast ONCE on success.
     */
    fun applyLivePair(
        renderLight: () -> LiveSlotCommit?,
        renderDark: () -> LiveSlotCommit?,
        lightAccentArgb: Int? = null,
        darkAccentArgb: Int? = null,
        parallaxEnabled: Boolean = false,
        sendReloadBroadcast: Boolean = true,
    ): Boolean {
        val lightTmp = File(context.filesDir, LIGHT_TEMP_FILE_NAME)
        val lightThumbTmp = File(context.filesDir, LIGHT_THUMB_TEMP_FILE_NAME)
        val darkTmp = File(context.filesDir, DARK_TEMP_FILE_NAME)
        val darkThumbTmp = File(context.filesDir, DARK_THUMB_TEMP_FILE_NAME)
        val accentsTmp = File(context.filesDir, LIVE_ACCENTS_TEMP_FILE_NAME)

        fun cleanupTemps() {
            lightTmp.delete()
            lightThumbTmp.delete()
            darkTmp.delete()
            darkThumbTmp.delete()
            accentsTmp.delete()
        }

        return try {
            // Stage 1: render & write light.tmp (+ light_thumb.tmp), then release bitmap.
            val lightDelete: Boolean
            when (val lightOut = renderLight()) {
                null -> {
                    cleanupTemps()
                    return false
                }
                LiveSlotCommit.UsePlaceholder -> {
                    lightDelete = true
                }
                is LiveSlotCommit.RenderedBitmap -> {
                    lightDelete = false
                    val ok = writeBitmapAndThumbToTemp(lightOut.bitmap, lightTmp, lightThumbTmp)
                    if (!lightOut.bitmap.isRecycled) lightOut.bitmap.recycle()
                    if (!ok) {
                        cleanupTemps()
                        return false
                    }
                }
            }

            // Stage 2: render & write dark.tmp (+ dark_thumb.tmp), then release bitmap.
            val darkDelete: Boolean
            when (val darkOut = renderDark()) {
                null -> {
                    cleanupTemps()
                    return false
                }
                LiveSlotCommit.UsePlaceholder -> {
                    darkDelete = true
                }
                is LiveSlotCommit.RenderedBitmap -> {
                    darkDelete = false
                    val ok = writeBitmapAndThumbToTemp(darkOut.bitmap, darkTmp, darkThumbTmp)
                    if (!darkOut.bitmap.isRecycled) darkOut.bitmap.recycle()
                    if (!ok) {
                        cleanupTemps()
                        return false
                    }
                }
            }

            // Stage 2b: write live_accents.tmp (accents + parallax flag) before atomic commit.
            if (!writeLiveAccentsFile(accentsTmp, lightAccentArgb, darkAccentArgb, parallaxEnabled)) {
                cleanupTemps()
                return false
            }

            // Stage 3: Both images and accent metadata succeeded — commit atomically.
            val lightFinal = getLiveFile(isDark = false)
            val lightThumbFinal = getLiveThumbnailFile(isDark = false)
            val darkFinal = getLiveFile(isDark = true)
            val darkThumbFinal = getLiveThumbnailFile(isDark = true)
            val accentsFinal = getLiveAccentsFile()

            if (lightDelete) {
                lightFinal.delete()
                lightThumbFinal.delete()
            } else {
                if (!replaceFile(lightTmp, lightFinal)) {
                    cleanupTemps()
                    return false
                }
                replaceFile(lightThumbTmp, lightThumbFinal)
            }

            if (darkDelete) {
                darkFinal.delete()
                darkThumbFinal.delete()
            } else {
                if (!replaceFile(darkTmp, darkFinal)) {
                    cleanupTemps()
                    return false
                }
                replaceFile(darkThumbTmp, darkThumbFinal)
            }

            if (!replaceFile(accentsTmp, accentsFinal)) {
                cleanupTemps()
                return false
            }

            if (sendReloadBroadcast) {
                sendWallpaperUpdatedBroadcast()
            }
            true
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Failed applying live wallpapers", e)
            cleanupTemps()
            false
        } catch (oom: OutOfMemoryError) {
            Log.e(LOG_TAG, "OOM applying live wallpapers", oom)
            cleanupTemps()
            false
        }
    }

    fun sendWallpaperUpdatedBroadcast() {
        val intent = Intent(ACTION_WALLPAPER_UPDATED).apply {
            setPackage(context.packageName)
        }
        context.sendBroadcast(intent)
    }

    fun getScreenSize(): Pair<Int, Int> {
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        if (windowManager != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bounds = windowManager.maximumWindowMetrics.bounds
                if (bounds.width() > 0 && bounds.height() > 0) {
                    return bounds.width() to bounds.height()
                }
            } else {
                val metrics = DisplayMetrics()
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay?.getRealMetrics(metrics)
                if (metrics.widthPixels > 0 && metrics.heightPixels > 0) {
                    return metrics.widthPixels to metrics.heightPixels
                }
            }
        }
        val fallback = context.resources.displayMetrics
        return fallback.widthPixels.coerceAtLeast(1) to fallback.heightPixels.coerceAtLeast(1)
    }

    private fun writeBitmapAndThumbToTemp(
        bitmap: Bitmap,
        mainTmp: File,
        thumbTmp: File,
    ): Boolean {
        if (!writeJpeg(bitmap, mainTmp, JPEG_QUALITY)) return false
        val thumb = createThumbnailCopy(bitmap, THUMBNAIL_MAX_DIM)
        return try {
            writeJpeg(thumb, thumbTmp, THUMBNAIL_JPEG_QUALITY)
        } finally {
            if (thumb != bitmap && !thumb.isRecycled) {
                thumb.recycle()
            }
        }
    }

    private fun writeJpeg(bitmap: Bitmap, file: File, quality: Int): Boolean {
        return try {
            FileOutputStream(file).use { out ->
                val ok = bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
                out.flush()
                ok
            }
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Failed writing ${file.name}", e)
            false
        }
    }

    private fun writeLiveAccentsFile(
        targetFile: File,
        lightAccentArgb: Int?,
        darkAccentArgb: Int?,
        parallaxEnabled: Boolean,
    ): Boolean {
        val lightValue = lightAccentArgb?.let {
            String.format("%08X", AccentColors.opaqueArgb(it))
        } ?: ACCENT_AUTO_VALUE
        val darkValue = darkAccentArgb?.let {
            String.format("%08X", AccentColors.opaqueArgb(it))
        } ?: ACCENT_AUTO_VALUE
        val content = "light=$lightValue\ndark=$darkValue\n$PARALLAX_KEY_PREFIX$parallaxEnabled\n"
        return try {
            targetFile.writeText(content)
            true
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Failed writing ${targetFile.name}", e)
            false
        }
    }

    private fun replaceFile(tempFile: File, targetFile: File): Boolean {
        if (!tempFile.exists()) return false
        if (targetFile.exists()) {
            targetFile.delete()
        }
        return tempFile.renameTo(targetFile)
    }

    private fun decodeFileDownsampled(file: File, targetWidth: Int, targetHeight: Int): Bitmap? {
        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeFile(file.absolutePath, boundsOptions)
        if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) return null

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(
                sourceWidth = boundsOptions.outWidth,
                sourceHeight = boundsOptions.outHeight,
                targetWidth = targetWidth,
                targetHeight = targetHeight,
            )
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(file.absolutePath, decodeOptions)
    }

    private fun decodeResourceDownsampled(
        @DrawableRes resId: Int,
        targetWidth: Int,
        targetHeight: Int,
    ): Bitmap? {
        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
            inScaled = false
        }
        BitmapFactory.decodeResource(context.resources, resId, boundsOptions)
        if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) return null

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(
                sourceWidth = boundsOptions.outWidth,
                sourceHeight = boundsOptions.outHeight,
                targetWidth = targetWidth,
                targetHeight = targetHeight,
            )
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeResource(context.resources, resId, decodeOptions)
    }

    private fun scaleDownToFillTarget(bitmap: Bitmap, targetWidth: Int, targetHeight: Int): Bitmap {
        val scale = max(
            targetWidth.toFloat() / bitmap.width.toFloat(),
            targetHeight.toFloat() / bitmap.height.toFloat(),
        )
        if (scale >= 0.98f) return bitmap

        val scaledWidth = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val scaledHeight = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, scaledWidth, scaledHeight, true)
        if (scaled != bitmap) {
            bitmap.recycle()
        }
        return scaled
    }

    private fun createThumbnailCopy(bitmap: Bitmap, maxDim: Int): Bitmap {
        val longSide = max(bitmap.width, bitmap.height)
        if (longSide <= maxDim) return bitmap
        val scale = maxDim.toFloat() / longSide.toFloat()
        val scaledWidth = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val scaledHeight = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, scaledWidth, scaledHeight, true)
    }

    companion object {
        const val LOG_TAG = "Dayfall"
        const val ACTION_WALLPAPER_UPDATED = "com.samfoundsus.dayfall.ACTION_WALLPAPER_UPDATED"

        const val LIGHT_FILE_NAME = "light.jpg"
        const val DARK_FILE_NAME = "dark.jpg"
        const val LIGHT_TEMP_FILE_NAME = "light.tmp"
        const val DARK_TEMP_FILE_NAME = "dark.tmp"
        const val LIGHT_THUMB_FILE_NAME = "light_thumb.jpg"
        const val DARK_THUMB_FILE_NAME = "dark_thumb.jpg"
        private const val LIGHT_THUMB_TEMP_FILE_NAME = "light_thumb.tmp"
        private const val DARK_THUMB_TEMP_FILE_NAME = "dark_thumb.tmp"
        private const val LIVE_ACCENTS_FILE_NAME = "live_accents.txt"
        private const val LIVE_ACCENTS_TEMP_FILE_NAME = "live_accents.tmp"
        private const val ACCENT_AUTO_VALUE = "auto"
        private const val PARALLAX_KEY_PREFIX = "parallax="

        private const val JPEG_QUALITY = 95
        private const val THUMBNAIL_JPEG_QUALITY = 85
        const val THUMBNAIL_MAX_DIM = 512

        private fun modeName(isDark: Boolean): String = if (isDark) "dark" else "light"

        internal fun calculateInSampleSize(
            sourceWidth: Int,
            sourceHeight: Int,
            targetWidth: Int,
            targetHeight: Int,
        ): Int {
            var inSampleSize = 1
            if (sourceHeight > targetHeight || sourceWidth > targetWidth) {
                val halfHeight = sourceHeight / 2
                val halfWidth = sourceWidth / 2
                while (
                    (halfHeight / inSampleSize) >= targetHeight &&
                    (halfWidth / inSampleSize) >= targetWidth
                ) {
                    inSampleSize *= 2
                }
            }
            return inSampleSize
        }

        internal fun calculateSampleSizeForMaxDim(
            sourceWidth: Int,
            sourceHeight: Int,
            maxDim: Int,
        ): Int {
            val safeMax = maxDim.coerceAtLeast(1)
            val longSide = max(sourceWidth, sourceHeight)
            var inSampleSize = 1
            while ((longSide / inSampleSize) > safeMax) {
                inSampleSize *= 2
            }
            return min(inSampleSize, 64)
        }
    }
}
