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
import com.samfoundsus.dayfall.data.WallpaperRepository
import com.samfoundsus.dayfall.service.DayfallWallpaperService
import kotlinx.coroutines.Dispatchers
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
        loadPreviews()
    }

    fun refreshStatus() {
        _uiState.update { current -> readSystemStatus(current) }
    }

    fun onImagePicked(isDark: Boolean, uri: Uri) {
        viewModelScope.launch {
            val decoded = withContext(Dispatchers.IO) {
                repository.decodeUriForCrop(uri)
            }
            if (decoded == null) {
                _snackbarMessages.tryEmit(R.string.error_load_image)
            } else {
                _uiState.update { state ->
                    state.copy(
                        cropSession = CropSession(
                            isDark = isDark,
                            bitmap = decoded,
                            isSaving = false,
                        )
                    )
                }
            }
        }
    }

    fun onCropCancel() {
        _uiState.update { state -> state.copy(cropSession = null) }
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
                val updatedPreview = withContext(Dispatchers.IO) {
                    repository.getImage(
                        isDark = session.isDark,
                        targetWidth = PREVIEW_TARGET_WIDTH,
                        targetHeight = PREVIEW_TARGET_HEIGHT,
                    )
                }
                _uiState.update { state ->
                    if (session.isDark) {
                        state.copy(
                            darkPreview = updatedPreview,
                            hasCustomDark = repository.hasCustomWallpaper(isDark = true),
                            cropSession = null,
                        )
                    } else {
                        state.copy(
                            lightPreview = updatedPreview,
                            hasCustomLight = repository.hasCustomWallpaper(isDark = false),
                            cropSession = null,
                        )
                    }
                }
            } else {
                _uiState.update { state -> state.copy(cropSession = null) }
                _snackbarMessages.tryEmit(R.string.error_load_image)
            }
        }
    }

    fun onResetWallpaper(isDark: Boolean) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.resetWallpaper(isDark)
            }
            val restoredPreview = withContext(Dispatchers.IO) {
                repository.getImage(
                    isDark = isDark,
                    targetWidth = PREVIEW_TARGET_WIDTH,
                    targetHeight = PREVIEW_TARGET_HEIGHT,
                )
            }
            _uiState.update { state ->
                if (isDark) {
                    state.copy(
                        darkPreview = restoredPreview,
                        hasCustomDark = repository.hasCustomWallpaper(isDark = true),
                    )
                } else {
                    state.copy(
                        lightPreview = restoredPreview,
                        hasCustomLight = repository.hasCustomWallpaper(isDark = false),
                    )
                }
            }
        }
    }

    private fun loadPreviews() {
        viewModelScope.launch {
            val (lightBmp, darkBmp, hasLight, hasDark) = withContext(Dispatchers.IO) {
                PreviewLoadResult(
                    light = repository.getImage(
                        isDark = false,
                        targetWidth = PREVIEW_TARGET_WIDTH,
                        targetHeight = PREVIEW_TARGET_HEIGHT,
                    ),
                    dark = repository.getImage(
                        isDark = true,
                        targetWidth = PREVIEW_TARGET_WIDTH,
                        targetHeight = PREVIEW_TARGET_HEIGHT,
                    ),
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

    private data class PreviewLoadResult(
        val light: Bitmap?,
        val dark: Bitmap?,
        val hasCustomLight: Boolean,
        val hasCustomDark: Boolean,
    )

    companion object {
        private const val PREVIEW_TARGET_WIDTH = 540
        private const val PREVIEW_TARGET_HEIGHT = 1170
    }
}
