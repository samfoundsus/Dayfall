package com.example

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.samfoundsus.dayfall.data.WallpaperRepository
import com.samfoundsus.dayfall.service.DayfallWallpaperService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Dayfall", appName)
    }

    @Test
    fun `repository decodes light and dark bitmaps downsampled`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = WallpaperRepository(context)

        val lightBitmap = repository.getImage(isDark = false, targetWidth = 360, targetHeight = 640)
        val darkBitmap = repository.getImage(isDark = true, targetWidth = 360, targetHeight = 640)

        assertNotNull(lightBitmap)
        assertNotNull(darkBitmap)
        lightBitmap?.recycle()
        darkBitmap?.recycle()
    }

    @Test
    fun `night mode detection respects UI_MODE_NIGHT_MASK`() {
        val darkConfig = Configuration().apply {
            uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL
        }
        val lightConfig = Configuration().apply {
            uiMode = Configuration.UI_MODE_NIGHT_NO or Configuration.UI_MODE_TYPE_NORMAL
        }

        assertTrue(DayfallWallpaperService.isNightMode(darkConfig))
        assertFalse(DayfallWallpaperService.isNightMode(lightConfig))
    }
}
