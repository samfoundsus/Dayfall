package com.samfoundsus.dayfall

import com.samfoundsus.dayfall.data.WallpaperRepository
import com.samfoundsus.dayfall.ui.clampCropOffset
import com.samfoundsus.dayfall.ui.computeBaseFillScale
import org.junit.Assert.assertEquals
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
        // baseScale = 780/2000 = 0.39 -> scaledW = 390, scaledH = 780
        // maxOffsetX = (390 - 360)/2 = 15, maxOffsetY = 0
        assertEquals(15f, clampedX, 0.01f)
        assertEquals(0f, clampedY, 0.01f)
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
}
