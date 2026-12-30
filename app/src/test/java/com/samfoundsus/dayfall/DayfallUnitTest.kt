package com.samfoundsus.dayfall

import com.samfoundsus.dayfall.data.AccentColors
import com.samfoundsus.dayfall.data.AutoStyle
import com.samfoundsus.dayfall.data.ContrastLevel
import com.samfoundsus.dayfall.data.DetectedSlotRole
import com.samfoundsus.dayfall.data.DraftState
import com.samfoundsus.dayfall.data.LibraryRepository
import com.samfoundsus.dayfall.data.SavedPair
import com.samfoundsus.dayfall.data.SavedPairJson
import com.samfoundsus.dayfall.data.ShareImportHelper
import com.samfoundsus.dayfall.data.SlotDraft
import com.samfoundsus.dayfall.data.SlotOrigin
import com.samfoundsus.dayfall.data.WallpaperMode
import com.samfoundsus.dayfall.data.WallpaperRepository
import com.samfoundsus.dayfall.imagegen.FastBlur
import com.samfoundsus.dayfall.imagegen.NormalizedCropRect
import com.samfoundsus.dayfall.imagegen.OklabRemapper
import com.samfoundsus.dayfall.imagegen.WallpaperPipeline
import com.samfoundsus.dayfall.service.ParallaxMath
import com.samfoundsus.dayfall.ui.clampCropOffset
import com.samfoundsus.dayfall.ui.computeBaseFillScale
import com.samfoundsus.dayfall.ui.computeInitialCropTransform
import com.samfoundsus.dayfall.ui.theme.ExpressiveDarkColorScheme
import com.samfoundsus.dayfall.ui.theme.ExpressiveLightColorScheme
import com.samfoundsus.dayfall.ui.theme.applyContrastLevel
import com.samfoundsus.dayfall.ui.theme.contrastRatio
import com.samfoundsus.dayfall.update.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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

    @Test
    fun `curated accent palette contains exact 28 swatches in order`() {
        val swatches = AccentColors.CURATED_SWATCHES
        assertEquals(28, swatches.size)
        assertEquals(8, AccentColors.INLINE_SWATCH_COUNT)

        assertEquals("Blue", swatches[0].name)
        assertEquals(0xFF3B82F6.toInt(), swatches[0].argb)
        assertEquals("Lime", swatches[7].name)
        assertEquals(0xFFC6E03B.toInt(), swatches[7].argb)
        assertEquals("Green", swatches[8].name)
        assertEquals(0xFF43A047.toInt(), swatches[8].argb)
        assertEquals("Graphite", swatches[27].name)
        assertEquals(0xFF424B54.toInt(), swatches[27].argb)

        assertEquals(28, swatches.map { it.name }.toSet().size)
        assertEquals(28, swatches.map { it.argb }.toSet().size)
        assertEquals("Coral", AccentColors.swatchNameFor(0xFFFF6F61.toInt()))
        assertNull(AccentColors.swatchNameFor(0xFF123456.toInt()))
    }

    @Test
    fun `saved pair json round trip preserves all pair and slot fields`() {
        val pair = SavedPair(
            id = "pair-uuid-1",
            name = "Sunset Dunes",
            createdAt = 1_700_000_000_000L,
            updatedAt = 1_700_000_500_000L,
            mode = WallpaperMode.ONE_IMAGE,
            lightSlot = SlotDraft(
                origin = SlotOrigin.SOURCE,
                crop = NormalizedCropRect(0.1f, 0.2f, 0.9f, 0.85f),
                blur = 25,
                dim = 18,
                accentArgb = 0xFF009688.toInt(),
            ),
            darkSlot = SlotDraft(
                origin = SlotOrigin.AUTO,
                crop = NormalizedCropRect(0f, 0f, 1f, 1f),
                blur = 60,
                dim = 35,
                accentArgb = null,
            ),
            autoSourceIsDark = false,
            autoStyle = AutoStyle.FLIP,
            autoStrength = 72,
            parallaxEnabled = true,
        )

        val serialized = SavedPairJson.toMap(pair)
        val parsed = SavedPairJson.fromMap(serialized)

        assertNotNull(parsed)
        assertEquals(pair.id, parsed!!.id)
        assertEquals(pair.name, parsed.name)
        assertEquals(pair.createdAt, parsed.createdAt)
        assertEquals(pair.updatedAt, parsed.updatedAt)
        assertEquals(pair.mode, parsed.mode)
        assertEquals(pair.autoSourceIsDark, parsed.autoSourceIsDark)
        assertEquals(pair.autoStyle, parsed.autoStyle)
        assertEquals(pair.autoStrength, parsed.autoStrength)
        assertEquals(pair.parallaxEnabled, parsed.parallaxEnabled)

        assertEquals(pair.lightSlot.origin, parsed.lightSlot.origin)
        assertEquals(pair.lightSlot.blur, parsed.lightSlot.blur)
        assertEquals(pair.lightSlot.dim, parsed.lightSlot.dim)
        assertEquals(pair.lightSlot.accentArgb, parsed.lightSlot.accentArgb)
        assertEquals(pair.lightSlot.crop.left, parsed.lightSlot.crop.left, 0.0001f)
        assertEquals(pair.lightSlot.crop.top, parsed.lightSlot.crop.top, 0.0001f)
        assertEquals(pair.lightSlot.crop.right, parsed.lightSlot.crop.right, 0.0001f)
        assertEquals(pair.lightSlot.crop.bottom, parsed.lightSlot.crop.bottom, 0.0001f)

        assertEquals(pair.darkSlot.origin, parsed.darkSlot.origin)
        assertEquals(pair.darkSlot.blur, parsed.darkSlot.blur)
        assertEquals(pair.darkSlot.dim, parsed.darkSlot.dim)
        assertNull(parsed.darkSlot.accentArgb)

        assertNull(SavedPairJson.fromMap(emptyMap()))
        assertNull(SavedPairJson.fromMap(mapOf("id" to "", "name" to "No id")))
    }

    @Test
    fun `library helpers compute default pair names and storage labels`() {
        val sample = SavedPair(
            id = "1",
            name = "Pair 1",
            createdAt = 1L,
            updatedAt = 1L,
            mode = WallpaperMode.TWO_IMAGES,
            lightSlot = SlotDraft(),
            darkSlot = SlotDraft(),
            autoSourceIsDark = false,
            autoStyle = AutoStyle.SOFT,
            autoStrength = 50,
        )
        assertEquals("Pair 1", LibraryRepository.nextDefaultPairName(emptyList()))
        assertEquals("Pair 2", LibraryRepository.nextDefaultPairName(listOf(sample)))
        assertEquals(
            "Pair 3",
            LibraryRepository.nextDefaultPairName(
                listOf(sample, sample.copy(id = "2", name = "pair 2")),
            ),
        )

        assertEquals("0 KB", LibraryRepository.formatStorageBytes(0L))
        assertEquals("1 KB", LibraryRepository.formatStorageBytes(500L))
        assertEquals("256 KB", LibraryRepository.formatStorageBytes(256L * 1024L))
        assertEquals("2.5 MB", LibraryRepository.formatStorageBytes((2.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun `share import helper detects light and dark roles by filename and falls back to lightness`() {
        assertEquals(DetectedSlotRole.LIGHT, ShareImportHelper.detectRoleFromFileName("desert_light.jpg"))
        assertEquals(DetectedSlotRole.DARK, ShareImportHelper.detectRoleFromFileName("IMG_DARK_MODE.PNG"))
        assertNull(ShareImportHelper.detectRoleFromFileName("light_and_dark.jpg"))
        assertNull(ShareImportHelper.detectRoleFromFileName("IMG_20261207_001.jpg"))
        assertNull(ShareImportHelper.detectRoleFromFileName(null))

        // Explicit filenames take precedence even if lightness values are inverted.
        assertEquals(
            1 to 0,
            ShareImportHelper.assignTwoImageRoles(
                firstName = "wall_dark.jpg",
                secondName = "wall_light.jpg",
                firstMeanLightness = 0.8f,
                secondMeanLightness = 0.2f,
            ),
        )

        // Single filename match determines both slots.
        assertEquals(
            0 to 1,
            ShareImportHelper.assignTwoImageRoles(
                firstName = "morning_light.webp",
                secondName = "IMG_4821.webp",
                firstMeanLightness = 0.3f,
                secondMeanLightness = 0.9f,
            ),
        )

        // Ambiguous or neutral names fall back to mean Oklab lightness (brighter = Light).
        assertEquals(
            1 to 0,
            ShareImportHelper.assignTwoImageRoles(
                firstName = "IMG_001.jpg",
                secondName = "IMG_002.jpg",
                firstMeanLightness = 0.22f,
                secondMeanLightness = 0.78f,
            ),
        )
    }

    @Test
    fun `parallax math gates lock preview and single page launchers and translates smoothly`() {
        assertEquals(1080, ParallaxMath.targetWidthForParallax(1080, parallaxEnabled = false))
        assertEquals(1210, ParallaxMath.targetWidthForParallax(1080, parallaxEnabled = true))

        assertFalse(ParallaxMath.shouldApplyParallax(parallaxEnabled = false, isLockPreview = false, xOffsetStep = 0.25f))
        assertFalse(ParallaxMath.shouldApplyParallax(parallaxEnabled = true, isLockPreview = true, xOffsetStep = 0.25f))
        assertFalse(ParallaxMath.shouldApplyParallax(parallaxEnabled = true, isLockPreview = false, xOffsetStep = 0f))
        assertFalse(ParallaxMath.shouldApplyParallax(parallaxEnabled = true, isLockPreview = false, xOffsetStep = 1f))
        assertFalse(ParallaxMath.shouldApplyParallax(parallaxEnabled = true, isLockPreview = false, xOffsetStep = Float.NaN))
        assertTrue(ParallaxMath.shouldApplyParallax(parallaxEnabled = true, isLockPreview = false, xOffsetStep = 0.333f))

        // 1210x2400 bitmap on 1080x2400 screen -> extraWidth = 130 px.
        val atLeft = ParallaxMath.computeDrawTransform(1210, 2400, 1080, 2400, parallaxActive = true, xOffset = 0f)
        val atCenter = ParallaxMath.computeDrawTransform(1210, 2400, 1080, 2400, parallaxActive = true, xOffset = 0.5f)
        val atRight = ParallaxMath.computeDrawTransform(1210, 2400, 1080, 2400, parallaxActive = true, xOffset = 1f)
        val clamped = ParallaxMath.computeDrawTransform(1210, 2400, 1080, 2400, parallaxActive = true, xOffset = 1.8f)
        val inactive = ParallaxMath.computeDrawTransform(1210, 2400, 1080, 2400, parallaxActive = false, xOffset = 0f)

        assertEquals(1f, atLeft.scale, 0.0001f)
        assertEquals(0f, atLeft.dx, 0.01f)
        assertEquals(-65f, atCenter.dx, 0.01f)
        assertEquals(-130f, atRight.dx, 0.01f)
        assertEquals(-130f, clamped.dx, 0.01f)
        assertEquals(-65f, inactive.dx, 0.01f)
    }

    @Test
    fun `dimAlpha clamps between 0 and 40 percent`() {
        assertEquals(0, WallpaperPipeline.dimAlpha(-10))
        assertEquals(0, WallpaperPipeline.dimAlpha(0))
        assertEquals(51, WallpaperPipeline.dimAlpha(20))
        assertEquals(102, WallpaperPipeline.dimAlpha(40))
        assertEquals(102, WallpaperPipeline.dimAlpha(80))
    }

    @Test
    fun `expressive fallback color schemes meet WCAG text and outline contrast targets`() {
        val schemes = listOf(
            "light" to (ExpressiveLightColorScheme to false),
            "dark" to (ExpressiveDarkColorScheme to true),
        )
        for ((modeName, pair) in schemes) {
            val (base, isDark) = pair
            for (level in ContrastLevel.entries) {
                val scheme = applyContrastLevel(base, isDark = isDark, contrastLevel = level)
                val label = "$modeName/$level"

                val surfaces = listOf(
                    "background" to scheme.background,
                    "surface" to scheme.surface,
                    "surfaceContainerLowest" to scheme.surfaceContainerLowest,
                    "surfaceContainerLow" to scheme.surfaceContainerLow,
                    "surfaceContainer" to scheme.surfaceContainer,
                    "surfaceContainerHigh" to scheme.surfaceContainerHigh,
                    "surfaceContainerHighest" to scheme.surfaceContainerHighest,
                )

                for ((surfaceName, surfaceColor) in surfaces) {
                    val onSurfaceRatio = contrastRatio(scheme.onSurface, surfaceColor)
                    assertTrue(
                        "$label onSurface on $surfaceName must be >= 4.5, got $onSurfaceRatio",
                        onSurfaceRatio >= 4.5,
                    )
                    val onSurfaceVariantRatio = contrastRatio(scheme.onSurfaceVariant, surfaceColor)
                    assertTrue(
                        "$label onSurfaceVariant on $surfaceName must be >= 4.5, got $onSurfaceVariantRatio",
                        onSurfaceVariantRatio >= 4.5,
                    )
                    val outlineRatio = contrastRatio(scheme.outline, surfaceColor)
                    assertTrue(
                        "$label outline on $surfaceName must be >= 3.0, got $outlineRatio",
                        outlineRatio >= 3.0,
                    )
                    val outlineVariantRatio = contrastRatio(scheme.outlineVariant, surfaceColor)
                    assertTrue(
                        "$label outlineVariant on $surfaceName must be >= 3.0, got $outlineVariantRatio",
                        outlineVariantRatio >= 3.0,
                    )
                }

                assertTrue(
                    "$label onPrimary/primary must be >= 4.5",
                    contrastRatio(scheme.onPrimary, scheme.primary) >= 4.5,
                )
                assertTrue(
                    "$label onPrimaryContainer/primaryContainer must be >= 4.5",
                    contrastRatio(scheme.onPrimaryContainer, scheme.primaryContainer) >= 4.5,
                )
                assertTrue(
                    "$label onSecondary/secondary must be >= 4.5",
                    contrastRatio(scheme.onSecondary, scheme.secondary) >= 4.5,
                )
                assertTrue(
                    "$label onSecondaryContainer/secondaryContainer must be >= 4.5",
                    contrastRatio(scheme.onSecondaryContainer, scheme.secondaryContainer) >= 4.5,
                )
                assertTrue(
                    "$label onTertiary/tertiary must be >= 4.5",
                    contrastRatio(scheme.onTertiary, scheme.tertiary) >= 4.5,
                )
                assertTrue(
                    "$label onTertiaryContainer/tertiaryContainer must be >= 4.5",
                    contrastRatio(scheme.onTertiaryContainer, scheme.tertiaryContainer) >= 4.5,
                )
                assertTrue(
                    "$label onError/error must be >= 4.5",
                    contrastRatio(scheme.onError, scheme.error) >= 4.5,
                )
                assertTrue(
                    "$label onErrorContainer/errorContainer must be >= 4.5",
                    contrastRatio(scheme.onErrorContainer, scheme.errorContainer) >= 4.5,
                )
            }
        }
    }

    @Test
    fun `applyContrastLevel strengthens text and outline contrast monotonically`() {
        for ((base, isDark) in listOf(ExpressiveLightColorScheme to false, ExpressiveDarkColorScheme to true)) {
            val std = applyContrastLevel(base, isDark, ContrastLevel.STANDARD)
            val med = applyContrastLevel(base, isDark, ContrastLevel.MEDIUM)
            val high = applyContrastLevel(base, isDark, ContrastLevel.HIGH)

            val stdText = contrastRatio(std.onSurfaceVariant, std.surfaceContainerHighest)
            val medText = contrastRatio(med.onSurfaceVariant, med.surfaceContainerHighest)
            val highText = contrastRatio(high.onSurfaceVariant, high.surfaceContainerHighest)
            assertTrue("Expected text contrast $stdText <= $medText <= $highText", stdText <= medText && medText <= highText)
            assertTrue("Expected high contrast text > std contrast text", highText > stdText)

            val stdOutline = contrastRatio(std.outline, std.surfaceContainerHighest)
            val medOutline = contrastRatio(med.outline, med.surfaceContainerHighest)
            val highOutline = contrastRatio(high.outline, high.surfaceContainerHighest)
            assertTrue("Expected outline contrast $stdOutline <= $medOutline <= $highOutline", stdOutline <= medOutline && medOutline <= highOutline)
            assertTrue("Expected high contrast outline > std contrast outline", highOutline > stdOutline)
        }
    }
}
