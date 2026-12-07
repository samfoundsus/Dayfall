package com.samfoundsus.dayfall

import com.samfoundsus.dayfall.data.WallpaperRepository
import com.samfoundsus.dayfall.imagegen.OklabRemapper
import com.samfoundsus.dayfall.ui.clampCropOffset
import com.samfoundsus.dayfall.ui.computeBaseFillScale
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
}
