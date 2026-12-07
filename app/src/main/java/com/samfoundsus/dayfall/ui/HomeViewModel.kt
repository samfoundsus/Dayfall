package com.samfoundsus.dayfall.ui

import android.app.Application
import android.app.WallpaperManager
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.RectF
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.samfoundsus.dayfall.data.ImageLoadFailureReason
import com.samfoundsus.dayfall.data.ImageLoadResult
import com.samfoundsus.dayfall.data.WallpaperRepository
import com.samfoundsus.dayfall.service.DayfallWallpaperService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CropSession(
    val isDark: Boolean,
    val bitmap: Bitmap,
    val isSaving: Boolean = false,
)

data class HomeUiState(
    val isSystemDarkMode: Boolean = false,
    val isDayfallActive: Boolean = false,
    val lightPreview: Bitmap? = null,
    val darkPreview: Bitmap? = null,
    val hasCustomLight: Boolean = false,
    val hasCustomDark: Boolean = false,
    val cropSession: CropSession? = null,
)

/**
 * State holder for the Home and Crop screens.
 * Holds only small preview thumbnails (max 512 px) in state to keep UI memory low.
 *
 * TODO(Phase 3): Support generating light/dark counterparts from one picked image.
 * TODO(Phase 5): Expose manual accent color override state.
 * TODO(Phase 6): Expose saved wallpaper pairs library.
 */
class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = WallpaperRepository(application.applicationContext)

    private val _uiState = MutableStateFlow(readSystemStatus(HomeUiState()))
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<Int>(extraBufferCapacity = 2)
    val snackbarMessages: SharedFlow<Int> = _snackbarMessages.asSharedFlow()

    init {
        loadThumbnails()
    }

    fun refreshStatus() {
        _uiState.update { current -> readSystemStatus(current) }
    }

    fun onImagePicked(isDark: Boolean, uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                repository.decodeUriForCrop(uri)
            }
            when (result) {
                is ImageLoadResult.Success -> {
                    val previousCropBitmap = _uiState.value.cropSession?.bitmap
                    _uiState.update { state ->
                        state.copy(
                            cropSession = CropSession(
                                isDark = isDark,
                                bitmap = result.bitmap,
                                isSaving = false,
                            )
                        )
                    }
                    if (previousCropBitmap != null && previousCropBitmap != result.bitmap) {
                        scheduleBitmapRecycle(previousCropBitmap)
                    }
                }
                is ImageLoadResult.Failure -> {
                    _snackbarMessages.tryEmit(mapFailureToMessageRes(result.reason))
                }
            }
        }
    }

    fun onCropCancel() {
        val bitmapToRelease = _uiState.value.cropSession?.bitmap
        _uiState.update { state -> state.copy(cropSession = null) }
        scheduleBitmapRecycle(bitmapToRelease)
    }

    fun onCropDone(sourceCropRect: RectF) {
        val session = _uiState.value.cropSession ?: return
        if (session.isSaving) return

        _uiState.update { state ->
            state.copy(cropSession = session.copy(isSaving = true))
        }

        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                repository.saveCroppedWallpaper(
                    isDark = session.isDark,
                    sourceBitmap = session.bitmap,
                    sourceCropRect = sourceCropRect,
                )
            }

            if (saved) {
                val updatedThumb = withContext(Dispatchers.IO) {
                    repository.getThumbnail(isDark = session.isDark)
                }
                _uiState.update { state ->
                    if (session.isDark) {
                        state.copy(
                            darkPreview = updatedThumb,
                            hasCustomDark = repository.hasCustomWallpaper(isDark = true),
                            cropSession = null,
                        )
                    } else {
                        state.copy(
                            lightPreview = updatedThumb,
                            hasCustomLight = repository.hasCustomWallpaper(isDark = false),
                            cropSession = null,
                        )
                    }
                }
            } else {
                _uiState.update { state -> state.copy(cropSession = null) }
                _snackbarMessages.tryEmit(R.string.error_image_read)
            }

            // Recycle the source crop bitmap after CropScreen leaves composition and flushes its frame.
            scheduleBitmapRecycle(session.bitmap)
        }
    }

    private fun scheduleBitmapRecycle(bitmap: Bitmap?) {
        if (bitmap == null || bitmap.isRecycled) return
        viewModelScope.launch {
            delay(RECYCLE_DELAY_MS)
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    fun onResetWallpaper(isDark: Boolean) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.resetWallpaper(isDark)
            }
            val restoredThumb = withContext(Dispatchers.IO) {
                repository.getThumbnail(isDark = isDark)
            }
            _uiState.update { state ->
                if (isDark) {
                    state.copy(
                        darkPreview = restoredThumb,
                        hasCustomDark = repository.hasCustomWallpaper(isDark = true),
                    )
                } else {
                    state.copy(
                        lightPreview = restoredThumb,
                        hasCustomLight = repository.hasCustomWallpaper(isDark = false),
                    )
                }
            }
        }
    }

    override fun onCleared() {
        val cropBitmap = _uiState.value.cropSession?.bitmap
        if (cropBitmap != null && !cropBitmap.isRecycled) {
            cropBitmap.recycle()
        }
        super.onCleared()
    }

    private fun loadThumbnails() {
        viewModelScope.launch {
            val (lightBmp, darkBmp, hasLight, hasDark) = withContext(Dispatchers.IO) {
                ThumbnailLoadResult(
                    light = repository.getThumbnail(isDark = false),
                    dark = repository.getThumbnail(isDark = true),
                    hasCustomLight = repository.hasCustomWallpaper(isDark = false),
                    hasCustomDark = repository.hasCustomWallpaper(isDark = true),
                )
            }
            _uiState.update { state ->
                state.copy(
                    lightPreview = lightBmp,
                    darkPreview = darkBmp,
                    hasCustomLight = hasLight,
                    hasCustomDark = hasDark,
                )
            }
        }
    }

    private fun mapFailureToMessageRes(reason: ImageLoadFailureReason): Int {
        return when (reason) {
            ImageLoadFailureReason.TOO_LARGE -> R.string.error_image_too_large
            ImageLoadFailureReason.UNSUPPORTED_FORMAT -> R.string.error_image_unsupported
            ImageLoadFailureReason.READ_ERROR -> R.string.error_image_read
        }
    }

    private fun readSystemStatus(current: HomeUiState): HomeUiState {
        val app = getApplication<Application>()
        val isDark = DayfallWallpaperService.isNightMode(app.resources.configuration)
        val isActive = isDayfallCurrentlySet(app)
        return current.copy(
            isSystemDarkMode = isDark,
            isDayfallActive = isActive,
        )
    }

    private fun isDayfallCurrentlySet(app: Application): Boolean {
        return try {
            val currentInfo = WallpaperManager.getInstance(app).wallpaperInfo ?: return false
            val expectedComponent = ComponentName(app, DayfallWallpaperService::class.java)
            currentInfo.component == expectedComponent
        } catch (_: Exception) {
            false
        }
    }

    private data class ThumbnailLoadResult(
        val light: Bitmap?,
        val dark: Bitmap?,
        val hasCustomLight: Boolean,
        val hasCustomDark: Boolean,
    )

    companion object {
        private const val RECYCLE_DELAY_MS = 100L
    }
}
