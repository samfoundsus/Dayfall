package com.samfoundsus.dayfall.data

import android.app.WallpaperColors
import android.graphics.Color
import android.os.Build
import androidx.annotation.RequiresApi
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Curated accent color swatch shown in the Slot Editor's Accent picker.
 */
data class AccentSwatch(
    val name: String,
    val argb: Int,
)

/**
 * Four-tone visual preview palette derived from a chosen manual accent color.
 */
data class AccentPalette(
    val primaryArgb: Int,
    val secondaryArgb: Int,
    val tertiaryArgb: Int,
    val surfaceTintArgb: Int,
)

/**
 * Pure JVM-testable representation of the colors and hints supplied to [WallpaperColors].
 */
data class WallpaperColorSpec(
    val primaryArgb: Int,
    val secondaryArgb: Int,
    val tertiaryArgb: Int,
    val colorHints: Int,
)

/**
 * Curated swatches, pure HSL palette derivation, and [WallpaperColors] builder for manual accents.
 */
object AccentColors {

    // Mirrors WallpaperColors.HINT_SUPPORTS_DARK_TEXT (1) and HINT_SUPPORTS_DARK_THEME (2)
    // so pure JVM unit tests can assert hint bits without loading Android 31+ framework classes.
    const val HINT_SUPPORTS_DARK_TEXT = 1
    const val HINT_SUPPORTS_DARK_THEME = 2

    const val INLINE_SWATCH_COUNT = 8

    val CURATED_SWATCHES: List<AccentSwatch> = listOf(
        AccentSwatch("Blue", 0xFF3B82F6.toInt()),
        AccentSwatch("Purple", 0xFF8B5CF6.toInt()),
        AccentSwatch("Pink", 0xFFEC4899.toInt()),
        AccentSwatch("Red", 0xFFEF4444.toInt()),
        AccentSwatch("Orange", 0xFFF97316.toInt()),
        AccentSwatch("Amber", 0xFFFFB300.toInt()),
        AccentSwatch("Yellow", 0xFFFFD600.toInt()),
        AccentSwatch("Lime", 0xFFC6E03B.toInt()),
        AccentSwatch("Green", 0xFF43A047.toInt()),
        AccentSwatch("Mint", 0xFF3DDC97.toInt()),
        AccentSwatch("Emerald", 0xFF00A86B.toInt()),
        AccentSwatch("Olive", 0xFF7C8B3A.toInt()),
        AccentSwatch("Teal", 0xFF009688.toInt()),
        AccentSwatch("Cyan", 0xFF00BCD4.toInt()),
        AccentSwatch("Sky", 0xFF4FC3F7.toInt()),
        AccentSwatch("Cobalt", 0xFF1E4FD8.toInt()),
        AccentSwatch("Indigo", 0xFF5C6BC0.toInt()),
        AccentSwatch("Violet", 0xFF7E57C2.toInt()),
        AccentSwatch("Lavender", 0xFFB39DDB.toInt()),
        AccentSwatch("Magenta", 0xFFC2185B.toInt()),
        AccentSwatch("Rose", 0xFFE91E63.toInt()),
        AccentSwatch("Cherry", 0xFFD32F2F.toInt()),
        AccentSwatch("Coral", 0xFFFF6F61.toInt()),
        AccentSwatch("Brown", 0xFF8D6E63.toInt()),
        AccentSwatch("Sand", 0xFFC8B28A.toInt()),
        AccentSwatch("Slate", 0xFF607D8B.toInt()),
        AccentSwatch("Gray", 0xFF9E9E9E.toInt()),
        AccentSwatch("Graphite", 0xFF424B54.toInt()),
    )

    fun swatchNameFor(argb: Int): String? {
        val opaque = opaqueArgb(argb)
        return CURATED_SWATCHES.firstOrNull { it.argb == opaque }?.name
    }

    /**
     * Derives secondary (+30 deg hue) and tertiary (+60 deg hue) colors in HSL keeping saturation
     * and lightness unchanged, plus a subtle surface-like tint for the 4-tone preview strip.
     */
    fun derivePalette(accentArgb: Int, isDark: Boolean): AccentPalette {
        val primary = opaqueArgb(accentArgb)
        val hsl = rgbToHsl(primary)
        val hue = hsl[0]
        val sat = hsl[1]
        val light = hsl[2]

        val secondary = hslToRgb(wrapHue(hue + 30f), sat, light)
        val tertiary = hslToRgb(wrapHue(hue + 60f), sat, light)

        val surfaceSat = (sat * 0.35f).coerceIn(0f, 0.28f)
        val surfaceLight = if (isDark) 0.16f else 0.92f
        val surfaceTint = hslToRgb(hue, surfaceSat, surfaceLight)

        return AccentPalette(
            primaryArgb = primary,
            secondaryArgb = secondary,
            tertiaryArgb = tertiary,
            surfaceTintArgb = surfaceTint,
        )
    }

    /**
     * Pure specification builder for [buildWallpaperColors], separated for JVM unit testing.
     */
    fun computeWallpaperColorSpec(
        accentArgb: Int,
        isDark: Boolean,
        sdkInt: Int = Build.VERSION.SDK_INT,
    ): WallpaperColorSpec {
        val palette = derivePalette(accentArgb, isDark)
        val hints = if (sdkInt >= Build.VERSION_CODES.S) {
            if (isDark) HINT_SUPPORTS_DARK_THEME else HINT_SUPPORTS_DARK_TEXT
        } else {
            0
        }
        return WallpaperColorSpec(
            primaryArgb = palette.primaryArgb,
            secondaryArgb = palette.secondaryArgb,
            tertiaryArgb = palette.tertiaryArgb,
            colorHints = hints,
        )
    }

    /**
     * Builds Android [WallpaperColors] from a user-selected manual accent color.
     *
     * - API 27..30: 3-color constructor.
     * - API 31+: 4-argument constructor with `HINT_SUPPORTS_DARK_TEXT` (light slot) or
     *   `HINT_SUPPORTS_DARK_THEME` (dark slot).
     */
    @RequiresApi(Build.VERSION_CODES.O_MR1)
    fun buildWallpaperColors(accentArgb: Int, isDark: Boolean): WallpaperColors {
        val spec = computeWallpaperColorSpec(accentArgb, isDark, Build.VERSION.SDK_INT)
        val primary = Color.valueOf(spec.primaryArgb)
        val secondary = Color.valueOf(spec.secondaryArgb)
        val tertiary = Color.valueOf(spec.tertiaryArgb)

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val hints = if (isDark) {
                WallpaperColors.HINT_SUPPORTS_DARK_THEME
            } else {
                WallpaperColors.HINT_SUPPORTS_DARK_TEXT
            }
            WallpaperColors(primary, secondary, tertiary, hints)
        } else {
            WallpaperColors(primary, secondary, tertiary)
        }
    }

    fun opaqueArgb(argb: Int): Int = argb or (0xFF shl 24)

    /**
     * Converts an ARGB integer to HSL floats: `[hue (0..360), saturation (0..1), lightness (0..1)]`.
     */
    fun rgbToHsl(argb: Int): FloatArray {
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f

        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC

        val l = (maxC + minC) * 0.5f
        val s: Float
        val h: Float

        if (delta < 1e-6f) {
            h = 0f
            s = 0f
        } else {
            s = delta / (1f - abs(2f * l - 1f)).coerceAtLeast(1e-6f)
            val rawH = when (maxC) {
                r -> ((g - b) / delta) % 6f
                g -> ((b - r) / delta) + 2f
                else -> ((r - g) / delta) + 4f
            }
            h = wrapHue(rawH * 60f)
        }

        return floatArrayOf(h, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
    }

    /**
     * Converts HSL (`hue` in degrees, `saturation` and `lightness` in `[0..1]`) to an opaque ARGB int.
     */
    fun hslToRgb(hue: Float, saturation: Float, lightness: Float): Int {
        val h = wrapHue(hue)
        val s = saturation.coerceIn(0f, 1f)
        val l = lightness.coerceIn(0f, 1f)

        val c = (1f - abs(2f * l - 1f)) * s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = l - c * 0.5f

        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }

        val r = ((r1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val g = ((g1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val b = ((b1 + m) * 255f).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    /**
     * Relative luminance helper (`0f..1f`) to pick a legible check mark color on top of any swatch.
     */
    fun relativeLuminance(argb: Int): Float {
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        return 0.2126f * r + 0.7152f * g + 0.0722f * b
    }

    private fun wrapHue(hue: Float): Float {
        val wrapped = hue % 360f
        return if (wrapped < 0f) wrapped + 360f else wrapped
    }
}
