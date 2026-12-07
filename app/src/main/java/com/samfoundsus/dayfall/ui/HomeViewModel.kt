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
import com.samfoundsus.dayfall.data.AutoStyle
import com.samfoundsus.dayfall.data.DayfallPreferences
import com.samfoundsus.dayfall.data.ImageLoadFailureReason
import com.samfoundsus.dayfall.data.ImageLoadResult
import com.samfoundsus.dayfall.data.WallpaperMode
import com.samfoundsus.dayfall.data.WallpaperRepository
import com.samfoundsus.dayfall.imagegen.OklabRemapper
import com.samfoundsus.dayfall.service.DayfallWallpaperService
import com.samfoundsus.dayfall.update.ReleaseInfo
import com.samfoundsus.dayfall.update.UpdateCheckResult
import com.samfoundsus.dayfall.update.UpdateChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
    val isAutoSource: Boolean,
    val bitmap: Bitmap,
    val isSaving: Boolean = false,
)

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data object UpToDate : UpdateUiState
    data class Available(val release: ReleaseInfo) : UpdateUiState
    data object Failed : UpdateUiState
}

data class HomeUiState(
    val mode: WallpaperMode = WallpaperMode.TWO_IMAGES,
    val isSystemDarkMode: Boolean = false,
    val isDayfallActive: Boolean = false,
    val lightPreview: Bitmap? = null,
    val darkPreview: Bitmap? = null,
    val hasCustomLight: Boolean = false,
    val hasCustomDark: Boolean = false,
    val hasAutoSource: Boolean = false,
    val autoSourceIsDark: Boolean = false,
    val autoStyle: AutoStyle = AutoStyle.SOFT,
    val autoStrength: Int = DayfallPreferences.DEFAULT_AUTO_STRENGTH,
    val isRegeneratingAuto: Boolean = false,
    val cropSession: CropSession? = null,
    val updateState: UpdateUiState = UpdateUiState.Idle,
)

/**
 * State holder for Home, Crop, and Settings screens.
 * Holds only small thumbnails (<= 512 px) and, while in one-image mode, a single ~360 px source
 * preview copy for live slider adjustments.
 *
 * TODO(Phase 5): Expose manual accent color override state.
 * TODO(Phase 6): Expose saved wallpaper pairs library.
 */
class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = WallpaperRepository(application.applicationContext)
    private val preferences = DayfallPreferences(application.applicationContext)

    private val _uiState = MutableStateFlow(
        readSystemStatus(
            HomeUiState(
                mode = preferences.wallpaperMode,
                autoSourceIsDark = preferences.autoSourceIsDark,
                autoStyle = preferences.autoStyle,
                autoStrength = preferences.autoStrength,
            )
        )
    )
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<Int>(extraBufferCapacity = 2)
    val snackbarMessages: SharedFlow<Int> = _snackbarMessages.asSharedFlow()

    private val _updateSnackbarEvents = MutableSharedFlow<ReleaseInfo>(extraBufferCapacity = 1)
    val updateSnackbarEvents: SharedFlow<ReleaseInfo> = _updateSnackbarEvents.asSharedFlow()

    private var autoSourcePreview: Bitmap? = null
    private var livePreviewJob: Job? = null
    private var fullResRenderJob: Job? = null
    private var pendingFullResRender: Boolean = false

    init {
        loadThumbnailsAndAutoPreview()
        runAutomaticUpdateCheckIfDue()
    }

    fun refreshStatus() {
        _uiState.update { current -> readSystemStatus(current) }
    }

    fun onModeSelected(mode: WallpaperMode) {
        if (_uiState.value.mode == mode) return
        preferences.wallpaperMode = mode
        _uiState.update { it.copy(mode = mode) }

        if (mode == WallpaperMode.ONE_IMAGE) {
            viewModelScope.launch {
                val (hasSource, previewCopy) = withContext(Dispatchers.IO) {
                    val exists = repository.hasAutoSource()
                    val copy = if (exists) repository.loadAutoSourcePreviewCopy() else null
                    exists to copy
                }
                replaceAutoSourcePreview(previewCopy)
                _uiState.update { it.copy(hasAutoSource = hasSource) }
            }
        } else {
            livePreviewJob?.cancel()
            replaceAutoSourcePreview(null)
        }
    }

    fun onImagePicked(isDark: Boolean, uri: Uri) {
        val isAutoMode = _uiState.value.mode == WallpaperMode.ONE_IMAGE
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
                                isAutoSource = isAutoMode,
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
            if (session.isAutoSource) {
                val currentStyle = _uiState.value.autoStyle
                val currentStrength = _uiState.value.autoStrength
                val saveResult = withContext(Dispatchers.Default) {
                    repository.saveAutoSourceWallpaper(
                        sourceBitmap = session.bitmap,
                        sourceCropRect = sourceCropRect,
                        style = currentStyle,
                        strength = currentStrength,
                    )
                }

                if (saveResult.success) {
                    preferences.autoSourceIsDark = saveResult.sourceIsDark
                    pendingFullResRender = false
                    val loaded = withContext(Dispatchers.IO) {
                        AutoReloadBundle(
                            lightThumb = repository.getThumbnail(isDark = false),
                            darkThumb = repository.getThumbnail(isDark = true),
                            sourcePreview = repository.loadAutoSourcePreviewCopy(),
                        )
                    }
                    replaceAutoSourcePreview(loaded.sourcePreview)
                    _uiState.update { state ->
                        state.copy(
                            lightPreview = loaded.lightThumb,
                            darkPreview = loaded.darkThumb,
                            hasCustomLight = true,
                            hasCustomDark = true,
                            hasAutoSource = true,
                            autoSourceIsDark = saveResult.sourceIsDark,
                            cropSession = null,
                        )
                    }
                } else {
                    _uiState.update { state -> state.copy(cropSession = null) }
                    _snackbarMessages.tryEmit(R.string.error_image_read)
                }
            } else {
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
            }

            scheduleBitmapRecycle(session.bitmap)
        }
    }

    fun onAutoStyleSelected(style: AutoStyle) {
        if (_uiState.value.autoStyle == style) return
        preferences.autoStyle = style
        _uiState.update { it.copy(autoStyle = style) }

        if (_uiState.value.hasAutoSource) {
            triggerLivePreviewRemap(style, _uiState.value.autoStrength)
            commitFullResAutoGeneration(style, _uiState.value.autoStrength)
        }
    }

    fun onAutoStrengthChanged(strength: Int) {
        val clamped = strength.coerceIn(0, 100)
        if (_uiState.value.autoStrength == clamped) return
        _uiState.update { it.copy(autoStrength = clamped) }

        if (_uiState.value.hasAutoSource) {
            pendingFullResRender = true
            triggerLivePreviewRemap(_uiState.value.autoStyle, clamped)
        }
    }

    fun onAutoStrengthChangeFinished() {
        val state = _uiState.value
        preferences.autoStrength = state.autoStrength
        if (state.hasAutoSource) {
            commitFullResAutoGeneration(state.autoStyle, state.autoStrength)
        }
    }

    /**
     * Ensures any pending slider adjustment is rendered at full resolution and saved before
     * launching the system live wallpaper preview.
     */
    fun flushPendingAutoRenderThen(onReady: () -> Unit) {
        val state = _uiState.value
        if (state.mode == WallpaperMode.ONE_IMAGE && state.hasAutoSource && pendingFullResRender) {
            preferences.autoStrength = state.autoStrength
            viewModelScope.launch {
                val job = commitFullResAutoGeneration(state.autoStyle, state.autoStrength)
                job?.join()
                onReady()
            }
        } else {
            onReady()
        }
    }

    fun onResetWallpaper(isDark: Boolean) {
        if (_uiState.value.mode == WallpaperMode.ONE_IMAGE) {
            livePreviewJob?.cancel()
            fullResRenderJob?.cancel()
            pendingFullResRender = false
            viewModelScope.launch {
                withContext(Dispatchers.IO) {
                    repository.resetAllWallpapers()
                }
                replaceAutoSourcePreview(null)
                val (lightThumb, darkThumb) = withContext(Dispatchers.IO) {
                    repository.getThumbnail(isDark = false) to repository.getThumbnail(isDark = true)
                }
                _uiState.update { state ->
                    state.copy(
                        lightPreview = lightThumb,
                        darkPreview = darkThumb,
                        hasCustomLight = false,
                        hasCustomDark = false,
                        hasAutoSource = false,
                        isRegeneratingAuto = false,
                    )
                }
            }
            return
        }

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

    fun checkForUpdatesManually() {
        if (_uiState.value.updateState is UpdateUiState.Checking) return
        _uiState.update { it.copy(updateState = UpdateUiState.Checking) }

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                UpdateChecker.checkForUpdate()
            }
            preferences.lastUpdateCheckTimestampMs = System.currentTimeMillis()
            val mapped = when (result) {
                is UpdateCheckResult.UpdateAvailable -> UpdateUiState.Available(result.release)
                UpdateCheckResult.UpToDate -> UpdateUiState.UpToDate
                UpdateCheckResult.Failed -> UpdateUiState.Failed
            }
            _uiState.update { it.copy(updateState = mapped) }
        }
    }

    override fun onCleared() {
        livePreviewJob?.cancel()
        fullResRenderJob?.cancel()
        val cropBitmap = _uiState.value.cropSession?.bitmap
        if (cropBitmap != null && !cropBitmap.isRecycled) {
            cropBitmap.recycle()
        }
        replaceAutoSourcePreview(null)
        super.onCleared()
    }

    private fun triggerLivePreviewRemap(style: AutoStyle, strength: Int) {
        val sourcePreview = autoSourcePreview ?: return
        if (sourcePreview.isRecycled) return
        val sourceIsDark = _uiState.value.autoSourceIsDark
        val generatedIsDark = !sourceIsDark

        livePreviewJob?.cancel()
        livePreviewJob = viewModelScope.launch {
            val remappedPreview = withContext(Dispatchers.Default) {
                if (sourcePreview.isRecycled) return@withContext null
                OklabRemapper.remapBitmap(
                    source = sourcePreview,
                    toDark = generatedIsDark,
                    flip = (style == AutoStyle.FLIP),
                    strength = strength.toFloat(),
                )
            } ?: return@launch

            _uiState.update { state ->
                if (generatedIsDark) {
                    state.copy(darkPreview = remappedPreview)
                } else {
                    state.copy(lightPreview = remappedPreview)
                }
            }
        }
    }

    private fun commitFullResAutoGeneration(style: AutoStyle, strength: Int): Job? {
        val state = _uiState.value
        if (!state.hasAutoSource) return null
        val sourceIsDark = state.autoSourceIsDark
        val generatedIsDark = !sourceIsDark

        fullResRenderJob?.cancel()
        pendingFullResRender = false
        fullResRenderJob = viewModelScope.launch {
            _uiState.update { it.copy(isRegeneratingAuto = true) }
            val ok = withContext(Dispatchers.Default) {
                repository.regenerateAutoCounterpart(
                    sourceIsDark = sourceIsDark,
                    style = style,
                    strength = strength,
                )
            }
            if (ok) {
                val updatedThumb = withContext(Dispatchers.IO) {
                    repository.getThumbnail(isDark = generatedIsDark)
                }
                _uiState.update { current ->
                    if (generatedIsDark) {
                        current.copy(
                            darkPreview = updatedThumb,
                            hasCustomDark = true,
                            isRegeneratingAuto = false,
                        )
                    } else {
                        current.copy(
                            lightPreview = updatedThumb,
                            hasCustomLight = true,
                            isRegeneratingAuto = false,
                        )
                    }
                }
            } else {
                _uiState.update { it.copy(isRegeneratingAuto = false) }
            }
        }
        return fullResRenderJob
    }

    private fun loadThumbnailsAndAutoPreview() {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val hasSource = repository.hasAutoSource()
                val sourcePreview = if (preferences.wallpaperMode == WallpaperMode.ONE_IMAGE && hasSource) {
                    repository.loadAutoSourcePreviewCopy()
                } else {
                    null
                }
                InitialLoadResult(
                    light = repository.getThumbnail(isDark = false),
                    dark = repository.getThumbnail(isDark = true),
                    hasCustomLight = repository.hasCustomWallpaper(isDark = false),
                    hasCustomDark = repository.hasCustomWallpaper(isDark = true),
                    hasAutoSource = hasSource,
                    autoSourcePreview = sourcePreview,
                )
            }
            replaceAutoSourcePreview(loaded.autoSourcePreview)
            _uiState.update { state ->
                state.copy(
                    lightPreview = loaded.light,
                    darkPreview = loaded.dark,
                    hasCustomLight = loaded.hasCustomLight,
                    hasCustomDark = loaded.hasCustomDark,
                    hasAutoSource = loaded.hasAutoSource,
                )
            }
        }
    }

    private fun runAutomaticUpdateCheckIfDue() {
        if (!preferences.shouldRunAutomaticUpdateCheck()) return

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                UpdateChecker.checkForUpdate()
            }
            if (result !is UpdateCheckResult.Failed) {
                preferences.lastUpdateCheckTimestampMs = System.currentTimeMillis()
            }
            if (result is UpdateCheckResult.UpdateAvailable) {
                _uiState.update { it.copy(updateState = UpdateUiState.Available(result.release)) }
                _updateSnackbarEvents.tryEmit(result.release)
            } else if (result is UpdateCheckResult.UpToDate) {
                _uiState.update { it.copy(updateState = UpdateUiState.UpToDate) }
            }
        }
    }

    private fun replaceAutoSourcePreview(newBitmap: Bitmap?) {
        val old = autoSourcePreview
        autoSourcePreview = newBitmap
        if (old != null && old != newBitmap && !old.isRecycled) {
            old.recycle()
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

    private data class InitialLoadResult(
        val light: Bitmap?,
        val dark: Bitmap?,
        val hasCustomLight: Boolean,
        val hasCustomDark: Boolean,
        val hasAutoSource: Boolean,
        val autoSourcePreview: Bitmap?,
    )

    private data class AutoReloadBundle(
        val lightThumb: Bitmap?,
        val darkThumb: Bitmap?,
        val sourcePreview: Bitmap?,
    )

    companion object {
        private const val RECYCLE_DELAY_MS = 100L
    }
}
