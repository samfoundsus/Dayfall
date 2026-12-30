package com.samfoundsus.dayfall.ui

import android.app.Application
import android.app.WallpaperManager
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.samfoundsus.dayfall.data.AutoStyle
import com.samfoundsus.dayfall.data.ContrastLevel
import com.samfoundsus.dayfall.data.DayfallPreferences
import com.samfoundsus.dayfall.data.DiscardUndoBackup
import com.samfoundsus.dayfall.data.DraftRepository
import com.samfoundsus.dayfall.data.DraftState
import com.samfoundsus.dayfall.data.ImageLoadFailureReason
import com.samfoundsus.dayfall.data.ImageLoadResult
import com.samfoundsus.dayfall.data.LibraryRepository
import com.samfoundsus.dayfall.data.SavedPair
import com.samfoundsus.dayfall.data.ShareImportHelper
import com.samfoundsus.dayfall.data.SlotDraft
import com.samfoundsus.dayfall.data.SlotOrigin
import com.samfoundsus.dayfall.data.WallpaperMode
import com.samfoundsus.dayfall.imagegen.NormalizedCropRect
import com.samfoundsus.dayfall.imagegen.OklabRemapper
import com.samfoundsus.dayfall.imagegen.SlotRenderParams
import com.samfoundsus.dayfall.imagegen.WallpaperPipeline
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
import kotlin.math.max
import kotlin.math.roundToInt

enum class EditorTool {
    BLUR,
    DIM,
    ACCENT,
    POSITION,
    REPLACE,
}

sealed interface CropTarget {
    val isDark: Boolean

    data class DirectReplace(override val isDark: Boolean) : CropTarget
    data class EditorPosition(override val isDark: Boolean) : CropTarget
    data class EditorReplace(override val isDark: Boolean) : CropTarget
    data object ShareSingleSource : CropTarget {
        override val isDark: Boolean = false
    }
}

data class CropSession(
    val target: CropTarget,
    val titleRes: Int,
    val bitmap: Bitmap,
    val initialCrop: NormalizedCropRect = NormalizedCropRect(),
    val ownsBitmap: Boolean = true,
    val isSaving: Boolean = false,
)

data class EditorSession(
    val isDark: Boolean,
    val workingSlot: SlotDraft,
    val sourcePreview: Bitmap?,
    val renderedPreview: Bitmap?,
    val selectedTool: EditorTool? = EditorTool.BLUR,
    val pendingReplacementBitmap: Bitmap? = null,
    val pendingReplacementBecomesAutoSource: Boolean = false,
    val isSaving: Boolean = false,
)

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data object UpToDate : UpdateUiState
    data class Available(val release: ReleaseInfo) : UpdateUiState
    data object Failed : UpdateUiState
}

data class LoadedPairUndoEvent(
    val pairName: String,
    val backup: DiscardUndoBackup,
)

data class HomeUiState(
    val draft: DraftState = DraftState(),
    val isSystemDarkMode: Boolean = false,
    val isDayfallActive: Boolean = false,
    val isLockScreenDayfall: Boolean? = null,
    val hasDraftAutoSource: Boolean = false,
    val lightPreview: Bitmap? = null,
    val darkPreview: Bitmap? = null,
    val isApplying: Boolean = false,
    val editorSession: EditorSession? = null,
    val cropSession: CropSession? = null,
    val shareImportSession: ShareImportSession? = null,
    val updateState: UpdateUiState = UpdateUiState.Idle,
    val autoCheckUpdates: Boolean = true,
    val contrastLevel: ContrastLevel = ContrastLevel.STANDARD,
) {
    val showLockScreenPrompt: Boolean
        get() = isDayfallActive && isLockScreenDayfall == false
}

/**
 * State holder for Home, SlotEditor, Crop, Share Import, and Settings screens.
 *
 * All editing operations mutate only the persisted DRAFT state and render lightweight (~360 px)
 * previews on [Dispatchers.Default]. Live wallpaper files and `:wallpaper` broadcasts are
 * touched exclusively when the user taps Apply or Set wallpaper.
 */
class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val draftRepo = DraftRepository(application.applicationContext)
    private val libraryRepo = LibraryRepository(application.applicationContext, draftRepo)
    private val preferences: DayfallPreferences = draftRepo.preferences

    private val _uiState = MutableStateFlow(
        readSystemStatus(
            HomeUiState(
                autoCheckUpdates = preferences.autoCheckUpdates,
                contrastLevel = preferences.contrastLevel,
            )
        )
    )
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<Int>(extraBufferCapacity = 2)
    val snackbarMessages: SharedFlow<Int> = _snackbarMessages.asSharedFlow()

    private val _discardUndoEvents = MutableSharedFlow<DiscardUndoBackup>(extraBufferCapacity = 1)
    val discardUndoEvents: SharedFlow<DiscardUndoBackup> = _discardUndoEvents.asSharedFlow()

    private val _loadedPairUndoEvents = MutableSharedFlow<LoadedPairUndoEvent>(extraBufferCapacity = 1)
    val loadedPairUndoEvents: SharedFlow<LoadedPairUndoEvent> = _loadedPairUndoEvents.asSharedFlow()

    private val _updateSnackbarEvents = MutableSharedFlow<ReleaseInfo>(extraBufferCapacity = 1)
    val updateSnackbarEvents: SharedFlow<ReleaseInfo> = _updateSnackbarEvents.asSharedFlow()

    private var autoPreviewJob: Job? = null
    private var editorBlurJob: Job? = null

    init {
        initializeDraftAndPreviews()
        runAutomaticUpdateCheckIfDue()
    }

    fun refreshStatus() {
        _uiState.update { current -> readSystemStatus(current) }
    }

    // region Home screen draft mutations (never touch live files)

    fun onModeSelected(mode: WallpaperMode) {
        val currentDraft = _uiState.value.draft
        if (currentDraft.mode == mode) return

        autoPreviewJob?.cancel()
        viewModelScope.launch {
            val hasAuto = withContext(Dispatchers.IO) { draftRepo.hasDraftAutoSource() }
            val updated = currentDraft.copy(
                mode = mode,
                draftRevision = currentDraft.draftRevision + 1L,
                isPairEdited = currentDraft.sourcePairId != null,
            )
            withContext(Dispatchers.IO) {
                draftRepo.persistDraft(updated)
            }
            _uiState.update { it.copy(draft = updated, hasDraftAutoSource = hasAuto) }
            rerenderBothHomePreviews(updated)
        }
    }

    fun onDirectReplaceImagePicked(isDark: Boolean, uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                draftRepo.decodeUriForCrop(uri)
            }
            when (result) {
                is ImageLoadResult.Success -> {
                    val state = _uiState.value
                    val isNewAutoSource = state.draft.mode == WallpaperMode.ONE_IMAGE &&
                        (!state.hasDraftAutoSource || state.draft.slotFor(isDark).origin == SlotOrigin.SOURCE)
                    val titleRes = when {
                        isNewAutoSource -> R.string.crop_title_source
                        isDark -> R.string.crop_title_dark
                        else -> R.string.crop_title_light
                    }
                    openCropSession(
                        CropSession(
                            target = CropTarget.DirectReplace(isDark),
                            titleRes = titleRes,
                            bitmap = result.bitmap,
                            initialCrop = NormalizedCropRect(),
                            ownsBitmap = true,
                        )
                    )
                }
                is ImageLoadResult.Failure -> {
                    _snackbarMessages.tryEmit(mapFailureToMessageRes(result.reason))
                }
            }
        }
    }

    fun onRegenerateAutomatically(isDark: Boolean) {
        val state = _uiState.value
        val draft = state.draft
        if (draft.mode != WallpaperMode.ONE_IMAGE || !state.hasDraftAutoSource) return

        val oppositeSlot = draft.slotFor(!isDark)
        val restoredSlot = SlotDraft(
            origin = SlotOrigin.AUTO,
            crop = oppositeSlot.crop,
            blur = 0,
        )
        val updated = draft.withSlot(isDark, restoredSlot, incrementRevision = true)

        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                draftRepo.deleteDraftSlotSource(isDark)
                draftRepo.persistDraft(updated)
            }
            _uiState.update { it.copy(draft = updated) }
            rerenderSingleHomePreview(updated, isDark)
        }
    }

    fun onResetWallpaper(isDark: Boolean) {
        val currentDraft = _uiState.value.draft
        autoPreviewJob?.cancel()

        viewModelScope.launch {
            val updated = if (currentDraft.mode == WallpaperMode.ONE_IMAGE) {
                withContext(Dispatchers.IO) {
                    draftRepo.deleteAllDraftSources()
                }
                currentDraft.copy(
                    lightSlot = SlotDraft(),
                    darkSlot = SlotDraft(),
                    draftRevision = currentDraft.draftRevision + 1L,
                    isPairEdited = currentDraft.sourcePairId != null,
                )
            } else {
                withContext(Dispatchers.IO) {
                    draftRepo.deleteDraftSlotSource(isDark)
                }
                currentDraft.withSlot(isDark, SlotDraft(), incrementRevision = true)
            }

            withContext(Dispatchers.IO) {
                draftRepo.persistDraft(updated)
            }
            val hasAuto = withContext(Dispatchers.IO) { draftRepo.hasDraftAutoSource() }
            _uiState.update { it.copy(draft = updated, hasDraftAutoSource = hasAuto) }

            if (currentDraft.mode == WallpaperMode.ONE_IMAGE) {
                rerenderBothHomePreviews(updated)
            } else {
                rerenderSingleHomePreview(updated, isDark)
            }
        }
    }

    fun onAutoStyleSelected(style: AutoStyle) {
        val currentDraft = _uiState.value.draft
        if (currentDraft.autoStyle == style) return

        val updated = currentDraft.copy(
            autoStyle = style,
            draftRevision = currentDraft.draftRevision + 1L,
            isPairEdited = currentDraft.sourcePairId != null,
        )
        _uiState.update { it.copy(draft = updated) }

        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                draftRepo.persistDraft(updated)
            }
        }
        scheduleAutoSlotPreviewRender(updated, debounceMs = 0L)
    }

    fun onAutoStrengthChanged(strength: Int) {
        val clamped = strength.coerceIn(0, 100)
        val currentDraft = _uiState.value.draft
        if (currentDraft.autoStrength == clamped) return

        val updated = currentDraft.copy(
            autoStrength = clamped,
            draftRevision = currentDraft.draftRevision + 1L,
            isPairEdited = currentDraft.sourcePairId != null,
        )
        _uiState.update { it.copy(draft = updated) }
        scheduleAutoSlotPreviewRender(updated, debounceMs = PREVIEW_DEBOUNCE_MS)
    }

    fun onAutoStrengthChangeFinished() {
        val currentDraft = _uiState.value.draft
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                draftRepo.persistDraft(currentDraft)
            }
        }
    }

    fun onParallaxChanged(enabled: Boolean) {
        val currentDraft = _uiState.value.draft
        if (currentDraft.parallaxEnabled == enabled) return

        val updated = currentDraft.copy(
            parallaxEnabled = enabled,
            draftRevision = currentDraft.draftRevision + 1L,
            isPairEdited = currentDraft.sourcePairId != null,
        )
        _uiState.update { it.copy(draft = updated) }
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                draftRepo.persistDraft(updated)
            }
        }
    }

    // endregion

    // region Share from Gallery (draft-only import)

    fun onSharedUrisReceived(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val cappedUris = if (uris.size > 2) {
            _snackbarMessages.tryEmit(R.string.snackbar_share_more_than_two)
            uris.take(2)
        } else {
            uris
        }

        val previousSession = _uiState.value.shareImportSession
        _uiState.update { it.copy(shareImportSession = ShareImportSession.Loading) }
        releaseShareImportBitmaps(previousSession)

        viewModelScope.launch {
            try {
                val decoded = withContext(Dispatchers.IO) {
                    cappedUris.map { uri ->
                        val name = queryDisplayName(uri)
                        when (val result = draftRepo.decodeUriForCrop(uri)) {
                            is ImageLoadResult.Success -> {
                                val bmp = result.bitmap
                                try {
                                    val thumb = scaleBitmapToMaxDim(bmp, DraftRepository.PREVIEW_WIDTH_PX)
                                    val meanL = OklabRemapper.meanOklabLightness(thumb)
                                    Triple(ShareImportItem(uri = uri, displayName = name, thumbnail = thumb), meanL, null)
                                } finally {
                                    if (!bmp.isRecycled) bmp.recycle()
                                }
                            }
                            is ImageLoadResult.Failure -> Triple(null, 0.5f, result.reason)
                        }
                    }
                }

                val firstFailure = decoded.firstOrNull { it.first == null }?.third
                if (firstFailure != null) {
                    decoded.forEach { it.first?.thumbnail?.let(::scheduleBitmapRecycle) }
                    _uiState.update { it.copy(shareImportSession = null) }
                    _snackbarMessages.tryEmit(mapFailureToMessageRes(firstFailure))
                    return@launch
                }

                val validItems = decoded.mapNotNull { entry ->
                    entry.first?.let { it to entry.second }
                }
                when (validItems.size) {
                    1 -> {
                        _uiState.update {
                            it.copy(shareImportSession = ShareImportSession.SingleImage(validItems[0].first))
                        }
                    }
                    2 -> {
                        val (item0, meanL0) = validItems[0]
                        val (item1, meanL1) = validItems[1]
                        val (lightIdx, darkIdx) = ShareImportHelper.assignTwoImageRoles(
                            firstName = item0.displayName,
                            secondName = item1.displayName,
                            firstMeanLightness = meanL0,
                            secondMeanLightness = meanL1,
                        )
                        val lightItem = if (lightIdx == 0) item0 else item1
                        val darkItem = if (darkIdx == 0) item0 else item1
                        _uiState.update {
                            it.copy(
                                shareImportSession = ShareImportSession.TwoImages(
                                    lightItem = lightItem,
                                    darkItem = darkItem,
                                )
                            )
                        }
                    }
                    else -> {
                        _uiState.update { it.copy(shareImportSession = null) }
                        _snackbarMessages.tryEmit(R.string.error_import_failed)
                    }
                }
            } catch (e: Exception) {
                Log.e(LOG_TAG, "Failed preparing shared images for import", e)
                _uiState.update { it.copy(shareImportSession = null) }
                _snackbarMessages.tryEmit(R.string.error_import_failed)
            } catch (oom: OutOfMemoryError) {
                Log.e(LOG_TAG, "OOM preparing shared images for import", oom)
                _uiState.update { it.copy(shareImportSession = null) }
                _snackbarMessages.tryEmit(R.string.error_image_too_large)
            }
        }
    }

    fun onSwapShareImportImages() {
        _uiState.update { state ->
            val current = state.shareImportSession as? ShareImportSession.TwoImages ?: return@update state
            if (current.isImporting) return@update state
            state.copy(
                shareImportSession = current.copy(
                    lightItem = current.darkItem,
                    darkItem = current.lightItem,
                )
            )
        }
    }

    fun onDismissShareImport() {
        val current = _uiState.value.shareImportSession ?: return
        _uiState.update { it.copy(shareImportSession = null) }
        releaseShareImportBitmaps(current)
    }

    fun onConfirmShareImport() {
        when (val session = _uiState.value.shareImportSession) {
            is ShareImportSession.SingleImage -> {
                if (session.isImporting) return
                _uiState.update { it.copy(shareImportSession = session.copy(isImporting = true)) }
                viewModelScope.launch {
                    try {
                        val result = withContext(Dispatchers.IO) {
                            draftRepo.decodeUriForCrop(session.item.uri)
                        }
                        when (result) {
                            is ImageLoadResult.Success -> {
                                _uiState.update { it.copy(shareImportSession = null) }
                                releaseShareImportBitmaps(session)
                                openCropSession(
                                    CropSession(
                                        target = CropTarget.ShareSingleSource,
                                        titleRes = R.string.crop_title_source,
                                        bitmap = result.bitmap,
                                        initialCrop = NormalizedCropRect(),
                                        ownsBitmap = true,
                                    )
                                )
                            }
                            is ImageLoadResult.Failure -> {
                                _uiState.update { it.copy(shareImportSession = null) }
                                releaseShareImportBitmaps(session)
                                _snackbarMessages.tryEmit(mapFailureToMessageRes(result.reason))
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(LOG_TAG, "Failed importing single shared image", e)
                        _uiState.update { it.copy(shareImportSession = null) }
                        releaseShareImportBitmaps(session)
                        _snackbarMessages.tryEmit(R.string.error_import_failed)
                    } catch (oom: OutOfMemoryError) {
                        Log.e(LOG_TAG, "OOM importing single shared image", oom)
                        _uiState.update { it.copy(shareImportSession = null) }
                        releaseShareImportBitmaps(session)
                        _snackbarMessages.tryEmit(R.string.error_image_too_large)
                    }
                }
            }

            is ShareImportSession.TwoImages -> {
                if (session.isImporting) return
                _uiState.update { it.copy(shareImportSession = session.copy(isImporting = true)) }
                val currentDraft = _uiState.value.draft
                viewModelScope.launch {
                    try {
                        val failureRes: Int? = withContext(Dispatchers.IO) {
                            when (val lightResult = draftRepo.decodeUriForCrop(session.lightItem.uri)) {
                                is ImageLoadResult.Failure -> return@withContext mapFailureToMessageRes(lightResult.reason)
                                is ImageLoadResult.Success -> {
                                    val saved = try {
                                        draftRepo.saveDraftSlotSource(isDark = false, bitmap = lightResult.bitmap)
                                    } finally {
                                        if (!lightResult.bitmap.isRecycled) lightResult.bitmap.recycle()
                                    }
                                    if (!saved) return@withContext R.string.error_import_failed
                                }
                            }
                            when (val darkResult = draftRepo.decodeUriForCrop(session.darkItem.uri)) {
                                is ImageLoadResult.Failure -> return@withContext mapFailureToMessageRes(darkResult.reason)
                                is ImageLoadResult.Success -> {
                                    val saved = try {
                                        draftRepo.saveDraftSlotSource(isDark = true, bitmap = darkResult.bitmap)
                                    } finally {
                                        if (!darkResult.bitmap.isRecycled) darkResult.bitmap.recycle()
                                    }
                                    if (!saved) return@withContext R.string.error_import_failed
                                }
                            }
                            null
                        }

                        if (failureRes != null) {
                            _uiState.update { it.copy(shareImportSession = null) }
                            releaseShareImportBitmaps(session)
                            _snackbarMessages.tryEmit(failureRes)
                            return@launch
                        }

                        val updatedDraft = currentDraft.copy(
                            mode = WallpaperMode.TWO_IMAGES,
                            lightSlot = SlotDraft(origin = SlotOrigin.CUSTOM),
                            darkSlot = SlotDraft(origin = SlotOrigin.CUSTOM),
                            draftRevision = currentDraft.draftRevision + 1L,
                            isPairEdited = currentDraft.sourcePairId != null,
                        )
                        val hasAuto = withContext(Dispatchers.IO) {
                            draftRepo.persistDraft(updatedDraft)
                            draftRepo.hasDraftAutoSource()
                        }
                        _uiState.update { state ->
                            state.copy(
                                draft = updatedDraft,
                                hasDraftAutoSource = hasAuto,
                                shareImportSession = null,
                            )
                        }
                        releaseShareImportBitmaps(session)
                        rerenderBothHomePreviews(updatedDraft)
                        _snackbarMessages.tryEmit(R.string.snackbar_imported_apply)
                    } catch (e: Exception) {
                        Log.e(LOG_TAG, "Failed importing two shared images", e)
                        _uiState.update { it.copy(shareImportSession = null) }
                        releaseShareImportBitmaps(session)
                        _snackbarMessages.tryEmit(R.string.error_import_failed)
                    } catch (oom: OutOfMemoryError) {
                        Log.e(LOG_TAG, "OOM importing two shared images", oom)
                        _uiState.update { it.copy(shareImportSession = null) }
                        releaseShareImportBitmaps(session)
                        _snackbarMessages.tryEmit(R.string.error_image_too_large)
                    }
                }
            }

            else -> Unit
        }
    }

    // endregion

    // region Apply / Set wallpaper & Discard / Undo

    fun onApplyDraft(onApplied: () -> Unit = {}) {
        if (_uiState.value.isApplying) return
        val draftSnapshot = _uiState.value.draft
        if (!draftSnapshot.hasUnappliedChanges) return

        _uiState.update { it.copy(isApplying = true) }
        viewModelScope.launch {
            val applied = try {
                withContext(Dispatchers.Default) {
                    draftRepo.applyDraftToLive(draftSnapshot)
                }
            } catch (e: Exception) {
                Log.e(LOG_TAG, "Unexpected failure during Apply", e)
                null
            } catch (oom: OutOfMemoryError) {
                Log.e(LOG_TAG, "OOM during Apply", oom)
                null
            }
            if (applied != null) {
                _uiState.update { state ->
                    // Preserve any newer revision if user somehow raced, otherwise sync cleanly.
                    val syncedDraft = if (state.draft.draftRevision == applied.draftRevision) {
                        applied
                    } else {
                        state.draft.copy(appliedRevision = applied.appliedRevision)
                    }
                    state.copy(draft = syncedDraft, isApplying = false)
                }
                _snackbarMessages.tryEmit(R.string.snackbar_wallpaper_updated)
                onApplied()
            } else {
                _uiState.update { it.copy(isApplying = false) }
                _snackbarMessages.tryEmit(R.string.error_apply_failed)
            }
        }
    }

    /**
     * Updates the current draft's pair reference after the user saves or overwrites a pair.
     */
    fun onPairSavedFromDraft(pair: SavedPair) {
        val currentDraft = _uiState.value.draft
        val synced = currentDraft.copy(
            sourcePairId = pair.id,
            isPairEdited = false,
        )
        _uiState.update { it.copy(draft = synced) }
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                draftRepo.persistDraft(synced)
                if (!synced.hasUnappliedChanges) {
                    preferences.appliedPairId = pair.id
                }
            }
        }
    }

    /**
     * Loads a saved library pair into the DRAFT without touching live files.
     */
    fun onLoadPairIntoDraft(pair: SavedPair, onLoaded: () -> Unit) {
        val currentDraft = _uiState.value.draft
        autoPreviewJob?.cancel()

        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                libraryRepo.loadPairIntoDraft(pair, currentDraft)
            }
            if (loaded == null) {
                _snackbarMessages.tryEmit(R.string.error_load_pair_failed)
                return@launch
            }
            val (newDraft, backup) = loaded
            val hasAuto = withContext(Dispatchers.IO) { draftRepo.hasDraftAutoSource() }
            _uiState.update { it.copy(draft = newDraft, hasDraftAutoSource = hasAuto) }
            rerenderBothHomePreviews(newDraft)
            onLoaded()
            _loadedPairUndoEvents.tryEmit(
                LoadedPairUndoEvent(pairName = pair.name, backup = backup)
            )
        }
    }

    /**
     * Loads a saved pair into the DRAFT and immediately runs the standard full-res Apply pipeline.
     */
    fun onApplyPairNow(pair: SavedPair, onFinished: (Boolean) -> Unit) {
        if (_uiState.value.isApplying) {
            onFinished(false)
            return
        }
        val currentDraft = _uiState.value.draft
        autoPreviewJob?.cancel()
        _uiState.update { it.copy(isApplying = true) }

        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                libraryRepo.loadPairIntoDraft(pair, currentDraft)
            }
            if (loaded == null) {
                _uiState.update { it.copy(isApplying = false) }
                _snackbarMessages.tryEmit(R.string.error_apply_failed)
                onFinished(false)
                return@launch
            }

            val (newDraft, _) = loaded
            val hasAuto = withContext(Dispatchers.IO) { draftRepo.hasDraftAutoSource() }
            _uiState.update { it.copy(draft = newDraft, hasDraftAutoSource = hasAuto) }
            rerenderBothHomePreviews(newDraft)

            val applied = try {
                withContext(Dispatchers.Default) {
                    draftRepo.applyDraftToLive(newDraft)
                }
            } catch (e: Exception) {
                Log.e(LOG_TAG, "Unexpected failure applying pair ${pair.id}", e)
                null
            } catch (oom: OutOfMemoryError) {
                Log.e(LOG_TAG, "OOM applying pair ${pair.id}", oom)
                null
            }
            if (applied != null) {
                _uiState.update { it.copy(draft = applied, isApplying = false) }
                _snackbarMessages.tryEmit(R.string.snackbar_wallpaper_updated)
                onFinished(true)
            } else {
                _uiState.update { it.copy(isApplying = false) }
                _snackbarMessages.tryEmit(R.string.error_apply_failed)
                onFinished(false)
            }
        }
    }

    fun onAutoCheckUpdatesChanged(enabled: Boolean) {
        preferences.autoCheckUpdates = enabled
        _uiState.update { it.copy(autoCheckUpdates = enabled) }
    }

    fun onContrastLevelChanged(level: ContrastLevel) {
        if (_uiState.value.contrastLevel == level) return
        preferences.contrastLevel = level
        _uiState.update { it.copy(contrastLevel = level) }
    }

    fun onSetWallpaperRequested(onReadyToLaunchPicker: () -> Unit) {
        if (_uiState.value.isApplying) return
        val draftSnapshot = _uiState.value.draft

        if (!draftSnapshot.hasUnappliedChanges) {
            onReadyToLaunchPicker()
            return
        }

        _uiState.update { it.copy(isApplying = true) }
        viewModelScope.launch {
            val applied = try {
                withContext(Dispatchers.Default) {
                    draftRepo.applyDraftToLive(draftSnapshot)
                }
            } catch (e: Exception) {
                Log.e(LOG_TAG, "Unexpected failure applying before wallpaper picker", e)
                null
            } catch (oom: OutOfMemoryError) {
                Log.e(LOG_TAG, "OOM applying before wallpaper picker", oom)
                null
            }
            if (applied != null) {
                _uiState.update { state ->
                    state.copy(draft = applied, isApplying = false)
                }
                onReadyToLaunchPicker()
            } else {
                _uiState.update { it.copy(isApplying = false) }
                _snackbarMessages.tryEmit(R.string.error_apply_failed)
            }
        }
    }

    fun onDiscardDraft() {
        val state = _uiState.value
        if (state.isApplying || !state.draft.hasUnappliedChanges) return
        autoPreviewJob?.cancel()

        viewModelScope.launch {
            val (restoredDraft, backup) = withContext(Dispatchers.IO) {
                draftRepo.discardDraftToApplied(state.draft)
            }
            val hasAuto = withContext(Dispatchers.IO) { draftRepo.hasDraftAutoSource() }
            _uiState.update { it.copy(draft = restoredDraft, hasDraftAutoSource = hasAuto) }
            rerenderBothHomePreviews(restoredDraft)
            _discardUndoEvents.tryEmit(backup)
        }
    }

    fun onUndoDiscard(backup: DiscardUndoBackup) {
        autoPreviewJob?.cancel()
        viewModelScope.launch {
            val restoredDraft = withContext(Dispatchers.IO) {
                draftRepo.undoDiscard(backup)
            }
            val hasAuto = withContext(Dispatchers.IO) { draftRepo.hasDraftAutoSource() }
            _uiState.update { it.copy(draft = restoredDraft, hasDraftAutoSource = hasAuto) }
            rerenderBothHomePreviews(restoredDraft)
        }
    }

    fun onDiscardUndoDismissed() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                draftRepo.clearUndoBackup()
            }
        }
    }

    // endregion

    // region Slot Editor (Phase 4)

    fun onOpenEditor(isDark: Boolean) {
        val draft = _uiState.value.draft
        val slot = draft.slotFor(isDark)
        editorBlurJob?.cancel()

        val initialPreview = if (isDark) _uiState.value.darkPreview else _uiState.value.lightPreview
        _uiState.update {
            it.copy(
                editorSession = EditorSession(
                    isDark = isDark,
                    workingSlot = slot,
                    sourcePreview = null,
                    renderedPreview = initialPreview,
                    selectedTool = EditorTool.BLUR,
                )
            )
        }

        viewModelScope.launch {
            val (sourceCopy, rendered) = withContext(Dispatchers.Default) {
                val src = draftRepo.loadSlotSourceForPreview(draft, isDark)
                val preview = if (src != null) {
                    val params = draftRepo.buildSlotRenderParams(draft, isDark)
                    WallpaperPipeline.applyPipeline(
                        source = src,
                        params = params,
                        targetWidth = DraftRepository.PREVIEW_WIDTH_PX,
                    )
                } else {
                    null
                }
                src to preview
            }

            val activeSession = _uiState.value.editorSession
            if (activeSession == null || activeSession.isDark != isDark) {
                scheduleBitmapRecycle(sourceCopy)
                scheduleBitmapRecycle(rendered)
                return@launch
            }

            _uiState.update { state ->
                val current = state.editorSession ?: return@update state
                state.copy(
                    editorSession = current.copy(
                        sourcePreview = sourceCopy,
                        renderedPreview = rendered ?: current.renderedPreview,
                    )
                )
            }
        }
    }

    fun onEditorToolSelected(tool: EditorTool) {
        val session = _uiState.value.editorSession ?: return
        when (tool) {
            EditorTool.BLUR -> {
                _uiState.update { state ->
                    val current = state.editorSession ?: return@update state
                    val nextTool = if (current.selectedTool == EditorTool.BLUR) null else EditorTool.BLUR
                    state.copy(editorSession = current.copy(selectedTool = nextTool))
                }
            }
            EditorTool.DIM -> {
                _uiState.update { state ->
                    val current = state.editorSession ?: return@update state
                    val nextTool = if (current.selectedTool == EditorTool.DIM) null else EditorTool.DIM
                    state.copy(editorSession = current.copy(selectedTool = nextTool))
                }
            }
            EditorTool.ACCENT -> {
                _uiState.update { state ->
                    val current = state.editorSession ?: return@update state
                    val nextTool = if (current.selectedTool == EditorTool.ACCENT) null else EditorTool.ACCENT
                    state.copy(editorSession = current.copy(selectedTool = nextTool))
                }
            }
            EditorTool.POSITION -> {
                launchEditorPositionCrop(session)
            }
            EditorTool.REPLACE -> {
                // Handled by MainActivity launching Photo Picker.
            }
        }
    }

    fun onEditorAccentChanged(accentArgb: Int?) {
        val normalized = accentArgb?.let { it or (0xFF shl 24) }
        _uiState.update { state ->
            val current = state.editorSession ?: return@update state
            if (current.workingSlot.accentArgb == normalized) return@update state
            state.copy(
                editorSession = current.copy(
                    workingSlot = current.workingSlot.copy(accentArgb = normalized),
                ),
            )
        }
    }

    fun onEditorBlurChanged(blur: Int) {
        val clamped = blur.coerceIn(0, 100)
        val session = _uiState.value.editorSession ?: return
        if (session.workingSlot.blur == clamped) return

        val updatedSlot = session.workingSlot.copy(blur = clamped)
        _uiState.update { state ->
            val current = state.editorSession ?: return@update state
            state.copy(editorSession = current.copy(workingSlot = updatedSlot))
        }

        scheduleEditorPreviewRender(debounceMs = PREVIEW_DEBOUNCE_MS)
    }

    fun onEditorDimChanged(dim: Int) {
        val clamped = dim.coerceIn(0, WallpaperPipeline.MAX_DIM_PERCENT)
        val session = _uiState.value.editorSession ?: return
        if (session.workingSlot.dim == clamped) return

        val updatedSlot = session.workingSlot.copy(dim = clamped)
        _uiState.update { state ->
            val current = state.editorSession ?: return@update state
            state.copy(editorSession = current.copy(workingSlot = updatedSlot))
        }

        scheduleEditorPreviewRender(debounceMs = PREVIEW_DEBOUNCE_MS)
    }

    fun onEditorReplaceImagePicked(uri: Uri) {
        val session = _uiState.value.editorSession ?: return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                draftRepo.decodeUriForCrop(uri)
            }
            when (result) {
                is ImageLoadResult.Success -> {
                    val titleRes = if (session.isDark) R.string.crop_title_dark else R.string.crop_title_light
                    openCropSession(
                        CropSession(
                            target = CropTarget.EditorReplace(session.isDark),
                            titleRes = titleRes,
                            bitmap = result.bitmap,
                            initialCrop = NormalizedCropRect(),
                            ownsBitmap = true,
                        )
                    )
                }
                is ImageLoadResult.Failure -> {
                    _snackbarMessages.tryEmit(mapFailureToMessageRes(result.reason))
                }
            }
        }
    }

    fun onEditorCancel() {
        editorBlurJob?.cancel()
        val session = _uiState.value.editorSession ?: return
        _uiState.update { it.copy(editorSession = null) }
        releaseEditorSessionBitmaps(session, homeLight = _uiState.value.lightPreview, homeDark = _uiState.value.darkPreview)
    }

    fun onEditorDone() {
        editorBlurJob?.cancel()
        val session = _uiState.value.editorSession ?: return
        if (session.isSaving) return

        _uiState.update { state ->
            state.copy(editorSession = session.copy(isSaving = true))
        }

        val currentDraft = _uiState.value.draft
        val originalSlot = currentDraft.slotFor(session.isDark)

        viewModelScope.launch {
            var shouldRerenderBoth = false
            val updatedDraft: DraftState? = withContext(Dispatchers.IO) {
                val pendingBitmap = session.pendingReplacementBitmap
                if (pendingBitmap != null && !pendingBitmap.isRecycled) {
                    if (session.pendingReplacementBecomesAutoSource) {
                        val (saved, sourceIsDark) = draftRepo.saveDraftAutoSource(
                            bitmap = pendingBitmap,
                            initialCrop = session.workingSlot.crop,
                        )
                        if (!saved) return@withContext null
                        shouldRerenderBoth = true
                        val sourceSlot = SlotDraft(
                            origin = SlotOrigin.SOURCE,
                            crop = session.workingSlot.crop,
                            blur = session.workingSlot.blur,
                            dim = session.workingSlot.dim,
                            accentArgb = session.workingSlot.accentArgb,
                        )
                        val autoSlot = SlotDraft(
                            origin = SlotOrigin.AUTO,
                            crop = session.workingSlot.crop,
                            blur = 0,
                            dim = 0,
                            accentArgb = null,
                        )
                        currentDraft.copy(
                            lightSlot = if (sourceIsDark) autoSlot else sourceSlot,
                            darkSlot = if (sourceIsDark) sourceSlot else autoSlot,
                            autoSourceIsDark = sourceIsDark,
                            draftRevision = currentDraft.draftRevision + 1L,
                            isPairEdited = currentDraft.sourcePairId != null,
                        )
                    } else {
                        val saved = draftRepo.saveDraftSlotSource(session.isDark, pendingBitmap)
                        if (!saved) return@withContext null
                        val committedSlot = session.workingSlot.copy(origin = SlotOrigin.CUSTOM)
                        currentDraft.withSlot(session.isDark, committedSlot, incrementRevision = true)
                    }
                } else {
                    val changed = session.workingSlot != originalSlot
                    if (!changed) {
                        currentDraft
                    } else {
                        currentDraft.withSlot(session.isDark, session.workingSlot, incrementRevision = true)
                    }
                }
            }

            if (updatedDraft == null) {
                _uiState.update { state ->
                    state.copy(editorSession = session.copy(isSaving = false))
                }
                _snackbarMessages.tryEmit(R.string.error_image_read)
                return@launch
            }

            val changed = updatedDraft.draftRevision != currentDraft.draftRevision
            val hasAuto = withContext(Dispatchers.IO) {
                if (changed) draftRepo.persistDraft(updatedDraft)
                draftRepo.hasDraftAutoSource()
            }

            _uiState.update { state ->
                state.copy(
                    draft = updatedDraft,
                    hasDraftAutoSource = hasAuto,
                    editorSession = null,
                )
            }

            if (changed) {
                if (shouldRerenderBoth) {
                    rerenderBothHomePreviews(updatedDraft)
                } else {
                    rerenderSingleHomePreview(updatedDraft, session.isDark)
                }
            }

            releaseEditorSessionBitmaps(
                session = session,
                homeLight = _uiState.value.lightPreview,
                homeDark = _uiState.value.darkPreview,
            )
        }
    }

    private fun launchEditorPositionCrop(session: EditorSession) {
        val pending = session.pendingReplacementBitmap
        if (pending != null && !pending.isRecycled) {
            val titleRes = if (session.isDark) R.string.crop_title_dark else R.string.crop_title_light
            openCropSession(
                CropSession(
                    target = CropTarget.EditorPosition(session.isDark),
                    titleRes = titleRes,
                    bitmap = pending,
                    initialCrop = session.workingSlot.crop,
                    ownsBitmap = false,
                )
            )
            return
        }

        val draft = _uiState.value.draft
        viewModelScope.launch {
            val source = withContext(Dispatchers.IO) {
                draftRepo.loadSlotSourceForPositioning(draft, session.isDark)
            }
            if (source == null) {
                _snackbarMessages.tryEmit(R.string.error_image_read)
                return@launch
            }
            val titleRes = if (session.isDark) R.string.crop_title_dark else R.string.crop_title_light
            openCropSession(
                CropSession(
                    target = CropTarget.EditorPosition(session.isDark),
                    titleRes = titleRes,
                    bitmap = source,
                    initialCrop = session.workingSlot.crop,
                    ownsBitmap = true,
                )
            )
        }
    }

    private fun scheduleEditorPreviewRender(debounceMs: Long) {
        editorBlurJob?.cancel()
        editorBlurJob = viewModelScope.launch {
            if (debounceMs > 0L) {
                delay(debounceMs)
            }
            val state = _uiState.value
            val session = state.editorSession ?: return@launch
            val sourcePreview = session.sourcePreview ?: return@launch
            if (sourcePreview.isRecycled) return@launch

            val params = buildEditorRenderParams(state.draft, session)
            val rendered = withContext(Dispatchers.Default) {
                if (sourcePreview.isRecycled) return@withContext null
                WallpaperPipeline.applyPipeline(
                    source = sourcePreview,
                    params = params,
                    targetWidth = DraftRepository.PREVIEW_WIDTH_PX,
                )
            } ?: return@launch

            var previousRendered: Bitmap? = null
            _uiState.update { current ->
                val currentEditor = current.editorSession ?: return@update current
                if (currentEditor.isDark != session.isDark) return@update current
                previousRendered = currentEditor.renderedPreview
                current.copy(editorSession = currentEditor.copy(renderedPreview = rendered))
            }

            if (previousRendered != null &&
                previousRendered != rendered &&
                previousRendered != _uiState.value.lightPreview &&
                previousRendered != _uiState.value.darkPreview
            ) {
                scheduleBitmapRecycle(previousRendered)
            }
        }
    }

    private fun buildEditorRenderParams(draft: DraftState, session: EditorSession): SlotRenderParams {
        val slot = session.workingSlot
        val shouldRemap = draft.mode == WallpaperMode.ONE_IMAGE && slot.origin == SlotOrigin.AUTO
        return SlotRenderParams(
            crop = slot.crop,
            applyOklabRemap = shouldRemap,
            remapToDark = session.isDark,
            remapFlip = (draft.autoStyle == AutoStyle.FLIP),
            remapStrength = draft.autoStrength.toFloat(),
            blur = slot.blur.toFloat(),
            dim = slot.dim.coerceIn(0, WallpaperPipeline.MAX_DIM_PERCENT),
        )
    }

    // endregion

    // region Crop flow (shared by Home direct replace, Editor position, Editor replace)

    fun onCropCancel() {
        val session = _uiState.value.cropSession ?: return
        _uiState.update { it.copy(cropSession = null) }
        if (session.ownsBitmap) {
            scheduleBitmapRecycle(session.bitmap)
        }
    }

    fun onCropDone(sourceCropRect: RectF) {
        val cropSession = _uiState.value.cropSession ?: return
        if (cropSession.isSaving) return

        val normalizedCrop = NormalizedCropRect.fromPixelRect(
            pixelRect = sourceCropRect,
            sourceWidth = cropSession.bitmap.width,
            sourceHeight = cropSession.bitmap.height,
        )

        when (val target = cropSession.target) {
            is CropTarget.EditorPosition -> {
                _uiState.update { state ->
                    val editor = state.editorSession
                    val updatedEditor = editor?.copy(
                        workingSlot = editor.workingSlot.copy(crop = normalizedCrop),
                    )
                    state.copy(
                        cropSession = null,
                        editorSession = updatedEditor,
                    )
                }
                if (cropSession.ownsBitmap) {
                    scheduleBitmapRecycle(cropSession.bitmap)
                }
                scheduleEditorPreviewRender(debounceMs = 0L)
            }

            is CropTarget.EditorReplace -> {
                val state = _uiState.value
                val editor = state.editorSession
                if (editor == null) {
                    onCropCancel()
                    return
                }
                val originalOrigin = state.draft.slotFor(target.isDark).origin
                val becomesAutoSource = state.draft.mode == WallpaperMode.ONE_IMAGE &&
                    (!state.hasDraftAutoSource || originalOrigin == SlotOrigin.SOURCE)
                val newOrigin = if (becomesAutoSource) SlotOrigin.SOURCE else SlotOrigin.CUSTOM

                viewModelScope.launch {
                    val newSourcePreview = withContext(Dispatchers.Default) {
                        scaleBitmapToMaxDim(
                            cropSession.bitmap,
                            DraftRepository.PREVIEW_WIDTH_PX * 2,
                        )
                    }
                    val oldPending = editor.pendingReplacementBitmap
                    val oldSourcePreview = editor.sourcePreview

                    _uiState.update { current ->
                        val activeEditor = current.editorSession ?: return@update current.copy(cropSession = null)
                        current.copy(
                            cropSession = null,
                            editorSession = activeEditor.copy(
                                workingSlot = activeEditor.workingSlot.copy(
                                    origin = newOrigin,
                                    crop = normalizedCrop,
                                ),
                                sourcePreview = newSourcePreview,
                                pendingReplacementBitmap = cropSession.bitmap,
                                pendingReplacementBecomesAutoSource = becomesAutoSource,
                            ),
                        )
                    }
                    if (oldPending != null && oldPending != cropSession.bitmap) {
                        scheduleBitmapRecycle(oldPending)
                    }
                    if (oldSourcePreview != null && oldSourcePreview != newSourcePreview) {
                        scheduleBitmapRecycle(oldSourcePreview)
                    }
                    scheduleEditorPreviewRender(debounceMs = 0L)
                }
            }

            is CropTarget.DirectReplace -> {
                _uiState.update { it.copy(cropSession = cropSession.copy(isSaving = true)) }
                val state = _uiState.value
                val draft = state.draft
                val isNewAutoSource = draft.mode == WallpaperMode.ONE_IMAGE &&
                    (!state.hasDraftAutoSource || draft.slotFor(target.isDark).origin == SlotOrigin.SOURCE)

                viewModelScope.launch {
                    var rerenderBoth = false
                    val updatedDraft: DraftState? = withContext(Dispatchers.IO) {
                        if (isNewAutoSource) {
                            val (saved, sourceIsDark) = draftRepo.saveDraftAutoSource(
                                bitmap = cropSession.bitmap,
                                initialCrop = normalizedCrop,
                            )
                            if (!saved) return@withContext null
                            rerenderBoth = true
                            val sourceSlot = SlotDraft(
                                origin = SlotOrigin.SOURCE,
                                crop = normalizedCrop,
                                blur = 0,
                            )
                            val autoSlot = SlotDraft(
                                origin = SlotOrigin.AUTO,
                                crop = normalizedCrop,
                                blur = 0,
                            )
                            draft.copy(
                                lightSlot = if (sourceIsDark) autoSlot else sourceSlot,
                                darkSlot = if (sourceIsDark) sourceSlot else autoSlot,
                                autoSourceIsDark = sourceIsDark,
                                draftRevision = draft.draftRevision + 1L,
                                isPairEdited = draft.sourcePairId != null,
                            )
                        } else {
                            val saved = draftRepo.saveDraftSlotSource(target.isDark, cropSession.bitmap)
                            if (!saved) return@withContext null
                            val newSlot = SlotDraft(
                                origin = SlotOrigin.CUSTOM,
                                crop = normalizedCrop,
                                blur = 0,
                            )
                            draft.withSlot(target.isDark, newSlot, incrementRevision = true)
                        }
                    }

                    if (updatedDraft != null) {
                        val hasAuto = withContext(Dispatchers.IO) {
                            draftRepo.persistDraft(updatedDraft)
                            draftRepo.hasDraftAutoSource()
                        }
                        _uiState.update { current ->
                            current.copy(
                                draft = updatedDraft,
                                hasDraftAutoSource = hasAuto,
                                cropSession = null,
                            )
                        }
                        if (rerenderBoth) {
                            rerenderBothHomePreviews(updatedDraft)
                        } else {
                            rerenderSingleHomePreview(updatedDraft, target.isDark)
                        }
                    } else {
                        _uiState.update { it.copy(cropSession = null) }
                        _snackbarMessages.tryEmit(R.string.error_image_read)
                    }

                    if (cropSession.ownsBitmap) {
                        scheduleBitmapRecycle(cropSession.bitmap)
                    }
                }
            }
            is CropTarget.ShareSingleSource -> {
                _uiState.update { it.copy(cropSession = cropSession.copy(isSaving = true)) }
                val draft = _uiState.value.draft

                viewModelScope.launch {
                    val updatedDraft: DraftState? = try {
                        withContext(Dispatchers.IO) {
                            val (saved, sourceIsDark) = draftRepo.saveDraftAutoSource(
                                bitmap = cropSession.bitmap,
                                initialCrop = normalizedCrop,
                            )
                            if (!saved) return@withContext null
                            val sourceSlot = SlotDraft(
                                origin = SlotOrigin.SOURCE,
                                crop = normalizedCrop,
                                blur = 0,
                                dim = 0,
                            )
                            val autoSlot = SlotDraft(
                                origin = SlotOrigin.AUTO,
                                crop = normalizedCrop,
                                blur = 0,
                                dim = 0,
                            )
                            draft.copy(
                                mode = WallpaperMode.ONE_IMAGE,
                                lightSlot = if (sourceIsDark) autoSlot else sourceSlot,
                                darkSlot = if (sourceIsDark) sourceSlot else autoSlot,
                                autoSourceIsDark = sourceIsDark,
                                draftRevision = draft.draftRevision + 1L,
                                isPairEdited = draft.sourcePairId != null,
                            )
                        }
                    } catch (e: Exception) {
                        Log.e(LOG_TAG, "Failed saving cropped shared source", e)
                        null
                    }

                    if (updatedDraft != null) {
                        val hasAuto = withContext(Dispatchers.IO) {
                            draftRepo.persistDraft(updatedDraft)
                            draftRepo.hasDraftAutoSource()
                        }
                        _uiState.update { current ->
                            current.copy(
                                draft = updatedDraft,
                                hasDraftAutoSource = hasAuto,
                                cropSession = null,
                            )
                        }
                        rerenderBothHomePreviews(updatedDraft)
                        _snackbarMessages.tryEmit(R.string.snackbar_imported_apply)
                    } else {
                        _uiState.update { it.copy(cropSession = null) }
                        _snackbarMessages.tryEmit(R.string.error_import_failed)
                    }

                    if (cropSession.ownsBitmap) {
                        scheduleBitmapRecycle(cropSession.bitmap)
                    }
                }
            }
        }
    }

    private fun openCropSession(newSession: CropSession) {
        val previous = _uiState.value.cropSession
        _uiState.update { it.copy(cropSession = newSession) }
        if (previous != null && previous.ownsBitmap && previous.bitmap != newSession.bitmap) {
            scheduleBitmapRecycle(previous.bitmap)
        }
    }

    // endregion

    // region Updates & lifecycle / memory management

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

    /**
     * Releases UI draft preview bitmaps when the app moves to background or under memory trim.
     * Previews are recreated automatically on [reloadUiBitmapsOnResume].
     */
    fun releaseUiBitmapsForBackground() {
        autoPreviewJob?.cancel()
        val state = _uiState.value
        val oldLight = state.lightPreview
        val oldDark = state.darkPreview
        if (oldLight == null && oldDark == null) return

        val editorRendered = state.editorSession?.renderedPreview
        _uiState.update { current ->
            current.copy(lightPreview = null, darkPreview = null)
        }
        if (oldLight != null && oldLight != editorRendered) {
            scheduleBitmapRecycle(oldLight)
        }
        if (oldDark != null && oldDark != editorRendered && oldDark != oldLight) {
            scheduleBitmapRecycle(oldDark)
        }
    }

    fun reloadUiBitmapsOnResume() {
        val state = _uiState.value
        val needsLight = state.lightPreview == null || state.lightPreview.isRecycled
        val needsDark = state.darkPreview == null || state.darkPreview.isRecycled
        if (needsLight || needsDark) {
            rerenderBothHomePreviews(state.draft)
        }
    }

    override fun onCleared() {
        autoPreviewJob?.cancel()
        editorBlurJob?.cancel()
        val state = _uiState.value
        val crop = state.cropSession
        if (crop != null && crop.ownsBitmap && !crop.bitmap.isRecycled) {
            crop.bitmap.recycle()
        }
        val editor = state.editorSession
        if (editor != null) {
            editor.sourcePreview?.takeIf { !it.isRecycled }?.recycle()
            editor.pendingReplacementBitmap?.takeIf { !it.isRecycled }?.recycle()
            editor.renderedPreview?.takeIf {
                !it.isRecycled && it != state.lightPreview && it != state.darkPreview
            }?.recycle()
        }
        state.lightPreview?.takeIf { !it.isRecycled }?.recycle()
        state.darkPreview?.takeIf { !it.isRecycled }?.recycle()
        when (val share = state.shareImportSession) {
            is ShareImportSession.SingleImage -> share.item.thumbnail.takeIf { !it.isRecycled }?.recycle()
            is ShareImportSession.TwoImages -> {
                share.lightItem.thumbnail.takeIf { !it.isRecycled }?.recycle()
                share.darkItem.thumbnail.takeIf { !it.isRecycled }?.recycle()
            }
            else -> Unit
        }
        super.onCleared()
    }

    // endregion

    // region Private rendering & helpers

    private fun initializeDraftAndPreviews() {
        viewModelScope.launch {
            val (initialDraft, hasAuto) = withContext(Dispatchers.IO) {
                val loaded = draftRepo.initializeAndLoadDraft()
                loaded to draftRepo.hasDraftAutoSource()
            }
            _uiState.update { state ->
                readSystemStatus(
                    state.copy(
                        draft = initialDraft,
                        hasDraftAutoSource = hasAuto,
                    )
                )
            }
            rerenderBothHomePreviews(initialDraft)
        }
    }

    private fun rerenderBothHomePreviews(draft: DraftState) {
        viewModelScope.launch {
            val (lightBmp, darkBmp) = withContext(Dispatchers.Default) {
                val light = draftRepo.renderSlotPreview(draft, isDark = false)
                val dark = draftRepo.renderSlotPreview(draft, isDark = true)
                light to dark
            }
            _uiState.update { state ->
                state.copy(
                    lightPreview = lightBmp ?: state.lightPreview,
                    darkPreview = darkBmp ?: state.darkPreview,
                )
            }
        }
    }

    private fun rerenderSingleHomePreview(draft: DraftState, isDark: Boolean) {
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.Default) {
                draftRepo.renderSlotPreview(draft, isDark = isDark)
            } ?: return@launch
            _uiState.update { state ->
                if (isDark) state.copy(darkPreview = bmp) else state.copy(lightPreview = bmp)
            }
        }
    }

    private fun scheduleAutoSlotPreviewRender(draft: DraftState, debounceMs: Long) {
        if (!draft.hasAnyAutoSlot) return
        val autoIsDark = draft.darkSlot.origin == SlotOrigin.AUTO

        autoPreviewJob?.cancel()
        autoPreviewJob = viewModelScope.launch {
            if (debounceMs > 0L) {
                delay(debounceMs)
            }
            val latestDraft = _uiState.value.draft
            if (!latestDraft.hasAnyAutoSlot) return@launch
            val bmp = withContext(Dispatchers.Default) {
                draftRepo.renderSlotPreview(latestDraft, isDark = autoIsDark)
            } ?: return@launch
            _uiState.update { state ->
                if (autoIsDark) state.copy(darkPreview = bmp) else state.copy(lightPreview = bmp)
            }
        }
    }

    private fun scaleBitmapToMaxDim(source: Bitmap, maxDim: Int): Bitmap {
        val longSide = max(source.width, source.height)
        if (longSide <= maxDim) {
            return source.copy(Bitmap.Config.ARGB_8888, false)
        }
        val scale = maxDim.toFloat() / longSide.toFloat()
        val w = (source.width * scale).roundToInt().coerceAtLeast(1)
        val h = (source.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, w, h, true)
    }

    private fun releaseEditorSessionBitmaps(
        session: EditorSession,
        homeLight: Bitmap?,
        homeDark: Bitmap?,
    ) {
        scheduleBitmapRecycle(session.sourcePreview)
        scheduleBitmapRecycle(session.pendingReplacementBitmap)
        val rendered = session.renderedPreview
        if (rendered != null && rendered != homeLight && rendered != homeDark) {
            scheduleBitmapRecycle(rendered)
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
        val (isHomeActive, isLockActive) = readWallpaperActiveStatus(app)
        return current.copy(
            isSystemDarkMode = isDark,
            isDayfallActive = isHomeActive,
            isLockScreenDayfall = isLockActive,
        )
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            getApplication<Application>().contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            } ?: uri.lastPathSegment
        } catch (_: Exception) {
            uri.lastPathSegment
        }
    }

    private fun releaseShareImportBitmaps(session: ShareImportSession?) {
        when (session) {
            is ShareImportSession.SingleImage -> scheduleBitmapRecycle(session.item.thumbnail)
            is ShareImportSession.TwoImages -> {
                scheduleBitmapRecycle(session.lightItem.thumbnail)
                scheduleBitmapRecycle(session.darkItem.thumbnail)
            }
            else -> Unit
        }
    }

    private fun readWallpaperActiveStatus(app: Application): Pair<Boolean, Boolean?> {
        return try {
            val wm = WallpaperManager.getInstance(app)
            val expectedComponent = ComponentName(app, DayfallWallpaperService::class.java)
            val isHomeActive = wm.wallpaperInfo?.component == expectedComponent
            val isLockActive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                wm.getWallpaperInfo(WallpaperManager.FLAG_LOCK)?.component == expectedComponent
            } else {
                null
            }
            isHomeActive to isLockActive
        } catch (_: Exception) {
            false to null
        }
    }

    companion object {
        private const val LOG_TAG = "Dayfall"
        private const val RECYCLE_DELAY_MS = 100L
        private const val PREVIEW_DEBOUNCE_MS = 50L
    }
}
