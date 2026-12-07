package com.samfoundsus.dayfall

import com.samfoundsus.dayfall.data.AccentColors
import com.samfoundsus.dayfall.data.DraftState
import com.samfoundsus.dayfall.data.SlotDraft
import com.samfoundsus.dayfall.data.SlotOrigin
import com.samfoundsus.dayfall.data.WallpaperMode
import com.samfoundsus.dayfall.data.WallpaperRepository
import com.samfoundsus.dayfall.imagegen.FastBlur
import com.samfoundsus.dayfall.imagegen.NormalizedCropRect
import com.samfoundsus.dayfall.imagegen.OklabRemapper
import com.samfoundsus.dayfall.ui.clampCropOffset
import com.samfoundsus.dayfall.ui.computeBaseFillScale
import com.samfoundsus.dayfall.ui.computeInitialCropTransform
import com.samfoundsus.dayfall.update.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DayfallUnitTest {

    @Test
    fun `calculateInSampleSize returns 1 when source fits target`() {
        val sample = WallpaperRepository.calculateInSampleSize(
            sourceWidth = 1080,
            sourceHeight = 1920,
            targetWidth = 1080,
            targetHeight = 1920,
        )
        assertEquals(1, sample)
    }

    @Test
    fun `calculateInSampleSize returns power of two for oversized images`() {
        val sample = WallpaperRepository.calculateInSampleSize(
            sourceWidth = 4320,
            sourceHeight = 7680,
            targetWidth = 1080,
            targetHeight = 1920,
        )
        assertEquals(4, sample)
    }

    @Test
    fun `calculateSampleSizeForMaxDim downsamples large photos within limit`() {
        val sample = WallpaperRepository.calculateSampleSizeForMaxDim(
            sourceWidth = 6000,
            sourceHeight = 4000,
            maxDim = 2000,
        )
        assertEquals(4, sample)
    }

    @Test
    fun `computeBaseFillScale center-crops landscape image to tall phone frame`() {
        val scale = computeBaseFillScale(
            bitmapWidth = 2000f,
            bitmapHeight = 1000f,
            frameWidth = 360f,
            frameHeight = 780f,
        )
        assertEquals(0.78f, scale, 0.0001f)
    }

    @Test
    fun `clampCropOffset prevents image edges from pulling inside frame`() {
        val (clampedX, clampedY) = clampCropOffset(
            bitmapWidth = 1000,
            bitmapHeight = 2000,
            frameWidth = 360,
            frameHeight = 780,
            zoom = 1f,
            offsetX = 500f,
            offsetY = -500f,
        )
        assertEquals(15f, clampedX, 0.01f)
        assertEquals(0f, clampedY, 0.01f)
    }

    @Test
    fun `computeInitialCropTransform restores zoomed crop center and scale`() {
        val transform = computeInitialCropTransform(
            bitmapWidth = 900,
            bitmapHeight = 1950,
            frameWidth = 360,
            frameHeight = 780,
            initialCrop = NormalizedCropRect(0.25f, 0.25f, 0.75f, 0.75f),
        )
        assertEquals(2f, transform.zoom, 0.01f)
        assertEquals(0f, transform.offsetX, 0.5f)
        assertEquals(0f, transform.offsetY, 0.5f)
    }

    @Test
    fun `boxBlur3Pass preserves uniform solid color with edge clamping`() {
        val solid = 0xFF4A7BC8.toInt()
        val width = 24
        val height = 24
        val pixels = IntArray(width * height) { solid }
        val blurred = FastBlur.boxBlur3Pass(pixels, width, height, radius = 4)
        for (p in blurred) {
            assertEquals(solid, p)
        }
    }

    @Test
    fun `boxBlur3Pass softens sharp high contrast edge smoothly`() {
        val width = 32
        val height = 16
        val pixels = IntArray(width * height) { idx ->
            val x = idx % width
            if (x < width / 2) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
        val blurred = FastBlur.boxBlur3Pass(pixels, width, height, radius = 4)

        val midRow = (height / 2) * width
        val leftFar = blurred[midRow] and 0xFF
        val boundaryLeft = blurred[midRow + width / 2 - 1] and 0xFF
        val boundaryRight = blurred[midRow + width / 2] and 0xFF
        val rightFar = blurred[midRow + width - 1] and 0xFF

        assertTrue("Left edge should stay dark, got $leftFar", leftFar < 20)
        assertTrue("Boundary left should lighten, got $boundaryLeft", boundaryLeft in 40..180)
        assertTrue("Boundary right should darken, got $boundaryRight", boundaryRight in 75..220)
        assertTrue("Right edge should stay bright, got $rightFar", rightFar > 235)
        assertTrue("Transition should stay monotonic", leftFar <= boundaryLeft && boundaryLeft <= boundaryRight && boundaryRight <= rightFar)
    }

    @Test
    fun `draft state tracks unapplied revisions and auto slot presence`() {
        val applied = DraftState(
            mode = WallpaperMode.ONE_IMAGE,
            lightSlot = SlotDraft(origin = SlotOrigin.SOURCE),
            darkSlot = SlotDraft(origin = SlotOrigin.AUTO),
            draftRevision = 3L,
            appliedRevision = 3L,
        )
        assertFalse(applied.hasUnappliedChanges)
        assertTrue(applied.hasAnyAutoSlot)

        val replacedDark = applied.withSlot(
            isDark = true,
            slot = SlotDraft(origin = SlotOrigin.CUSTOM, blur = 35),
        )
        assertTrue(replacedDark.hasUnappliedChanges)
        assertFalse(replacedDark.hasAnyAutoSlot)
    }

    @Test
    fun `remapPixels with strength 0 preserves original pixels`() {
        val input = intArrayOf(
            0xFFF5D0A9.toInt(),
            0xFF3366CC.toInt(),
            0xFF1A1F2E.toInt(),
            0xFFFFFFFF.toInt(),
        )
        val out = OklabRemapper.remapPixels(input, toDark = true, flip = false, strength = 0f)
        for (i in input.indices) {
            val origR = (input[i] ushr 16) and 0xFF
            val origG = (input[i] ushr 8) and 0xFF
            val origB = input[i] and 0xFF
            val outR = (out[i] ushr 16) and 0xFF
            val outG = (out[i] ushr 8) and 0xFF
            val outB = out[i] and 0xFF
            assertTrue("R mismatch at $i", kotlin.math.abs(origR - outR) <= 1)
            assertTrue("G mismatch at $i", kotlin.math.abs(origG - outG) <= 1)
            assertTrue("B mismatch at $i", kotlin.math.abs(origB - outB) <= 1)
        }
    }

    @Test
    fun `remapPixels maps bright pixels into dark range when toDark is true`() {
        val brightPixels = IntArray(100) { index ->
            val v = 180 + (index * 75 / 100)
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        val origMeanL = OklabRemapper.meanOklabLightness(brightPixels)
        val darkPixels = OklabRemapper.remapPixels(brightPixels, toDark = true, flip = false, strength = 100f)
        val darkMeanL = OklabRemapper.meanOklabLightness(darkPixels)

        assertTrue("Expected bright source L > 0.6, got $origMeanL", origMeanL > 0.6f)
        assertTrue("Expected remapped dark L in [0.06, 0.38], got $darkMeanL", darkMeanL in 0.06f..0.38f)
    }

    @Test
    fun `remapPixels maps dark pixels into pastel light range when toDark is false`() {
        val darkPixels = IntArray(100) { index ->
            val v = 15 + (index * 60 / 100)
            (0xFF shl 24) or (v shl 16) or ((v + 10) shl 8) or (v + 25)
        }
        val origMeanL = OklabRemapper.meanOklabLightness(darkPixels)
        val lightPixels = OklabRemapper.remapPixels(darkPixels, toDark = false, flip = false, strength = 100f)
        val lightMeanL = OklabRemapper.meanOklabLightness(lightPixels)

        assertTrue("Expected dark source L < 0.6, got $origMeanL", origMeanL < 0.6f)
        assertTrue("Expected remapped light L in [0.68, 0.98], got $lightMeanL", lightMeanL in 0.68f..0.98f)
    }

    @Test
    fun `remapPixels flip inverts relative tonal order`() {
        val gradient = IntArray(100) { i ->
            val v = (i * 255 / 99)
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        val soft = OklabRemapper.remapPixels(gradient, toDark = true, flip = false, strength = 100f)
        val flipped = OklabRemapper.remapPixels(gradient, toDark = true, flip = true, strength = 100f)

        val softStart = soft.first() and 0xFF
        val softEnd = soft.last() and 0xFF
        val flipStart = flipped.first() and 0xFF
        val flipEnd = flipped.last() and 0xFF

        assertTrue("Soft should keep dark < bright", softStart < softEnd)
        assertTrue("Flip should invert dark > bright", flipStart > flipEnd)
    }

    @Test
    fun `update checker semver comparison handles releases and dev builds`() {
        assertTrue(UpdateChecker.isNewerVersion("v0.2.0", "0.1.0"))
        assertTrue(UpdateChecker.isNewerVersion("0.2.0", "0.2.0-dev.a1b2c3d"))
        assertTrue(UpdateChecker.isNewerVersion("1.0.0", "0.9.9"))
        assertFalse(UpdateChecker.isNewerVersion("0.2.0", "0.2.0"))
        assertFalse(UpdateChecker.isNewerVersion("0.1.9", "0.2.0"))
    }

    @Test
    fun `derivePalette rotates hue by 30 and 60 degrees keeping saturation and lightness`() {
        val base = AccentColors.hslToRgb(hue = 210f, saturation = 0.7f, lightness = 0.5f)
        val palette = AccentColors.derivePalette(base, isDark = false)

        val pHsl = AccentColors.rgbToHsl(palette.primaryArgb)
        val sHsl = AccentColors.rgbToHsl(palette.secondaryArgb)
        val tHsl = AccentColors.rgbToHsl(palette.tertiaryArgb)

        assertEquals(210f, pHsl[0], 1.5f)
        assertEquals(240f, sHsl[0], 1.5f)
        assertEquals(270f, tHsl[0], 1.5f)

        assertEquals(pHsl[1], sHsl[1], 0.03f)
        assertEquals(pHsl[1], tHsl[1], 0.03f)
        assertEquals(pHsl[2], sHsl[2], 0.02f)
        assertEquals(pHsl[2], tHsl[2], 0.02f)
    }

    @Test
    fun `computeWallpaperColorSpec sets API 31+ hints and omits them below API 31`() {
        val accent = 0xFF3B82F6.toInt()

        val lightApi31 = AccentColors.computeWallpaperColorSpec(accent, isDark = false, sdkInt = 31)
        assertEquals(accent, lightApi31.primaryArgb)
        assertEquals(AccentColors.HINT_SUPPORTS_DARK_TEXT, lightApi31.colorHints)

        val darkApi34 = AccentColors.computeWallpaperColorSpec(accent, isDark = true, sdkInt = 34)
        assertEquals(accent, darkApi34.primaryArgb)
        assertEquals(AccentColors.HINT_SUPPORTS_DARK_THEME, darkApi34.colorHints)

        val lightApi29 = AccentColors.computeWallpaperColorSpec(accent, isDark = false, sdkInt = 29)
        assertEquals(0, lightApi29.colorHints)

        val darkApi30 = AccentColors.computeWallpaperColorSpec(accent, isDark = true, sdkInt = 30)
        assertEquals(0, darkApi30.colorHints)
    }

    @Test
    fun `slot with manual accent on placeholder is resettable without forcing image rewrite`() {
        val defaultSlot = SlotDraft()
        assertTrue(defaultSlot.isUneditedPlaceholderImage)
        assertTrue(defaultSlot.isUneditedPlaceholder)

        val accentedPlaceholder = SlotDraft(accentArgb = 0xFFEF4444.toInt())
        assertTrue(accentedPlaceholder.isUneditedPlaceholderImage)
        assertFalse(accentedPlaceholder.isUneditedPlaceholder)
    }
}
