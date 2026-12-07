package com.samfoundsus.dayfall.service

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pure parallax geometry and offset math shared by [DayfallWallpaperService] and [DraftRepository].
 * Kept free of Android framework dependencies so every edge case is directly JVM unit-testable.
 */
data class ParallaxDrawTransform(
    val scale: Float,
    val dx: Float,
    val dy: Float,
)

object ParallaxMath {

    /** Renders the wallpaper 12% wider than the screen when parallax is enabled. */
    const val WIDTH_MULTIPLIER = 1.12f

    /** Minimum horizontal pixel delta required before redrawing on an offset update. */
    const val MIN_REDRAW_DELTA_PX = 0.5f

    fun targetWidthForParallax(baseWidth: Int, parallaxEnabled: Boolean): Int {
        val safeBase = baseWidth.coerceAtLeast(1)
        return if (parallaxEnabled) {
            (safeBase * WIDTH_MULTIPLIER).roundToInt().coerceAtLeast(safeBase)
        } else {
            safeBase
        }
    }

    /**
     * Parallax is active only when enabled by the user, not in a lock-screen-only preview,
     * and the launcher reports multiple home screen pages (xOffsetStep strictly between 0 and 1).
     */
    fun shouldApplyParallax(
        parallaxEnabled: Boolean,
        isLockPreview: Boolean,
        xOffsetStep: Float,
    ): Boolean {
        if (!parallaxEnabled || isLockPreview) return false
        if (!xOffsetStep.isFinite()) return false
        return xOffsetStep > 0f && xOffsetStep < 1f
    }

    /**
     * Computes center-crop scale and translation. When [parallaxActive] is true and the scaled
     * bitmap is wider than the canvas, [xOffset] in `[0f..1f]` pans smoothly from the left edge
     * (`dx = 0`) to the right edge (`dx = canvasWidth - scaledWidth`). Otherwise centers the image.
     */
    fun computeDrawTransform(
        bitmapWidth: Int,
        bitmapHeight: Int,
        canvasWidth: Int,
        canvasHeight: Int,
        parallaxActive: Boolean,
        xOffset: Float,
    ): ParallaxDrawTransform {
        if (bitmapWidth <= 0 || bitmapHeight <= 0 || canvasWidth <= 0 || canvasHeight <= 0) {
            return ParallaxDrawTransform(scale = 1f, dx = 0f, dy = 0f)
        }
        val scale = max(
            canvasWidth.toFloat() / bitmapWidth.toFloat(),
            canvasHeight.toFloat() / bitmapHeight.toFloat(),
        )
        val scaledWidth = bitmapWidth * scale
        val scaledHeight = bitmapHeight * scale
        val extraWidth = max(0f, scaledWidth - canvasWidth)
        val dy = (canvasHeight - scaledHeight) * 0.5f
        val dx = if (parallaxActive && extraWidth > 0.5f) {
            val safeOffset = if (xOffset.isFinite()) xOffset.coerceIn(0f, 1f) else 0.5f
            -extraWidth * safeOffset
        } else {
            -extraWidth * 0.5f
        }
        return ParallaxDrawTransform(scale = scale, dx = dx, dy = dy)
    }
}
