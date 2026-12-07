package com.samfoundsus.dayfall.service

import android.app.WallpaperColors
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.os.Build
import android.service.wallpaper.WallpaperService
import android.util.Log
import android.view.SurfaceHolder
import androidx.annotation.RequiresApi
import com.samfoundsus.dayfall.data.WallpaperRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.util.concurrent.CopyOnWriteArraySet
import kotlin.math.max

/**
 * Core live wallpaper service for Dayfall.
 *
 * Draws a single static frame whenever the system theme, visibility, surface dimensions,
 * or saved wallpaper files change so battery and memory overhead remain minimal.
 */
class DayfallWallpaperService : WallpaperService() {

    private lateinit var repository: WallpaperRepository
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    // Multiple engines can coexist (e.g., active home screen engine + wallpaper picker preview).
    private val activeEngines = CopyOnWriteArraySet<DayfallEngine>()

    override fun onCreate() {
        super.onCreate()
        repository = WallpaperRepository(applicationContext)

        serviceScope.launch {
            WallpaperRepository.wallpaperVersion
                .drop(1)
                .collect { version ->
                    activeEngines.forEach { engine ->
                        engine.onWallpaperAssetsUpdated(version)
                    }
                }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onCreateEngine(): Engine = DayfallEngine()

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val isDark = isNightMode(newConfig)
        activeEngines.forEach { engine ->
            engine.onThemeChanged(isDark)
        }
    }

    private inner class DayfallEngine : Engine() {

        private val drawPaint = Paint(
            Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG
        )
        private val centerCropMatrix = Matrix()

        // Only the bitmap for the active theme mode is kept in memory.
        private var activeBitmap: Bitmap? = null
        private var activeModeIsDark: Boolean? = null
        private var loadedAssetVersion: Long = -1L

        // Track last drawn mode and asset version so redraws and color notifications never loop.
        private var lastDrawnModeIsDark: Boolean? = null
        private var lastDrawnAssetVersion: Long = -1L

        private var currentColors: WallpaperColors? = null
        private var currentColorsModeIsDark: Boolean? = null
        private var currentColorsAssetVersion: Long = -1L

        private var surfaceWidth: Int = 0
        private var surfaceHeight: Int = 0

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            activeEngines.add(this)
        }

        override fun onSurfaceChanged(
            holder: SurfaceHolder,
            format: Int,
            width: Int,
            height: Int,
        ) {
            super.onSurfaceChanged(holder, format, width, height)
            val dimensionsChanged = width != surfaceWidth || height != surfaceHeight
            surfaceWidth = width
            surfaceHeight = height

            val isDark = isNightMode(resources.configuration)
            val assetVersion = WallpaperRepository.wallpaperVersion.value
            applyWallpaperUpdate(
                holder = holder,
                isDark = isDark,
                assetVersion = assetVersion,
                forceReloadBitmap = dimensionsChanged,
            )
        }

        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            if (!visible) return

            // Re-check system night mode and saved asset version on visibility gain
            // in case a theme toggle or image edit happened while hidden.
            val isDark = isNightMode(resources.configuration)
            val assetVersion = WallpaperRepository.wallpaperVersion.value
            val changed = lastDrawnModeIsDark != isDark ||
                lastDrawnAssetVersion != assetVersion ||
                activeBitmap == null ||
                activeBitmap?.isRecycled == true

            if (changed) {
                applyWallpaperUpdate(
                    holder = surfaceHolder,
                    isDark = isDark,
                    assetVersion = assetVersion,
                    forceReloadBitmap = true,
                )
            } else {
                drawCurrentFrame(surfaceHolder)
            }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            super.onSurfaceDestroyed(holder)
            releaseActiveBitmap()
        }

        override fun onDestroy() {
            activeEngines.remove(this)
            releaseActiveBitmap()
            super.onDestroy()
        }

        fun onThemeChanged(isDark: Boolean) {
            val assetVersion = WallpaperRepository.wallpaperVersion.value
            if (
                lastDrawnModeIsDark == isDark &&
                lastDrawnAssetVersion == assetVersion &&
                activeBitmap != null &&
                activeBitmap?.isRecycled == false
            ) {
                return
            }
            applyWallpaperUpdate(
                holder = surfaceHolder,
                isDark = isDark,
                assetVersion = assetVersion,
                forceReloadBitmap = true,
            )
        }

        fun onWallpaperAssetsUpdated(version: Long) {
            val isDark = isNightMode(resources.configuration)
            if (
                lastDrawnModeIsDark == isDark &&
                lastDrawnAssetVersion == version &&
                activeBitmap != null &&
                activeBitmap?.isRecycled == false
            ) {
                return
            }
            applyWallpaperUpdate(
                holder = surfaceHolder,
                isDark = isDark,
                assetVersion = version,
                forceReloadBitmap = true,
            )
        }

        @RequiresApi(Build.VERSION_CODES.O_MR1)
        override fun onComputeColors(): WallpaperColors? {
            // TODO(Phase 5): Return user-configured manual accent override colors when enabled.
            val isDark = isNightMode(resources.configuration)
            val assetVersion = WallpaperRepository.wallpaperVersion.value

            val cachedColors = currentColors
            if (
                cachedColors != null &&
                currentColorsModeIsDark == isDark &&
                currentColorsAssetVersion == assetVersion
            ) {
                return cachedColors
            }

            // Ensure the bitmap for the active mode is loaded before computing colors,
            // releasing any bitmap from the opposite mode.
            if (
                activeBitmap == null ||
                activeBitmap?.isRecycled == true ||
                activeModeIsDark != isDark ||
                loadedAssetVersion != assetVersion
            ) {
                loadActiveBitmap(isDark, surfaceWidth, surfaceHeight, assetVersion)
            }

            val bitmap = activeBitmap ?: return null
            if (bitmap.isRecycled) return null

            val computed = WallpaperColors.fromBitmap(bitmap)
            currentColors = computed
            currentColorsModeIsDark = isDark
            currentColorsAssetVersion = assetVersion
            return computed
        }

        private fun applyWallpaperUpdate(
            holder: SurfaceHolder,
            isDark: Boolean,
            assetVersion: Long,
            forceReloadBitmap: Boolean,
        ) {
            val modeOrAssetChanged = lastDrawnModeIsDark != isDark ||
                lastDrawnAssetVersion != assetVersion

            // 1. Load the downsampled bitmap for the current mode and release the previous one.
            val needsBitmapLoad = forceReloadBitmap ||
                modeOrAssetChanged ||
                activeBitmap == null ||
                activeBitmap?.isRecycled == true ||
                activeModeIsDark != isDark ||
                loadedAssetVersion != assetVersion

            if (needsBitmapLoad) {
                loadActiveBitmap(isDark, surfaceWidth, surfaceHeight, assetVersion)
            }

            // 2. Draw the loaded bitmap to the wallpaper surface.
            drawCurrentFrame(holder)
            lastDrawnModeIsDark = isDark
            lastDrawnAssetVersion = assetVersion

            // 3. Compute WallpaperColors from that newly loaded bitmap, then notify the system.
            val colorsStale = currentColors == null ||
                currentColorsModeIsDark != isDark ||
                currentColorsAssetVersion != assetVersion

            if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 &&
                (modeOrAssetChanged || colorsStale)
            ) {
                val bitmap = activeBitmap
                if (bitmap != null && !bitmap.isRecycled) {
                    currentColors = WallpaperColors.fromBitmap(bitmap)
                    currentColorsModeIsDark = isDark
                    currentColorsAssetVersion = assetVersion
                    notifyColorsChanged()
                    Log.d(TAG, "Notified WallpaperColors changed for ${modeName(isDark)} mode")
                }
            }
        }

        private fun loadActiveBitmap(isDark: Boolean, width: Int, height: Int, version: Long) {
            val targetWidth = if (width > 0) width else resources.displayMetrics.widthPixels
            val targetHeight = if (height > 0) height else resources.displayMetrics.heightPixels

            val previousBitmap = activeBitmap
            activeBitmap = repository.getImage(
                isDark = isDark,
                targetWidth = targetWidth,
                targetHeight = targetHeight,
            )
            activeModeIsDark = isDark
            loadedAssetVersion = version

            if (previousBitmap != null && previousBitmap != activeBitmap && !previousBitmap.isRecycled) {
                previousBitmap.recycle()
            }
        }

        private fun releaseActiveBitmap() {
            val bitmap = activeBitmap
            activeBitmap = null
            activeModeIsDark = null
            loadedAssetVersion = -1L
            lastDrawnModeIsDark = null
            lastDrawnAssetVersion = -1L
            currentColors = null
            currentColorsModeIsDark = null
            currentColorsAssetVersion = -1L
            if (bitmap != null && !bitmap.isRecycled) {
                bitmap.recycle()
            }
        }

        private fun drawCurrentFrame(holder: SurfaceHolder) {
            if (holder.surface?.isValid != true) return

            var canvas: Canvas? = null
            try {
                canvas = holder.lockCanvas()
                if (canvas != null) {
                    val bitmap = activeBitmap
                    if (bitmap != null && !bitmap.isRecycled) {
                        computeCenterCropMatrix(
                            bitmapWidth = bitmap.width,
                            bitmapHeight = bitmap.height,
                            canvasWidth = canvas.width,
                            canvasHeight = canvas.height,
                            outMatrix = centerCropMatrix,
                        )
                        canvas.drawBitmap(bitmap, centerCropMatrix, drawPaint)
                    } else {
                        val fallbackColor = if (activeModeIsDark == true) Color.BLACK else Color.WHITE
                        canvas.drawColor(fallbackColor)
                    }
                }
            } finally {
                if (canvas != null) {
                    try {
                        holder.unlockCanvasAndPost(canvas)
                    } catch (_: IllegalArgumentException) {
                        // Surface may have been torn down concurrently during a configuration change.
                    }
                }
            }
        }
    }

    companion object {
        private const val TAG = "DayfallWallpaper"

        fun isNightMode(configuration: Configuration): Boolean {
            return (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        }

        private fun modeName(isDark: Boolean): String = if (isDark) "dark" else "light"

        internal fun computeCenterCropMatrix(
            bitmapWidth: Int,
            bitmapHeight: Int,
            canvasWidth: Int,
            canvasHeight: Int,
            outMatrix: Matrix,
        ) {
            outMatrix.reset()
            if (bitmapWidth <= 0 || bitmapHeight <= 0 || canvasWidth <= 0 || canvasHeight <= 0) {
                return
            }
            val scale = max(
                canvasWidth.toFloat() / bitmapWidth.toFloat(),
                canvasHeight.toFloat() / bitmapHeight.toFloat(),
            )
            val dx = (canvasWidth - bitmapWidth * scale) * 0.5f
            val dy = (canvasHeight - bitmapHeight * scale) * 0.5f
            outMatrix.setScale(scale, scale)
            outMatrix.postTranslate(dx, dy)
        }
    }
}
