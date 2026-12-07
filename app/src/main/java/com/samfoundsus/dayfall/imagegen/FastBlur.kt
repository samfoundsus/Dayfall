package com.samfoundsus.dayfall.imagegen

import android.graphics.Bitmap
import kotlin.math.roundToInt

/**
 * Pure Kotlin 3-pass separable box blur approximating Gaussian blur.
 *
 * Uses O(1) sliding-window channel sums with edge clamping and downscales up to 4x
 * for large radii before upscaling back with bilinear filtering.
 */
object FastBlur {

    private const val MAX_DOWNSCALE = 4f
    private const val MIN_BLUR_DIMENSION = 16

    /**
     * Returns a newly allocated blurred copy of [source] using radius =
     * `(blurPercent / 100) * 0.04 * source.width`, scaled proportionally to the bitmap width.
     */
    fun blurBitmap(source: Bitmap, blurPercent: Float): Bitmap {
        val clampedPercent = blurPercent.coerceIn(0f, 100f)
        val width = source.width
        val height = source.height
        if (width <= 0 || height <= 0 || clampedPercent <= 0f) {
            return source.copy(Bitmap.Config.ARGB_8888, false)
        }

        val radiusPx = (clampedPercent / 100f) * 0.04f * width.toFloat()
        if (radiusPx < 0.75f) {
            return source.copy(Bitmap.Config.ARGB_8888, false)
        }

        val downscale = when {
            radiusPx >= 12f -> MAX_DOWNSCALE
            radiusPx >= 6f -> 2f
            else -> 1f
        }

        val smallWidth = (width / downscale).roundToInt().coerceIn(minOf(width, MIN_BLUR_DIMENSION), width)
        val smallHeight = (height / downscale).roundToInt().coerceIn(minOf(height, MIN_BLUR_DIMENSION), height)
        val actualScale = width.toFloat() / smallWidth.toFloat()
        val effectiveRadius = (radiusPx / actualScale).roundToInt().coerceAtLeast(1)

        val working = if (smallWidth < width || smallHeight < height) {
            Bitmap.createScaledBitmap(source, smallWidth, smallHeight, true)
        } else {
            source.copy(Bitmap.Config.ARGB_8888, true)
        }

        return try {
            val pixels = IntArray(smallWidth * smallHeight)
            working.getPixels(pixels, 0, smallWidth, 0, 0, smallWidth, smallHeight)
            val blurredPixels = boxBlur3Pass(pixels, smallWidth, smallHeight, effectiveRadius)
            working.setPixels(blurredPixels, 0, smallWidth, 0, 0, smallWidth, smallHeight)

            if (smallWidth < width || smallHeight < height) {
                Bitmap.createScaledBitmap(working, width, height, true)
            } else {
                working
            }
        } finally {
            if ((smallWidth < width || smallHeight < height) && !working.isRecycled) {
                working.recycle()
            }
        }
    }

    /**
     * Pure, unit-testable 3-pass separable box blur with edge clamping.
     */
    fun boxBlur3Pass(
        src: IntArray,
        width: Int,
        height: Int,
        radius: Int,
    ): IntArray {
        val count = width * height
        if (count == 0 || radius <= 0 || src.size < count) {
            return src.copyOf()
        }

        val r = radius.coerceAtMost(maxOf(width, height))
        val bufA = src.copyOf(count)
        val bufB = IntArray(count)

        repeat(3) {
            boxBlurHorizontal(bufA, bufB, width, height, r)
            boxBlurVertical(bufB, bufA, width, height, r)
        }
        return bufA
    }

    private fun boxBlurHorizontal(
        src: IntArray,
        dst: IntArray,
        width: Int,
        height: Int,
        radius: Int,
    ) {
        val windowSize = radius * 2 + 1
        val maxX = width - 1

        for (y in 0 until height) {
            val rowOffset = y * width
            var sumA = 0
            var sumR = 0
            var sumG = 0
            var sumB = 0

            for (dx in -radius..radius) {
                val px = src[rowOffset + dx.coerceIn(0, maxX)]
                sumA += (px ushr 24) and 0xFF
                sumR += (px ushr 16) and 0xFF
                sumG += (px ushr 8) and 0xFF
                sumB += px and 0xFF
            }

            for (x in 0 until width) {
                dst[rowOffset + x] =
                    ((sumA / windowSize) shl 24) or
                        ((sumR / windowSize) shl 16) or
                        ((sumG / windowSize) shl 8) or
                        (sumB / windowSize)

                val outX = (x - radius).coerceIn(0, maxX)
                val inX = (x + radius + 1).coerceIn(0, maxX)
                val outPx = src[rowOffset + outX]
                val inPx = src[rowOffset + inX]

                sumA += ((inPx ushr 24) and 0xFF) - ((outPx ushr 24) and 0xFF)
                sumR += ((inPx ushr 16) and 0xFF) - ((outPx ushr 16) and 0xFF)
                sumG += ((inPx ushr 8) and 0xFF) - ((outPx ushr 8) and 0xFF)
                sumB += (inPx and 0xFF) - (outPx and 0xFF)
            }
        }
    }

    private fun boxBlurVertical(
        src: IntArray,
        dst: IntArray,
        width: Int,
        height: Int,
        radius: Int,
    ) {
        val windowSize = radius * 2 + 1
        val maxY = height - 1

        for (x in 0 until width) {
            var sumA = 0
            var sumR = 0
            var sumG = 0
            var sumB = 0

            for (dy in -radius..radius) {
                val px = src[dy.coerceIn(0, maxY) * width + x]
                sumA += (px ushr 24) and 0xFF
                sumR += (px ushr 16) and 0xFF
                sumG += (px ushr 8) and 0xFF
                sumB += px and 0xFF
            }

            for (y in 0 until height) {
                dst[y * width + x] =
                    ((sumA / windowSize) shl 24) or
                        ((sumR / windowSize) shl 16) or
                        ((sumG / windowSize) shl 8) or
                        (sumB / windowSize)

                val outY = (y - radius).coerceIn(0, maxY)
                val inY = (y + radius + 1).coerceIn(0, maxY)
                val outPx = src[outY * width + x]
                val inPx = src[inY * width + x]

                sumA += ((inPx ushr 24) and 0xFF) - ((outPx ushr 24) and 0xFF)
                sumR += ((inPx ushr 16) and 0xFF) - ((outPx ushr 16) and 0xFF)
                sumG += ((inPx ushr 8) and 0xFF) - ((outPx ushr 8) and 0xFF)
                sumB += (inPx and 0xFF) - (outPx and 0xFF)
            }
        }
    }
}
