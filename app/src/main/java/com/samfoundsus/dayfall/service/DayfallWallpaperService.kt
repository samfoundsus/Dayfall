package com.samfoundsus.dayfall.service

import android.app.WallpaperColors
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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
import androidx.core.content.ContextCompat
import com.samfoundsus.dayfall.data.AccentColors
import com.samfoundsus.dayfall.data.WallpaperRepository
import java.util.concurrent.CopyOnWriteArraySet
import kotlin.math.max

/**
 * Core live wallpaper service for Dayfall, running in its own `:wallpaper` process.
 *
 * Holds at most one screen-sized bitmap while visible, releases it when hidden or under memory
 * pressure, reloads via explicit package-scoped broadcasts from the UI process, and notifies
 * Android whenever the active [WallpaperColors] change.
 */
class DayfallWallpaperService : WallpaperService() {

    private lateinit var repository: WallpaperRepository

    // Multiple engines can coexist (e.g., active home screen engine + wallpaper picker preview).
    private val activeEngines = CopyOnWriteArraySet<DayfallEngine>()

    override fun onCreate() {
        super.onCreate()
        repository = WallpaperRepository(applicationContext)
    }

    override fun onCreateEngine(): Engine = DayfallEngine()

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val isDark = isNightMode(newConfig)
        activeEngines.forEach { engine ->
            engine.onThemeChanged(isDark)
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        Log.d(TAG, "onTrimMemory(level=$level): releasing cached wallpaper bitmaps")
        activeEngines.forEach { engine ->
            engine.dropCachedBitmap()
        }
    }

    private inner class DayfallEngine : Engine() {

        private val drawPaint = Paint(
            Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG
        )
        private val centerCropMatrix = Matrix()

        // Holds only the single bitmap for the active theme while visible.
        private var activeBitmap: Bitmap? = null
        private var activeModeIsDark: Boolean? = null
        private var loadedFileStamp: Long = -1L

        // Tracks last drawn mode and on-disk file stamp so notifications never fire in a loop.
        private var lastDrawnModeIsDark: Boolean? = null
        private var lastDrawnFileStamp: Long = -1L

        private var currentColors: WallpaperColors? = null
        private var currentColorsModeIsDark: Boolean? = null
        private var currentColorsFileStamp: Long = -1L

        private var surfaceWidth: Int = 0
        private var surfaceHeight: Int = 0
        private var engineVisible: Boolean = false
        private var receiverRegistered: Boolean = false

        private val reloadReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == WallpaperRepository.ACTION_WALLPAPER_UPDATED) {
                    onWallpaperUpdatedFromBroadcast()
                }
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            activeEngines.add(this)
            registerReloadReceiver()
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
            val fileStamp = repository.getWallpaperFileStamp(isDark)
            applyWallpaperUpdate(
                holder = holder,
                isDark = isDark,
                fileStamp = fileStamp,
                forceReloadBitmap = dimensionsChanged,
            )
        }

        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            engineVisible = visible

            if (!visible) {
                // Release the bitmap while hidden/screen-off; the system keeps the last drawn frame.
                releaseBitmapOnly()
                return
            }

            // Reload on visibility gain so we always draw the current mode and latest saved file.
            val isDark = isNightMode(resources.configuration)
            val fileStamp = repository.getWallpaperFileStamp(isDark)
            applyWallpaperUpdate(
                holder = surfaceHolder,
                isDark = isDark,
                fileStamp = fileStamp,
                forceReloadBitmap = activeBitmap == null || activeBitmap?.isRecycled == true,
            )
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            super.onSurfaceDestroyed(holder)
            engineVisible = false
            releaseAllState()
        }

        override fun onDestroy() {
            unregisterReloadReceiver()
            activeEngines.remove(this)
            releaseAllState()
            super.onDestroy()
        }

        fun dropCachedBitmap() {
            releaseBitmapOnly()
        }

        fun onThemeChanged(isDark: Boolean) {
            val fileStamp = repository.getWallpaperFileStamp(isDark)
            if (lastDrawnModeIsDark == isDark && lastDrawnFileStamp == fileStamp) {
                return
            }

            applyWallpaperUpdate(
                holder = surfaceHolder,
                isDark = isDark,
                fileStamp = fileStamp,
                forceReloadBitmap = true,
            )

            // If hidden when the theme switched, drop the bitmap immediately after updating colors.
            if (!engineVisible) {
                releaseBitmapOnly()
            }
        }

        private fun onWallpaperUpdatedFromBroadcast() {
            val isDark = isNightMode(resources.configuration)
            val fileStamp = repository.getWallpaperFileStamp(isDark)

            applyWallpaperUpdate(
                holder = surfaceHolder,
                isDark = isDark,
                fileStamp = fileStamp,
                forceReloadBitmap = true,
                forceNotifyColors = true,
            )

            if (!engineVisible) {
                releaseBitmapOnly()
            }
        }

        @RequiresApi(Build.VERSION_CODES.O_MR1)
        override fun onComputeColors(): WallpaperColors? {
            val isDark = isNightMode(resources.configuration)
            val fileStamp = repository.getWallpaperFileStamp(isDark)

            val cachedColors = currentColors
            if (
                cachedColors != null &&
                currentColorsModeIsDark == isDark &&
                currentColorsFileStamp == fileStamp
            ) {
                return cachedColors
            }

            // If the live slot has a manual accent override, build WallpaperColors directly from it.
            val manualAccent = repository.getAccentArgb(isDark)
            if (manualAccent != null) {
                val computed = AccentColors.buildWallpaperColors(manualAccent, isDark)
                currentColors = computed
                currentColorsModeIsDark = isDark
                currentColorsFileStamp = fileStamp
                return computed
            }

            // Auto mode: load the active mode's bitmap first (releasing any previous mode's bitmap),
            // compute colors from it, and drop it again if the engine is currently hidden.
            val needLoad = activeBitmap == null ||
                activeBitmap?.isRecycled == true ||
                activeModeIsDark != isDark ||
                loadedFileStamp != fileStamp
            if (needLoad) {
                loadActiveBitmap(isDark, fileStamp)
            }

            val bitmap = activeBitmap ?: return null
            if (bitmap.isRecycled) return null

            val computed = WallpaperColors.fromBitmap(bitmap)
            currentColors = computed
            currentColorsModeIsDark = isDark
            currentColorsFileStamp = fileStamp

            if (!engineVisible) {
                releaseBitmapOnly()
            }
            return computed
        }

        private fun applyWallpaperUpdate(
            holder: SurfaceHolder,
            isDark: Boolean,
            fileStamp: Long,
            forceReloadBitmap: Boolean,
            forceNotifyColors: Boolean = false,
        ) {
            val modeOrFileChanged = lastDrawnModeIsDark != isDark ||
                lastDrawnFileStamp != fileStamp

            // 1. Release old bitmap and load the downsampled bitmap for the current mode.
            val needsBitmapLoad = forceReloadBitmap ||
                modeOrFileChanged ||
                activeBitmap == null ||
                activeBitmap?.isRecycled == true ||
                activeModeIsDark != isDark ||
                loadedFileStamp != fileStamp

            if (needsBitmapLoad) {
                loadActiveBitmap(isDark, fileStamp)
            }

            // 2. Draw the loaded bitmap to the surface.
            drawCurrentFrame(holder)
            lastDrawnModeIsDark = isDark
            lastDrawnFileStamp = fileStamp

            // 3. Compute WallpaperColors from manual live accent (or newly loaded bitmap), then notify Android.
            val colorsStale = currentColors == null ||
                currentColorsModeIsDark != isDark ||
                currentColorsFileStamp != fileStamp

            if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 &&
                (modeOrFileChanged || colorsStale || forceNotifyColors)
            ) {
                val manualAccent = repository.getAccentArgb(isDark)
                val computed = if (manualAccent != null) {
                    AccentColors.buildWallpaperColors(manualAccent, isDark)
                } else {
                    val bitmap = activeBitmap
                    if (bitmap != null && !bitmap.isRecycled) {
                        WallpaperColors.fromBitmap(bitmap)
                    } else {
                        null
                    }
                }
                if (computed != null) {
                    currentColors = computed
                    currentColorsModeIsDark = isDark
                    currentColorsFileStamp = fileStamp
                    notifyColorsChanged()
                    Log.d(
                        TAG,
                        "Notified WallpaperColors changed for ${modeName(isDark)} mode " +
                            "(manualAccent=${manualAccent != null})",
                    )
                }
            }
        }

        private fun loadActiveBitmap(isDark: Boolean, fileStamp: Long) {
            // Release previous bitmap BEFORE decoding the next one so two bitmaps never coexist.
            releaseBitmapOnly()

            val (screenW, screenH) = repository.getScreenSize()
            val targetWidth = if (surfaceWidth > 0) surfaceWidth else screenW
            val targetHeight = if (surfaceHeight > 0) surfaceHeight else screenH

            activeBitmap = repository.getImage(
                isDark = isDark,
                targetWidth = targetWidth,
                targetHeight = targetHeight,
            )
            activeModeIsDark = isDark
            loadedFileStamp = fileStamp
        }

        private fun releaseBitmapOnly() {
            val bitmap = activeBitmap
            activeBitmap = null
            activeModeIsDark = null
            loadedFileStamp = -1L
            if (bitmap != null && !bitmap.isRecycled) {
                bitmap.recycle()
            }
        }

        private fun releaseAllState() {
            releaseBitmapOnly()
            lastDrawnModeIsDark = null
            lastDrawnFileStamp = -1L
            currentColors = null
            currentColorsModeIsDark = null
            currentColorsFileStamp = -1L
        }

        private fun registerReloadReceiver() {
            if (receiverRegistered) return
            ContextCompat.registerReceiver(
                this@DayfallWallpaperService,
                reloadReceiver,
                IntentFilter(WallpaperRepository.ACTION_WALLPAPER_UPDATED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            receiverRegistered = true
        }

        private fun unregisterReloadReceiver() {
            if (!receiverRegistered) return
            try {
                this@DayfallWallpaperService.unregisterReceiver(reloadReceiver)
            } catch (_: IllegalArgumentException) {
                // Already unregistered.
            }
            receiverRegistered = false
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
        private const val TAG = "Dayfall"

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
