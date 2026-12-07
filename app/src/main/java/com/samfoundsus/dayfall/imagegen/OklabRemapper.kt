package com.samfoundsus.dayfall.imagegen

import android.graphics.Bitmap
import kotlin.math.cbrt
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure per-pixel Oklab lightness and chroma remapper for Dayfall's one-image auto mode.
 *
 * Uses a precomputed 256-entry sRGB-to-linear lookup table and zero per-pixel allocations.
 */
object OklabRemapper {

    private const val HISTOGRAM_BINS = 1024
    private const val ROW_BATCH_SIZE = 64
    private const val DETECT_SAMPLE_WIDTH = 64
    private const val LIGHT_SOURCE_THRESHOLD = 0.6f

    private val SRGB_TO_LINEAR = FloatArray(256) { index ->
        val s = index / 255f
        if (s <= 0.04045f) {
            s / 12.92f
        } else {
            ((s + 0.055f) / 1.055f).toDouble().pow(2.4).toFloat()
        }
    }

    /**
     * Detects whether [bitmap] is predominantly light by computing mean Oklab L over a
     * downscaled copy (~64 px wide). Mean L > 0.6 indicates a light source image.
     */
    fun detectIsLightSource(bitmap: Bitmap): Boolean {
        return meanOklabLightness(bitmap) > LIGHT_SOURCE_THRESHOLD
    }

    /**
     * Computes mean Oklab lightness (L in 0..1) over a downscaled ~64 px wide copy of [bitmap].
     */
    fun meanOklabLightness(bitmap: Bitmap): Float {
        if (bitmap.width <= 0 || bitmap.height <= 0) return 0.5f

        val sampleWidth = minOf(bitmap.width, DETECT_SAMPLE_WIDTH).coerceAtLeast(1)
        val sampleHeight = ((bitmap.height.toFloat() / bitmap.width.toFloat()) * sampleWidth)
            .roundToInt()
            .coerceAtLeast(1)

        val scaled = if (bitmap.width > sampleWidth) {
            Bitmap.createScaledBitmap(bitmap, sampleWidth, sampleHeight, true)
        } else {
            bitmap
        }

        return try {
            val pixels = IntArray(scaled.width * scaled.height)
            scaled.getPixels(pixels, 0, scaled.width, 0, 0, scaled.width, scaled.height)
            meanOklabLightness(pixels)
        } finally {
            if (scaled != bitmap && !scaled.isRecycled) {
                scaled.recycle()
            }
        }
    }

    /**
     * Computes mean Oklab lightness (L in 0..1) across ARGB [pixels].
     */
    fun meanOklabLightness(pixels: IntArray): Float {
        if (pixels.isEmpty()) return 0.5f
        var sumL = 0.0
        for (i in pixels.indices) {
            val argb = pixels[i]
            val r = SRGB_TO_LINEAR[(argb ushr 16) and 0xFF]
            val g = SRGB_TO_LINEAR[(argb ushr 8) and 0xFF]
            val b = SRGB_TO_LINEAR[argb and 0xFF]

            val l = 0.4122214708f * r + 0.5363325363f * g + 0.0514459929f * b
            val m = 0.2119034982f * r + 0.6806995451f * g + 0.1073969566f * b
            val s = 0.0883024619f * r + 0.2817188376f * g + 0.6299787005f * b

            val lCbrt = fastCbrt(l)
            val mCbrt = fastCbrt(m)
            val sCbrt = fastCbrt(s)

            val okL = 0.2104542553f * lCbrt + 0.7936177850f * mCbrt - 0.0040720468f * sCbrt
            sumL += okL.coerceIn(0f, 1f)
        }
        return (sumL / pixels.size).toFloat()
    }

    /**
     * Pure, unit-testable per-pixel remapping function.
     *
     * Stretches source lightness using the 2nd and 98th percentiles, remaps L and chroma in Oklab
     * while preserving hue (a/b ratio), blends with the original pixel by `strength / 100`, and
     * clamps cleanly back to the sRGB gamut.
     */
    fun remapPixels(
        src: IntArray,
        toDark: Boolean,
        flip: Boolean,
        strength: Float,
    ): IntArray {
        val out = IntArray(src.size)
        if (src.isEmpty()) return out

        val histogram = IntArray(HISTOGRAM_BINS)
        accumulateLightnessHistogram(src, src.size, histogram)
        val p2 = percentileFromHistogram(histogram, src.size, 0.02f)
        val p98 = percentileFromHistogram(histogram, src.size, 0.98f)

        remapBuffer(
            src = src,
            dst = out,
            count = src.size,
            p2 = p2,
            p98 = p98,
            toDark = toDark,
            flip = flip,
            strength = strength,
        )
        return out
    }

    /**
     * Generates a remapped copy of [source] in row batches so peak scratch memory stays minimal.
     * Call on `Dispatchers.Default`.
     */
    fun remapBitmap(
        source: Bitmap,
        toDark: Boolean,
        flip: Boolean,
        strength: Float,
    ): Bitmap {
        val width = source.width
        val height = source.height
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        if (width <= 0 || height <= 0) return output

        val batchRows = minOf(ROW_BATCH_SIZE, height)
        val rowBuffer = IntArray(width * batchRows)
        val histogram = IntArray(HISTOGRAM_BINS)

        // Pass 1: build Oklab L histogram across the full image in row batches.
        var y = 0
        while (y < height) {
            val rows = minOf(batchRows, height - y)
            source.getPixels(rowBuffer, 0, width, 0, y, width, rows)
            accumulateLightnessHistogram(rowBuffer, width * rows, histogram)
            y += rows
        }

        val totalPixels = width * height
        val p2 = percentileFromHistogram(histogram, totalPixels, 0.02f)
        val p98 = percentileFromHistogram(histogram, totalPixels, 0.98f)

        // Pass 2: remap each row batch in place and write into the output bitmap.
        y = 0
        while (y < height) {
            val rows = minOf(batchRows, height - y)
            val count = width * rows
            source.getPixels(rowBuffer, 0, width, 0, y, width, rows)
            remapBuffer(
                src = rowBuffer,
                dst = rowBuffer,
                count = count,
                p2 = p2,
                p98 = p98,
                toDark = toDark,
                flip = flip,
                strength = strength,
            )
            output.setPixels(rowBuffer, 0, width, 0, y, width, rows)
            y += rows
        }

        return output
    }

    private fun accumulateLightnessHistogram(pixels: IntArray, count: Int, histogram: IntArray) {
        val maxBin = histogram.size - 1
        for (i in 0 until count) {
            val argb = pixels[i]
            val r = SRGB_TO_LINEAR[(argb ushr 16) and 0xFF]
            val g = SRGB_TO_LINEAR[(argb ushr 8) and 0xFF]
            val b = SRGB_TO_LINEAR[argb and 0xFF]

            val l = 0.4122214708f * r + 0.5363325363f * g + 0.0514459929f * b
            val m = 0.2119034982f * r + 0.6806995451f * g + 0.1073969566f * b
            val s = 0.0883024619f * r + 0.2817188376f * g + 0.6299787005f * b

            val okL = (
                0.2104542553f * fastCbrt(l) +
                    0.7936177850f * fastCbrt(m) -
                    0.0040720468f * fastCbrt(s)
                ).coerceIn(0f, 1f)

            val bin = (okL * maxBin).toInt().coerceIn(0, maxBin)
            histogram[bin]++
        }
    }

    private fun percentileFromHistogram(
        histogram: IntArray,
        totalPixels: Int,
        fraction: Float,
    ): Float {
        if (totalPixels <= 0) return fraction
        val targetCount = (totalPixels * fraction).toLong().coerceAtLeast(1L)
        var cumulative = 0L
        val maxBin = histogram.size - 1
        for (bin in histogram.indices) {
            cumulative += histogram[bin]
            if (cumulative >= targetCount) {
                return bin.toFloat() / maxBin.toFloat()
            }
        }
        return 1f
    }

    private fun remapBuffer(
        src: IntArray,
        dst: IntArray,
        count: Int,
        p2: Float,
        p98: Float,
        toDark: Boolean,
        flip: Boolean,
        strength: Float,
    ) {
        val blend = (strength / 100f).coerceIn(0f, 1f)
        val range = p98 - p2
        val stretchEnabled = range > 0.01f
        val invRange = if (stretchEnabled) 1f / range else 1f
        val chromaScale = if (toDark) 0.90f else 0.75f

        for (i in 0 until count) {
            val argb = src[i]
            val alpha = argb and -0x1000000
            val rLin = SRGB_TO_LINEAR[(argb ushr 16) and 0xFF]
            val gLin = SRGB_TO_LINEAR[(argb ushr 8) and 0xFF]
            val bLin = SRGB_TO_LINEAR[argb and 0xFF]

            // Linear sRGB -> Oklab
            val l = 0.4122214708f * rLin + 0.5363325363f * gLin + 0.0514459929f * bLin
            val m = 0.2119034982f * rLin + 0.6806995451f * gLin + 0.1073969566f * bLin
            val s = 0.0883024619f * rLin + 0.2817188376f * gLin + 0.6299787005f * bLin

            val lCbrt = fastCbrt(l)
            val mCbrt = fastCbrt(m)
            val sCbrt = fastCbrt(s)

            val origL = 0.2104542553f * lCbrt + 0.7936177850f * mCbrt - 0.0040720468f * sCbrt
            val origA = 1.9779984951f * lCbrt - 2.4285922050f * mCbrt + 0.4505937099f * sCbrt
            val origB = 0.0259040371f * lCbrt + 0.7827717662f * mCbrt - 0.8086757660f * sCbrt

            val stretchedL = if (stretchEnabled) {
                ((origL - p2) * invRange).coerceIn(0f, 1f)
            } else {
                origL.coerceIn(0f, 1f)
            }

            val mappedInputL = if (flip) 1f - stretchedL else stretchedL
            val remappedL = if (toDark) {
                0.08f + mappedInputL * 0.27f
            } else {
                0.70f + mappedInputL * 0.26f
            }
            val remappedA = origA * chromaScale
            val remappedB = origB * chromaScale

            // Mix in Oklab space according to strength (0..100).
            val finalL = origL + (remappedL - origL) * blend
            var finalA = origA + (remappedA - origA) * blend
            var finalB = origB + (remappedB - origB) * blend

            // Oklab -> linear sRGB
            var outR = oklabToLinearR(finalL, finalA, finalB)
            var outG = oklabToLinearG(finalL, finalA, finalB)
            var outB = oklabToLinearB(finalL, finalA, finalB)

            // If out of sRGB gamut, scale chroma uniformly toward (finalL, 0, 0) to keep hue intact.
            if (outR < 0f || outG < 0f || outB < 0f || outR > 1f || outG > 1f || outB > 1f) {
                var lo = 0f
                var hi = 1f
                for (step in 0 until 6) {
                    val mid = (lo + hi) * 0.5f
                    val testA = finalA * mid
                    val testB = finalB * mid
                    val tr = oklabToLinearR(finalL, testA, testB)
                    val tg = oklabToLinearG(finalL, testA, testB)
                    val tb = oklabToLinearB(finalL, testA, testB)
                    if (tr >= 0f && tg >= 0f && tb >= 0f && tr <= 1f && tg <= 1f && tb <= 1f) {
                        lo = mid
                    } else {
                        hi = mid
                    }
                }
                finalA *= lo
                finalB *= lo
                outR = oklabToLinearR(finalL, finalA, finalB)
                outG = oklabToLinearG(finalL, finalA, finalB)
                outB = oklabToLinearB(finalL, finalA, finalB)
            }

            val rByte = linearToSrgbByte(outR)
            val gByte = linearToSrgbByte(outG)
            val bByte = linearToSrgbByte(outB)
            dst[i] = alpha or (rByte shl 16) or (gByte shl 8) or bByte
        }
    }

    private fun fastCbrt(value: Float): Float {
        return cbrt(max(0f, value).toDouble()).toFloat()
    }

    private fun oklabToLinearR(okL: Float, okA: Float, okB: Float): Float {
        val l = okL + 0.3963377774f * okA + 0.2158037573f * okB
        val m = okL - 0.1055613458f * okA - 0.0638541728f * okB
        val s = okL - 0.0894841775f * okA - 1.2914855480f * okB
        return 4.0767416621f * (l * l * l) - 3.3077115913f * (m * m * m) + 0.2309699292f * (s * s * s)
    }

    private fun oklabToLinearG(okL: Float, okA: Float, okB: Float): Float {
        val l = okL + 0.3963377774f * okA + 0.2158037573f * okB
        val m = okL - 0.1055613458f * okA - 0.0638541728f * okB
        val s = okL - 0.0894841775f * okA - 1.2914855480f * okB
        return -1.2684380046f * (l * l * l) + 2.6097574011f * (m * m * m) - 0.3413193965f * (s * s * s)
    }

    private fun oklabToLinearB(okL: Float, okA: Float, okB: Float): Float {
        val l = okL + 0.3963377774f * okA + 0.2158037573f * okB
        val m = okL - 0.1055613458f * okA - 0.0638541728f * okB
        val s = okL - 0.0894841775f * okA - 1.2914855480f * okB
        return -0.0041960863f * (l * l * l) - 0.7034186147f * (m * m * m) + 1.7076147010f * (s * s * s)
    }

    private fun linearToSrgbByte(linear: Float): Int {
        val clamped = linear.coerceIn(0f, 1f)
        val srgb = if (clamped <= 0.0031308f) {
            clamped * 12.92f
        } else {
            1.055f * clamped.toDouble().pow(1.0 / 2.4).toFloat() - 0.055f
        }
        return (srgb * 255f + 0.5f).toInt().coerceIn(0, 255)
    }
}
