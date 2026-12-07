package com.samfoundsus.dayfall.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.annotation.DrawableRes
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

/**
 * Provides light and dark wallpaper bitmaps for Dayfall, backed by user-cropped JPEGs
 * stored in internal app storage (`light.jpg` / `dark.jpg`) with fallback to Phase 1
 * bundled placeholder drawables.
 *
 * TODO(Phase 3): Support auto-generated light/dark counterpart images from a single photo.
 * TODO(Phase 4): Apply optional blur transform before returning the decoded bitmap.
 * TODO(Phase 6): Resolve the currently active wallpaper pair from the saved pairs library.
 */
class WallpaperRepository(private val context: Context) {

    @DrawableRes
    fun getPlaceholderResource(isDark: Boolean): Int {
        return if (isDark) {
            R.drawable.img_wallpaper_dark_1796614078647
        } else {
            R.drawable.img_wallpaper_light_1796614077937
        }
    }

    fun getWallpaperFile(isDark: Boolean): File {
        val fileName = if (isDark) DARK_FILE_NAME else LIGHT_FILE_NAME
        return File(context.filesDir, fileName)
    }

    fun hasCustomWallpaper(isDark: Boolean): Boolean {
        val file = getWallpaperFile(isDark)
        return file.exists() && file.length() > 0L
    }

    /**
     * Decodes the active wallpaper for [isDark], downsampled via [BitmapFactory.Options.inSampleSize]
     * to fit the target dimensions. Loads the user-saved JPEG if present, otherwise falls back
     * to the built-in placeholder drawable.
     */
    fun getImage(
        isDark: Boolean,
        targetWidth: Int = getScreenSize().first,
        targetHeight: Int = getScreenSize().second,
    ): Bitmap? {
        val safeWidth = targetWidth.coerceAtLeast(1)
        val safeHeight = targetHeight.coerceAtLeast(1)

        val customFile = getWallpaperFile(isDark)
        if (customFile.exists() && customFile.length() > 0L) {
            decodeFileDownsampled(customFile, safeWidth, safeHeight)?.let { return it }
        }

        return decodeResourceDownsampled(
            resId = getPlaceholderResource(isDark),
            targetWidth = safeWidth,
            targetHeight = safeHeight,
        )
    }

    /**
     * Decodes an image from a transient Photo Picker [uri] downsampled for interactive cropping,
     * applying EXIF orientation so portrait photos display upright. Never retains the URI.
     */
    fun decodeUriForCrop(uri: Uri, maxDimension: Int = MAX_CROP_DECODE_DIMENSION): Bitmap? {
        val resolver = context.contentResolver
        val orientation = readExifOrientation(uri)

        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        try {
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            } ?: return null
        } catch (_: Exception) {
            return null
        }

        if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
            return null
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(
                sourceWidth = boundsOptions.outWidth,
                sourceHeight = boundsOptions.outHeight,
                targetWidth = maxDimension,
                targetHeight = maxDimension,
            )
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val decoded = try {
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            }
        } catch (_: Exception) {
            null
        } ?: return null

        return applyExifOrientation(decoded, orientation)
    }

    /**
     * Renders [sourceCropRect] from [sourceBitmap] at the device's screen resolution and writes
     * it atomically as `light.jpg` or `dark.jpg` (JPEG quality 95) in internal storage.
     * Signals any running live wallpaper engine to reload immediately.
     */
    fun saveCroppedWallpaper(
        isDark: Boolean,
        sourceBitmap: Bitmap,
        sourceCropRect: RectF,
    ): Boolean {
        if (sourceBitmap.isRecycled || sourceCropRect.width() <= 0f || sourceCropRect.height() <= 0f) {
            return false
        }

        val (screenWidth, screenHeight) = getScreenSize()
        val outputWidth = screenWidth.coerceAtLeast(1)
        val outputHeight = screenHeight.coerceAtLeast(1)

        val outputBitmap = Bitmap.createBitmap(outputWidth, outputHeight, Bitmap.Config.ARGB_8888)
        return try {
            val canvas = Canvas(outputBitmap)
            val matrix = computeCropOutputMatrix(
                sourceCropRect = sourceCropRect,
                outputWidth = outputWidth,
                outputHeight = outputHeight,
            )
            val paint = Paint(
                Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG
            )
            canvas.drawBitmap(sourceBitmap, matrix, paint)

            val targetFile = getWallpaperFile(isDark)
            val tempFile = File(context.filesDir, "${targetFile.name}.tmp")
            FileOutputStream(tempFile).use { out ->
                val compressed = outputBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                out.flush()
                if (!compressed) {
                    tempFile.delete()
                    return false
                }
            }

            if (targetFile.exists()) {
                targetFile.delete()
            }
            val renamed = tempFile.renameTo(targetFile)
            if (renamed) {
                notifyWallpapersChanged()
            } else {
                tempFile.delete()
            }
            renamed
        } catch (_: Exception) {
            false
        } finally {
            outputBitmap.recycle()
        }
    }

    /**
     * Deletes the saved custom image for [isDark] so Dayfall reverts to its placeholder,
     * and notifies any active live wallpaper engine to reload.
     */
    fun resetWallpaper(isDark: Boolean): Boolean {
        val file = getWallpaperFile(isDark)
        val existed = file.exists()
        val deleted = !existed || file.delete()
        if (deleted && existed) {
            notifyWallpapersChanged()
        }
        return deleted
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

    private fun decodeFileDownsampled(file: File, targetWidth: Int, targetHeight: Int): Bitmap? {
        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeFile(file.absolutePath, boundsOptions)
        if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
            return null
        }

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
        if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
            return null
        }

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

    private fun readExifOrientation(uri: Uri): Int {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }

        return try {
            val transformed = Bitmap.createBitmap(
                bitmap,
                0,
                0,
                bitmap.width,
                bitmap.height,
                matrix,
                true,
            )
            if (transformed != bitmap) {
                bitmap.recycle()
            }
            transformed
        } catch (_: Exception) {
            bitmap
        }
    }

    companion object {
        const val LIGHT_FILE_NAME = "light.jpg"
        const val DARK_FILE_NAME = "dark.jpg"
        private const val JPEG_QUALITY = 95
        private const val MAX_CROP_DECODE_DIMENSION = 2048

        private val _wallpaperVersion = MutableStateFlow(0L)

        /**
         * Monotonic counter incremented whenever a custom wallpaper is saved or reset.
         * Observed by [com.samfoundsus.dayfall.service.DayfallWallpaperService] to reload live.
         */
        val wallpaperVersion: StateFlow<Long> = _wallpaperVersion.asStateFlow()

        internal fun notifyWallpapersChanged() {
            _wallpaperVersion.update { it + 1L }
        }

        /**
         * Returns the largest power-of-two sample size that keeps both decoded dimensions
         * greater than or equal to the requested target size, avoiding blurry center-crop upscaling.
         */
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

        /**
         * Computes a uniform-scale matrix that maps [sourceCropRect] onto [outputWidth] x [outputHeight]
         * without distorting aspect ratio if the device display ratio differs slightly from 9:19.5.
         */
        internal fun computeCropOutputMatrix(
            sourceCropRect: RectF,
            outputWidth: Int,
            outputHeight: Int,
        ): Matrix {
            val scale = max(
                outputWidth.toFloat() / sourceCropRect.width(),
                outputHeight.toFloat() / sourceCropRect.height(),
            )
            return Matrix().apply {
                postTranslate(-sourceCropRect.centerX(), -sourceCropRect.centerY())
                postScale(scale, scale)
                postTranslate(outputWidth * 0.5f, outputHeight * 0.5f)
            }
        }
    }
}
