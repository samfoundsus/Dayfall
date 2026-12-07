package com.samfoundsus.dayfall.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import androidx.annotation.DrawableRes
import androidx.annotation.RequiresApi
import androidx.exifinterface.media.ExifInterface
import com.example.R
import com.samfoundsus.dayfall.imagegen.OklabRemapper
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class AutoSourceSaveResult(
    val success: Boolean,
    val sourceIsDark: Boolean = false,
)

enum class ImageLoadFailureReason {
    TOO_LARGE,
    UNSUPPORTED_FORMAT,
    READ_ERROR,
}

sealed interface ImageLoadResult {
    data class Success(val bitmap: Bitmap) : ImageLoadResult
    data class Failure(val reason: ImageLoadFailureReason) : ImageLoadResult
}

/**
 * Provides light and dark wallpaper bitmaps for Dayfall, backed by user-cropped JPEGs
 * stored in internal app storage (`light.jpg` / `dark.jpg`) and small preview thumbnails
 * (`light_thumb.jpg` / `dark_thumb.jpg`), with fallback to Phase 1 bundled placeholders.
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

    fun getThumbnailFile(isDark: Boolean): File {
        val fileName = if (isDark) DARK_THUMB_FILE_NAME else LIGHT_THUMB_FILE_NAME
        return File(context.filesDir, fileName)
    }

    fun getAutoSourceFile(): File = File(context.filesDir, SOURCE_FILE_NAME)

    fun hasAutoSource(): Boolean {
        val file = getAutoSourceFile()
        return file.exists() && file.length() > 0L
    }

    fun hasCustomWallpaper(isDark: Boolean): Boolean {
        val file = getWallpaperFile(isDark)
        return file.exists() && file.length() > 0L
    }

    /**
     * Returns a lightweight stamp representing the on-disk state of the active wallpaper file,
     * allowing the separate `:wallpaper` process to detect updates even after process restarts.
     */
    fun getWallpaperFileStamp(isDark: Boolean): Long {
        val file = getWallpaperFile(isDark)
        if (!file.exists()) return 0L
        return (file.lastModified() * 31L) xor file.length()
    }

    /**
     * Decodes the active wallpaper for [isDark] at exact target screen size using [inSampleSize]
     * followed by a single downscale pass if still oversized. Loads the saved JPEG from internal
     * storage if present, otherwise falls back to the Phase 1 placeholder drawable.
     */
    fun getImage(
        isDark: Boolean,
        targetWidth: Int = getScreenSize().first,
        targetHeight: Int = getScreenSize().second,
    ): Bitmap? {
        val safeWidth = targetWidth.coerceAtLeast(1)
        val safeHeight = targetHeight.coerceAtLeast(1)

        val customFile = getWallpaperFile(isDark)
        val rawBitmap = if (customFile.exists() && customFile.length() > 0L) {
            decodeFileDownsampled(customFile, safeWidth, safeHeight)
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
     * Loads a small preview thumbnail (max 512 px on the long side) for the Compose UI so full-size
     * screen bitmaps are never held in UI state.
     */
    fun getThumbnail(isDark: Boolean): Bitmap? {
        val thumbFile = getThumbnailFile(isDark)
        if (thumbFile.exists() && thumbFile.length() > 0L) {
            decodeFileWithinMaxDim(thumbFile, THUMBNAIL_MAX_DIM)?.let { thumb ->
                Log.d(
                    LOG_TAG,
                    "Loaded ${modeName(isDark)} thumbnail: ${thumb.width}x${thumb.height}, ${thumb.byteCount} bytes",
                )
                return thumb
            }
        }

        val customFile = getWallpaperFile(isDark)
        if (customFile.exists() && customFile.length() > 0L) {
            decodeFileWithinMaxDim(customFile, THUMBNAIL_MAX_DIM)?.let { generated ->
                writeThumbnailFile(isDark, generated)
                Log.d(
                    LOG_TAG,
                    "Loaded ${modeName(isDark)} thumbnail: ${generated.width}x${generated.height}, ${generated.byteCount} bytes",
                )
                return generated
            }
        }

        val placeholder = decodeResourceWithinMaxDim(getPlaceholderResource(isDark), THUMBNAIL_MAX_DIM)
        if (placeholder != null) {
            Log.d(
                LOG_TAG,
                "Loaded ${modeName(isDark)} thumbnail: ${placeholder.width}x${placeholder.height}, ${placeholder.byteCount} bytes",
            )
        }
        return placeholder
    }

    /**
     * Decodes a picked image URI on a background thread (max ~2x screen size, ARGB_8888).
     * Uses [ImageDecoder] on API 28+ for HEIC/WebP and automatic EXIF rotation, and two-stream
     * [BitmapFactory] + AndroidX [ExifInterface] below API 28. Retries once with doubled sample
     * size on [OutOfMemoryError].
     */
    fun decodeUriForCrop(uri: Uri): ImageLoadResult {
        val (screenW, screenH) = getScreenSize()
        val maxTargetDim = (max(screenW, screenH) * 2).coerceAtLeast(1)

        var lastOom: OutOfMemoryError? = null
        for (sampleMultiplier in intArrayOf(1, 2)) {
            try {
                val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    decodeUriWithImageDecoder(uri, maxTargetDim, sampleMultiplier)
                } else {
                    decodeUriWithBitmapFactory(uri, maxTargetDim, sampleMultiplier)
                }
                if (bitmap == null) {
                    val ex = IllegalArgumentException("Decoder returned null bitmap")
                    Log.e(LOG_TAG, "Image load failed: $uri", ex)
                    return ImageLoadResult.Failure(ImageLoadFailureReason.UNSUPPORTED_FORMAT)
                }
                Log.d(
                    LOG_TAG,
                    "Loaded crop source bitmap: ${bitmap.width}x${bitmap.height}, ${bitmap.byteCount} bytes",
                )
                return ImageLoadResult.Success(bitmap)
            } catch (oom: OutOfMemoryError) {
                lastOom = oom
                Log.e(LOG_TAG, "Image load failed (OOM, multiplier=$sampleMultiplier): $uri", oom)
            } catch (e: Exception) {
                Log.e(LOG_TAG, "Image load failed: $uri", e)
                val reason = classifyException(e)
                return ImageLoadResult.Failure(reason)
            }
        }

        Log.e(LOG_TAG, "Image load failed: $uri", lastOom)
        return ImageLoadResult.Failure(ImageLoadFailureReason.TOO_LARGE)
    }

    /**
     * Renders [sourceCropRect] from [sourceBitmap] at exact device screen resolution, writes it
     * atomically via `light.tmp` / `dark.tmp` -> `light.jpg` / `dark.jpg` (JPEG quality 95),
     * generates a small `<= 512 px` preview thumbnail, and broadcasts an explicit package-scoped
     * reload intent to the `:wallpaper` process.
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

        val outputBitmap = try {
            Bitmap.createBitmap(outputWidth, outputHeight, Bitmap.Config.ARGB_8888)
        } catch (oom: OutOfMemoryError) {
            Log.e(LOG_TAG, "Failed to allocate screen-resolution crop bitmap", oom)
            return false
        }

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
            val tempFile = File(context.filesDir, if (isDark) DARK_TEMP_FILE_NAME else LIGHT_TEMP_FILE_NAME)
            val savedMain = writeJpegAtomically(outputBitmap, tempFile, targetFile, JPEG_QUALITY)
            if (!savedMain) {
                return false
            }

            // Generate and save the small UI thumbnail before releasing outputBitmap.
            val thumbBitmap = createThumbnailCopy(outputBitmap, THUMBNAIL_MAX_DIM)
            try {
                writeThumbnailFile(isDark, thumbBitmap)
            } finally {
                if (thumbBitmap != outputBitmap && !thumbBitmap.isRecycled) {
                    thumbBitmap.recycle()
                }
            }

            sendWallpaperUpdatedBroadcast(isDark)
            true
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Failed to save cropped wallpaper", e)
            false
        } catch (oom: OutOfMemoryError) {
            Log.e(LOG_TAG, "OOM while saving cropped wallpaper", oom)
            false
        } finally {
            if (!outputBitmap.isRecycled) {
                outputBitmap.recycle()
            }
        }
    }

    /**
     * One-image auto mode: renders [sourceCropRect] at screen resolution, saves it as `source.jpg`,
     * detects light vs dark via mean Oklab L, saves it into its own slot (`light.jpg` or `dark.jpg`),
     * generates and saves the opposite slot via [OklabRemapper], writes both thumbnails, and
     * broadcasts reload. Releases all full-resolution bitmaps before returning.
     */
    fun saveAutoSourceWallpaper(
        sourceBitmap: Bitmap,
        sourceCropRect: RectF,
        style: AutoStyle,
        strength: Int,
    ): AutoSourceSaveResult {
        if (sourceBitmap.isRecycled || sourceCropRect.width() <= 0f || sourceCropRect.height() <= 0f) {
            return AutoSourceSaveResult(success = false)
        }

        val (screenWidth, screenHeight) = getScreenSize()
        val outputWidth = screenWidth.coerceAtLeast(1)
        val outputHeight = screenHeight.coerceAtLeast(1)

        val croppedBitmap = try {
            Bitmap.createBitmap(outputWidth, outputHeight, Bitmap.Config.ARGB_8888)
        } catch (oom: OutOfMemoryError) {
            Log.e(LOG_TAG, "Failed to allocate screen-resolution source bitmap", oom)
            return AutoSourceSaveResult(success = false)
        }

        var generatedBitmap: Bitmap? = null
        return try {
            val canvas = Canvas(croppedBitmap)
            val matrix = computeCropOutputMatrix(
                sourceCropRect = sourceCropRect,
                outputWidth = outputWidth,
                outputHeight = outputHeight,
            )
            val paint = Paint(
                Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG
            )
            canvas.drawBitmap(sourceBitmap, matrix, paint)

            val sourceIsLight = OklabRemapper.detectIsLightSource(croppedBitmap)
            val sourceIsDark = !sourceIsLight

            // 1. Save canonical source.jpg at screen resolution.
            val sourceSaved = writeJpegAtomically(
                bitmap = croppedBitmap,
                tempFile = File(context.filesDir, SOURCE_TEMP_FILE_NAME),
                targetFile = getAutoSourceFile(),
                quality = JPEG_QUALITY,
            )
            if (!sourceSaved) return AutoSourceSaveResult(success = false)

            // 2. Save the source into its detected slot (light.jpg or dark.jpg) + thumbnail.
            val ownTarget = getWallpaperFile(sourceIsDark)
            val ownTemp = File(context.filesDir, if (sourceIsDark) DARK_TEMP_FILE_NAME else LIGHT_TEMP_FILE_NAME)
            if (!writeJpegAtomically(croppedBitmap, ownTemp, ownTarget, JPEG_QUALITY)) {
                return AutoSourceSaveResult(success = false)
            }
            saveThumbnailFromBitmap(sourceIsDark, croppedBitmap)

            // 3. Generate the opposite slot from the cropped bitmap + thumbnail.
            val generatedIsDark = !sourceIsDark
            generatedBitmap = OklabRemapper.remapBitmap(
                source = croppedBitmap,
                toDark = generatedIsDark,
                flip = (style == AutoStyle.FLIP),
                strength = strength.toFloat(),
            )
            val genTarget = getWallpaperFile(generatedIsDark)
            val genTemp = File(context.filesDir, if (generatedIsDark) DARK_TEMP_FILE_NAME else LIGHT_TEMP_FILE_NAME)
            if (!writeJpegAtomically(generatedBitmap, genTemp, genTarget, JPEG_QUALITY)) {
                return AutoSourceSaveResult(success = false)
            }
            saveThumbnailFromBitmap(generatedIsDark, generatedBitmap)

            sendWallpaperUpdatedBroadcast(generatedIsDark)
            AutoSourceSaveResult(success = true, sourceIsDark = sourceIsDark)
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Failed saving auto-mode wallpapers", e)
            AutoSourceSaveResult(success = false)
        } catch (oom: OutOfMemoryError) {
            Log.e(LOG_TAG, "OOM saving auto-mode wallpapers", oom)
            AutoSourceSaveResult(success = false)
        } finally {
            if (generatedBitmap != null && !generatedBitmap.isRecycled) {
                generatedBitmap.recycle()
            }
            if (!croppedBitmap.isRecycled) {
                croppedBitmap.recycle()
            }
        }
    }

    /**
     * Loads a small ~360 px wide copy of `source.jpg` for instant live preview remapping
     * while the user adjusts Style or Strength.
     */
    fun loadAutoSourcePreviewCopy(): Bitmap? {
        val sourceFile = getAutoSourceFile()
        if (!sourceFile.exists() || sourceFile.length() <= 0L) return null

        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeFile(sourceFile.absolutePath, boundsOptions)
        if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) return null

        val targetHeight = (
            (boundsOptions.outHeight.toFloat() / boundsOptions.outWidth.toFloat()) *
                AUTO_PREVIEW_WIDTH_PX
            ).roundToInt().coerceAtLeast(1)

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(
                sourceWidth = boundsOptions.outWidth,
                sourceHeight = boundsOptions.outHeight,
                targetWidth = AUTO_PREVIEW_WIDTH_PX,
                targetHeight = targetHeight,
            )
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val decoded = BitmapFactory.decodeFile(sourceFile.absolutePath, decodeOptions) ?: return null
        if (decoded.width <= AUTO_PREVIEW_WIDTH_PX) {
            return decoded
        }
        val scaledHeight = (
            (decoded.height.toFloat() / decoded.width.toFloat()) * AUTO_PREVIEW_WIDTH_PX
            ).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(decoded, AUTO_PREVIEW_WIDTH_PX, scaledHeight, true)
        if (scaled != decoded) {
            decoded.recycle()
        }
        return scaled
    }

    /**
     * Renders the full-resolution generated counterpart from `source.jpg` for [style] and [strength],
     * saves it into the generated slot plus its thumbnail, releases both full-res bitmaps, and
     * broadcasts reload to `:wallpaper`.
     */
    fun regenerateAutoCounterpart(
        sourceIsDark: Boolean,
        style: AutoStyle,
        strength: Int,
    ): Boolean {
        val sourceFile = getAutoSourceFile()
        if (!sourceFile.exists() || sourceFile.length() <= 0L) return false

        val (screenWidth, screenHeight) = getScreenSize()
        val sourceBitmap = decodeFileDownsampled(
            file = sourceFile,
            targetWidth = screenWidth.coerceAtLeast(1),
            targetHeight = screenHeight.coerceAtLeast(1),
        ) ?: return false

        var generatedBitmap: Bitmap? = null
        return try {
            val generatedIsDark = !sourceIsDark
            generatedBitmap = OklabRemapper.remapBitmap(
                source = sourceBitmap,
                toDark = generatedIsDark,
                flip = (style == AutoStyle.FLIP),
                strength = strength.toFloat(),
            )

            val targetFile = getWallpaperFile(generatedIsDark)
            val tempFile = File(context.filesDir, if (generatedIsDark) DARK_TEMP_FILE_NAME else LIGHT_TEMP_FILE_NAME)
            val saved = writeJpegAtomically(generatedBitmap, tempFile, targetFile, JPEG_QUALITY)
            if (!saved) return false

            saveThumbnailFromBitmap(generatedIsDark, generatedBitmap)
            sendWallpaperUpdatedBroadcast(generatedIsDark)
            true
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Failed regenerating auto counterpart", e)
            false
        } catch (oom: OutOfMemoryError) {
            Log.e(LOG_TAG, "OOM regenerating auto counterpart", oom)
            false
        } finally {
            if (generatedBitmap != null && !generatedBitmap.isRecycled) {
                generatedBitmap.recycle()
            }
            if (!sourceBitmap.isRecycled) {
                sourceBitmap.recycle()
            }
        }
    }

    /**
     * Deletes the saved custom image and its thumbnail for [isDark] so Dayfall reverts to its
     * placeholder, then broadcasts an explicit reload intent to the `:wallpaper` process.
     */
    fun resetWallpaper(isDark: Boolean): Boolean {
        val file = getWallpaperFile(isDark)
        val thumbFile = getThumbnailFile(isDark)
        val existed = file.exists() || thumbFile.exists()
        val deletedMain = !file.exists() || file.delete()
        if (thumbFile.exists()) {
            thumbFile.delete()
        }
        if (deletedMain && existed) {
            sendWallpaperUpdatedBroadcast(isDark)
        }
        return deletedMain
    }

    /**
     * Clears `source.jpg`, `light.jpg`, `dark.jpg`, and both thumbnails (used when resetting
     * in one-image mode) and broadcasts reload to `:wallpaper`.
     */
    fun resetAllWallpapers(): Boolean {
        val files = listOf(
            getAutoSourceFile(),
            getWallpaperFile(isDark = false),
            getWallpaperFile(isDark = true),
            getThumbnailFile(isDark = false),
            getThumbnailFile(isDark = true),
        )
        var anyExisted = false
        var allDeleted = true
        files.forEach { file ->
            if (file.exists()) {
                anyExisted = true
                if (!file.delete()) {
                    allDeleted = false
                }
            }
        }
        if (anyExisted) {
            sendWallpaperUpdatedBroadcast(isDark = false)
        }
        return allDeleted
    }

    private fun saveThumbnailFromBitmap(isDark: Boolean, fullBitmap: Bitmap) {
        val thumbBitmap = createThumbnailCopy(fullBitmap, THUMBNAIL_MAX_DIM)
        try {
            writeThumbnailFile(isDark, thumbBitmap)
        } finally {
            if (thumbBitmap != fullBitmap && !thumbBitmap.isRecycled) {
                thumbBitmap.recycle()
            }
        }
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

    private fun sendWallpaperUpdatedBroadcast(isDark: Boolean) {
        val intent = Intent(ACTION_WALLPAPER_UPDATED).apply {
            setPackage(context.packageName)
            putExtra(EXTRA_IS_DARK, isDark)
        }
        context.sendBroadcast(intent)
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun decodeUriWithImageDecoder(
        uri: Uri,
        maxTargetDim: Int,
        sampleMultiplier: Int,
    ): Bitmap {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val effectiveMax = (maxTargetDim / sampleMultiplier).coerceAtLeast(1)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            // Software allocator is required because CropScreen renders onto a software Canvas on save.
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val srcW = info.size.width
            val srcH = info.size.height
            val longSide = max(srcW, srcH)
            if (longSide > effectiveMax) {
                val scale = effectiveMax.toFloat() / longSide.toFloat()
                val targetW = (srcW * scale).roundToInt().coerceAtLeast(1)
                val targetH = (srcH * scale).roundToInt().coerceAtLeast(1)
                decoder.setTargetSize(targetW, targetH)
            } else if (sampleMultiplier > 1) {
                decoder.setTargetSampleSize(sampleMultiplier)
            }
        }
    }

    private fun decodeUriWithBitmapFactory(
        uri: Uri,
        maxTargetDim: Int,
        sampleMultiplier: Int,
    ): Bitmap? {
        val resolver = context.contentResolver

        // Stream 1: read image bounds only.
        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        val openedBounds = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
            true
        } ?: false
        if (!openedBounds) {
            throw IOException("ContentResolver returned null InputStream for bounds")
        }
        if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
            return null
        }

        val baseSample = calculateSampleSizeForMaxDim(
            sourceWidth = boundsOptions.outWidth,
            sourceHeight = boundsOptions.outHeight,
            maxDim = maxTargetDim,
        )
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = (baseSample * sampleMultiplier).coerceAtLeast(1)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        // Stream 2: fresh stream to decode pixels.
        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        } ?: return null

        // Stream 3: fresh stream for AndroidX ExifInterface orientation.
        val orientation = readExifOrientation(uri)
        return applyExifOrientation(decoded, orientation)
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

    private fun classifyException(e: Exception): ImageLoadFailureReason {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && e is ImageDecoder.DecodeException) {
            return when (e.error) {
                ImageDecoder.DecodeException.SOURCE_EXCEPTION -> ImageLoadFailureReason.READ_ERROR
                else -> ImageLoadFailureReason.UNSUPPORTED_FORMAT
            }
        }
        return when (e) {
            is IllegalArgumentException -> ImageLoadFailureReason.UNSUPPORTED_FORMAT
            is SecurityException, is IOException -> ImageLoadFailureReason.READ_ERROR
            else -> ImageLoadFailureReason.READ_ERROR
        }
    }

    private fun writeThumbnailFile(isDark: Boolean, bitmap: Bitmap) {
        val target = getThumbnailFile(isDark)
        val temp = File(context.filesDir, if (isDark) DARK_THUMB_TEMP_FILE_NAME else LIGHT_THUMB_TEMP_FILE_NAME)
        writeJpegAtomically(bitmap, temp, target, THUMBNAIL_JPEG_QUALITY)
    }

    private fun writeJpegAtomically(
        bitmap: Bitmap,
        tempFile: File,
        targetFile: File,
        quality: Int,
    ): Boolean {
        return try {
            FileOutputStream(tempFile).use { out ->
                val compressed = bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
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
            if (!renamed) {
                tempFile.delete()
            }
            renamed
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Failed writing ${targetFile.name}", e)
            tempFile.delete()
            false
        }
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

    private fun decodeFileWithinMaxDim(file: File, maxDim: Int): Bitmap? {
        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeFile(file.absolutePath, boundsOptions)
        if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
            return null
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = calculateSampleSizeForMaxDim(
                sourceWidth = boundsOptions.outWidth,
                sourceHeight = boundsOptions.outHeight,
                maxDim = maxDim,
            )
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOptions) ?: return null
        return scaleDownWithinMaxDim(decoded, maxDim)
    }

    private fun decodeResourceWithinMaxDim(@DrawableRes resId: Int, maxDim: Int): Bitmap? {
        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
            inScaled = false
        }
        BitmapFactory.decodeResource(context.resources, resId, boundsOptions)
        if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
            return null
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = calculateSampleSizeForMaxDim(
                sourceWidth = boundsOptions.outWidth,
                sourceHeight = boundsOptions.outHeight,
                maxDim = maxDim,
            )
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeResource(context.resources, resId, decodeOptions) ?: return null
        return scaleDownWithinMaxDim(decoded, maxDim)
    }

    /**
     * Scales [bitmap] down in a single pass if both dimensions still exceed the target center-crop
     * fill dimensions, recycling the intermediate copy immediately. Never upscales.
     */
    private fun scaleDownToFillTarget(bitmap: Bitmap, targetWidth: Int, targetHeight: Int): Bitmap {
        val scale = max(
            targetWidth.toFloat() / bitmap.width.toFloat(),
            targetHeight.toFloat() / bitmap.height.toFloat(),
        )
        if (scale >= 0.98f) {
            return bitmap
        }
        val scaledWidth = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val scaledHeight = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, scaledWidth, scaledHeight, true)
        if (scaled != bitmap) {
            bitmap.recycle()
        }
        return scaled
    }

    private fun scaleDownWithinMaxDim(bitmap: Bitmap, maxDim: Int): Bitmap {
        val longSide = max(bitmap.width, bitmap.height)
        if (longSide <= maxDim) {
            return bitmap
        }
        val scale = maxDim.toFloat() / longSide.toFloat()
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
        if (longSide <= maxDim) {
            return bitmap
        }
        val scale = maxDim.toFloat() / longSide.toFloat()
        val scaledWidth = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val scaledHeight = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, scaledWidth, scaledHeight, true)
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
        const val LOG_TAG = "Dayfall"
        const val ACTION_WALLPAPER_UPDATED = "com.samfoundsus.dayfall.ACTION_WALLPAPER_UPDATED"
        const val EXTRA_IS_DARK = "extra_is_dark"

        const val LIGHT_FILE_NAME = "light.jpg"
        const val DARK_FILE_NAME = "dark.jpg"
        const val SOURCE_FILE_NAME = "source.jpg"
        const val LIGHT_TEMP_FILE_NAME = "light.tmp"
        const val DARK_TEMP_FILE_NAME = "dark.tmp"
        const val SOURCE_TEMP_FILE_NAME = "source.tmp"
        const val LIGHT_THUMB_FILE_NAME = "light_thumb.jpg"
        const val DARK_THUMB_FILE_NAME = "dark_thumb.jpg"
        private const val LIGHT_THUMB_TEMP_FILE_NAME = "light_thumb.tmp"
        private const val DARK_THUMB_TEMP_FILE_NAME = "dark_thumb.tmp"

        private const val JPEG_QUALITY = 95
        private const val THUMBNAIL_JPEG_QUALITY = 85
        const val THUMBNAIL_MAX_DIM = 512
        private const val AUTO_PREVIEW_WIDTH_PX = 360

        private fun modeName(isDark: Boolean): String = if (isDark) "dark" else "light"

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
         * Returns the smallest power-of-two sample size so that the longest decoded side is
         * less than or equal to [maxDim].
         */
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
