package com.samfoundsus.dayfall.imagegen

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Resolution-independent crop rectangle in normalized `[0f..1f]` source coordinates.
 */
data class NormalizedCropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
) {
    fun clamped(): NormalizedCropRect {
        val l = left.coerceIn(0f, 1f)
        val t = top.coerceIn(0f, 1f)
        val r = right.coerceIn(l, 1f)
        val b = bottom.coerceIn(t, 1f)
        if (r - l < 0.001f || b - t < 0.001f) {
            return NormalizedCropRect()
        }
        return NormalizedCropRect(l, t, r, b)
    }

    fun toPixelRect(sourceWidth: Int, sourceHeight: Int): RectF {
        val safe = clamped()
        val w = sourceWidth.toFloat().coerceAtLeast(1f)
        val h = sourceHeight.toFloat().coerceAtLeast(1f)
        return RectF(safe.left * w, safe.top * h, safe.right * w, safe.bottom * h)
    }

    companion object {
        fun fromPixelRect(pixelRect: RectF, sourceWidth: Int, sourceHeight: Int): NormalizedCropRect {
            val w = sourceWidth.toFloat().coerceAtLeast(1f)
            val h = sourceHeight.toFloat().coerceAtLeast(1f)
            return NormalizedCropRect(
                left = pixelRect.left / w,
                top = pixelRect.top / h,
                right = pixelRect.right / w,
                bottom = pixelRect.bottom / h,
            ).clamped()
        }
    }
}

/**
 * Immutable rendering parameters for a single wallpaper slot (Light or Dark).
 */
data class SlotRenderParams(
    val crop: NormalizedCropRect = NormalizedCropRect(),
    val applyOklabRemap: Boolean = false,
    val remapToDark: Boolean = false,
    val remapFlip: Boolean = false,
    val remapStrength: Float = 80f,
    val blur: Float = 0f,
    val dim: Int = 0,
)

/**
 * Shared wallpaper rendering pipeline used for both live previews and full-resolution Apply renders.
 *
 * Pipeline order for every slot:
 *   1. Crop & scale to target dimensions (center-crop preserving aspect ratio)
 *   2. Optional Oklab remap (for Auto slots in one-image mode)
 *   3. Optional blur (0..100, proportional to target width)
 *   4. Optional dim (0..40% black overlay)
 */
object WallpaperPipeline {

    private const val DEFAULT_PHONE_ASPECT = 9f / 19.5f
    const val MAX_DIM_PERCENT = 40

    fun dimAlpha(dimPercent: Int): Int {
        val clamped = dimPercent.coerceIn(0, MAX_DIM_PERCENT)
        return ((clamped / 100f) * 255f).roundToInt().coerceIn(0, 255)
    }

    /**
     * Pure pipeline function shared by preview and full-resolution Apply rendering.
     * Caller owns the returned [Bitmap] and is responsible for recycling it when done.
     * [source] is never recycled by this function.
     */
    fun applyPipeline(
        source: Bitmap,
        params: SlotRenderParams,
        targetWidth: Int,
        targetHeight: Int = (targetWidth / DEFAULT_PHONE_ASPECT).roundToInt().coerceAtLeast(1),
    ): Bitmap {
        val safeW = targetWidth.coerceAtLeast(1)
        val safeH = targetHeight.coerceAtLeast(1)

        // Stage 1: Non-destructive crop rendered into targetWidth x targetHeight.
        var current = renderCroppedBitmap(source, params.crop, safeW, safeH)

        // Stage 2: Oklab remap (for Auto slots in one-image mode).
        if (params.applyOklabRemap) {
            val remapped = OklabRemapper.remapBitmap(
                source = current,
                toDark = params.remapToDark,
                flip = params.remapFlip,
                strength = params.remapStrength,
            )
            if (remapped != current && !current.isRecycled) {
                current.recycle()
            }
            current = remapped
        }

        // Stage 3: Pure Kotlin blur scaled to target width.
        if (params.blur > 0f) {
            val blurred = FastBlur.blurBitmap(current, params.blur)
            if (blurred != current && !current.isRecycled) {
                current.recycle()
            }
            current = blurred
        }

        // Stage 4: Optional black dim overlay (0..40% opacity) applied after blur.
        val alpha = dimAlpha(params.dim)
        if (alpha > 0) {
            val target = if (current.isMutable) {
                current
            } else {
                val copy = current.copy(Bitmap.Config.ARGB_8888, true)
                if (!current.isRecycled) current.recycle()
                copy
            }
            Canvas(target).drawColor(Color.argb(alpha, 0, 0, 0))
            current = target
        }

        return current
    }

    internal fun renderCroppedBitmap(
        source: Bitmap,
        crop: NormalizedCropRect,
        outputWidth: Int,
        outputHeight: Int,
    ): Bitmap {
        val output = Bitmap.createBitmap(outputWidth, outputHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val sourceRect = crop.toPixelRect(source.width, source.height)
        val matrix = computeCropOutputMatrix(sourceRect, outputWidth, outputHeight)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        canvas.drawBitmap(source, matrix, paint)
        return output
    }

    internal fun computeCropOutputMatrix(
        sourceCropRect: RectF,
        outputWidth: Int,
        outputHeight: Int,
    ): Matrix {
        val scale = max(
            outputWidth.toFloat() / sourceCropRect.width().coerceAtLeast(1f),
            outputHeight.toFloat() / sourceCropRect.height().coerceAtLeast(1f),
        )
        return Matrix().apply {
            postTranslate(-sourceCropRect.centerX(), -sourceCropRect.centerY())
            postScale(scale, scale)
            postTranslate(outputWidth * 0.5f, outputHeight * 0.5f)
        }
    }
}
