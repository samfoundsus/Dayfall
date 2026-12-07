package com.samfoundsus.dayfall.ui.library

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.samfoundsus.dayfall.data.DayfallPreferences
import com.samfoundsus.dayfall.data.DraftState
import com.samfoundsus.dayfall.data.LibraryRepository
import com.samfoundsus.dayfall.data.SavePairResult
import com.samfoundsus.dayfall.data.SavedPair
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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

data class LibraryDeleteUndoEvent(
    val pairIds: Set<String>,
    val isClearAll: Boolean,
    val pairName: String?,
)

data class SavePairSheetState(
    val defaultName: String,
    val existingPairId: String? = null,
    val existingPairName: String? = null,
    val isLimitReached: Boolean = false,
) {
    val canUpdateExisting: Boolean
        get() = existingPairId != null && existingPairName != null
}

data class LibraryUiState(
    val pairs: List<SavedPair> = emptyList(),
    val thumbnails: Map<String, Pair<Bitmap?, Bitmap?>> = emptyMap(),
    val appliedPairId: String? = null,
    val storageBytes: Long = 0L,
    val isSaving: Boolean = false,
    val applyingPairId: String? = null,
) {
    val pairCount: Int get() = pairs.size
    val isLimitReached: Boolean get() = pairs.size >= LibraryRepository.MAX_SAVED_PAIRS
}

/**
 * State holder for the Saved Pairs Library screen, Save/Rename sheets, storage statistics,
 * and deferred 5-second Undo deletion.
 */
class LibraryViewModel(application: Application) : AndroidViewModel(application) {

    private val libraryRepo = LibraryRepository(application.applicationContext)
    private val preferences = DayfallPreferences(application.applicationContext)

    private var allLoadedPairs: List<SavedPair> = emptyList()
    private var pendingDeleteIds: Set<String> = emptySet()

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<Int>(extraBufferCapacity = 2)
    val snackbarMessages: SharedFlow<Int> = _snackbarMessages.asSharedFlow()

    private val _deleteUndoEvents = MutableSharedFlow<LibraryDeleteUndoEvent>(extraBufferCapacity = 1)
    val deleteUndoEvents: SharedFlow<LibraryDeleteUndoEvent> = _deleteUndoEvents.asSharedFlow()

    init {
        refreshLibrary()
    }

    fun refreshLibrary() {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val pairs = libraryRepo.listPairs()
                val thumbs = buildMap<String, Pair<Bitmap?, Bitmap?>> {
                    pairs.forEach { pair ->
                        if (pair.id !in pendingDeleteIds) {
                            put(pair.id, libraryRepo.loadPairThumbnails(pair.id))
                        }
                    }
                }
                val bytes = libraryRepo.computeStorageBytes(excludeIds = pendingDeleteIds)
                Triple(pairs, thumbs, bytes)
            }
            allLoadedPairs = loaded.first
            val visible = allLoadedPairs.filter { it.id !in pendingDeleteIds }
            val activeId = preferences.appliedPairId?.takeIf { id -> visible.any { it.id == id } }
            val previousThumbs = _uiState.value.thumbnails
            _uiState.update { state ->
                state.copy(
                    pairs = visible,
                    thumbnails = loaded.second,
                    appliedPairId = activeId,
                    storageBytes = loaded.third,
                )
            }
            scheduleRecycleThumbnails(previousThumbs, keep = loaded.second)
        }
    }

    /**
     * Releases all cached library thumbnail bitmaps when the UI moves to background or under
     * memory pressure. Thumbnails reload automatically when returning to the foreground.
     */
    fun releaseThumbnailsForBackground() {
        val previous = _uiState.value.thumbnails
        if (previous.isEmpty()) return
        _uiState.update { it.copy(thumbnails = emptyMap()) }
        scheduleRecycleThumbnails(previous, keep = emptyMap())
    }

    fun reloadThumbnailsIfNeeded() {
        val state = _uiState.value
        if (state.pairs.isNotEmpty() && state.thumbnails.isEmpty()) {
            refreshLibrary()
        }
    }

    fun buildSaveSheetState(draft: DraftState, pairPrefix: String): SavePairSheetState {
        val visible = allLoadedPairs.filter { it.id !in pendingDeleteIds }
        val existing = draft.sourcePairId?.let { id -> visible.firstOrNull { it.id == id } }
        val offerUpdate = existing != null && draft.isPairEdited
        val defaultName = if (offerUpdate) {
            existing.name
        } else {
            LibraryRepository.nextDefaultPairName(visible, prefix = pairPrefix)
        }
        return SavePairSheetState(
            defaultName = defaultName,
            existingPairId = if (offerUpdate) existing.id else null,
            existingPairName = if (offerUpdate) existing.name else null,
            isLimitReached = visible.size >= LibraryRepository.MAX_SAVED_PAIRS,
        )
    }

    fun saveDraftAsNew(
        draft: DraftState,
        name: String,
        onSuccess: (SavedPair) -> Unit,
    ) {
        if (_uiState.value.isSaving) return
        _uiState.update { it.copy(isSaving = true) }

        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                libraryRepo.saveDraftAsNewPair(
                    draft = draft,
                    name = name,
                    excludeIdsForLimit = pendingDeleteIds,
                )
            }
            _uiState.update { it.copy(isSaving = false) }
            when (result) {
                is SavePairResult.Success -> {
                    refreshLibrary()
                    onSuccess(result.pair)
                }
                SavePairResult.LimitReached -> {
                    _snackbarMessages.tryEmit(R.string.library_limit_reached_short)
                }
                SavePairResult.Failed -> {
                    _snackbarMessages.tryEmit(R.string.error_save_pair_failed)
                }
            }
        }
    }

    fun updateExistingPairFromDraft(
        pairId: String,
        draft: DraftState,
        name: String,
        onSuccess: (SavedPair) -> Unit,
    ) {
        if (_uiState.value.isSaving) return
        _uiState.update { it.copy(isSaving = true) }

        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                libraryRepo.updateExistingPair(pairId = pairId, draft = draft, name = name)
            }
            _uiState.update { it.copy(isSaving = false) }
            when (result) {
                is SavePairResult.Success -> {
                    refreshLibrary()
                    onSuccess(result.pair)
                }
                SavePairResult.LimitReached -> {
                    _snackbarMessages.tryEmit(R.string.library_limit_reached_short)
                }
                SavePairResult.Failed -> {
                    _snackbarMessages.tryEmit(R.string.error_save_pair_failed)
                }
            }
        }
    }

    fun renamePair(pairId: String, newName: String) {
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) {
                libraryRepo.renamePair(pairId, newName)
            }
            if (updated != null) {
                refreshLibrary()
            } else {
                _snackbarMessages.tryEmit(R.string.error_save_pair_failed)
            }
        }
    }

    fun duplicatePair(pairId: String, copySuffix: String) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                libraryRepo.duplicatePair(
                    pairId = pairId,
                    copySuffix = copySuffix,
                    excludeIdsForLimit = pendingDeleteIds,
                )
            }
            when (result) {
                is SavePairResult.Success -> refreshLibrary()
                SavePairResult.LimitReached -> {
                    _snackbarMessages.tryEmit(R.string.library_limit_reached_short)
                }
                SavePairResult.Failed -> {
                    _snackbarMessages.tryEmit(R.string.error_save_pair_failed)
                }
            }
        }
    }

    fun requestDeletePair(pair: SavedPair) {
        flushAnyExistingPendingDelete()
        val ids = setOf(pair.id)
        pendingDeleteIds = ids
        updateVisibleStateAfterPendingDeleteChange()
        _deleteUndoEvents.tryEmit(
            LibraryDeleteUndoEvent(
                pairIds = ids,
                isClearAll = false,
                pairName = pair.name,
            )
        )
    }

    fun requestClearLibrary() {
        val currentVisible = allLoadedPairs.filter { it.id !in pendingDeleteIds }
        if (currentVisible.isEmpty()) return

        flushAnyExistingPendingDelete()
        val ids = currentVisible.map { it.id }.toSet()
        pendingDeleteIds = ids
        updateVisibleStateAfterPendingDeleteChange()
        _deleteUndoEvents.tryEmit(
            LibraryDeleteUndoEvent(
                pairIds = ids,
                isClearAll = true,
                pairName = null,
            )
        )
    }

    fun undoPendingDelete(ids: Set<String>) {
        if (pendingDeleteIds != ids) return
        pendingDeleteIds = emptySet()
        updateVisibleStateAfterPendingDeleteChange()
    }

    fun commitPendingDelete(ids: Set<String>) {
        if (pendingDeleteIds != ids) return
        pendingDeleteIds = emptySet()
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                libraryRepo.deletePairFiles(ids)
            }
            refreshLibrary()
        }
    }

    fun setApplyingPairId(pairId: String?) {
        _uiState.update { it.copy(applyingPairId = pairId) }
    }

    fun syncAppliedPairId() {
        val visible = _uiState.value.pairs
        val activeId = preferences.appliedPairId?.takeIf { id -> visible.any { it.id == id } }
        _uiState.update { it.copy(appliedPairId = activeId) }
    }

    override fun onCleared() {
        val leftover = pendingDeleteIds
        if (leftover.isNotEmpty()) {
            pendingDeleteIds = emptySet()
            cleanupScope.launch {
                libraryRepo.deletePairFiles(leftover)
            }
        }
        _uiState.value.thumbnails.values.forEach { (light, dark) ->
            light?.takeIf { !it.isRecycled }?.recycle()
            dark?.takeIf { !it.isRecycled }?.recycle()
        }
        super.onCleared()
    }

    private fun scheduleRecycleThumbnails(
        old: Map<String, Pair<Bitmap?, Bitmap?>>,
        keep: Map<String, Pair<Bitmap?, Bitmap?>>,
    ) {
        if (old.isEmpty()) return
        val keptSet = HashSet<Bitmap>()
        keep.values.forEach { (l, d) ->
            if (l != null) keptSet.add(l)
            if (d != null) keptSet.add(d)
        }
        val toRecycle = ArrayList<Bitmap>()
        old.values.forEach { (l, d) ->
            if (l != null && !l.isRecycled && l !in keptSet) toRecycle.add(l)
            if (d != null && !d.isRecycled && d !in keptSet) toRecycle.add(d)
        }
        if (toRecycle.isEmpty()) return
        viewModelScope.launch {
            delay(100L)
            toRecycle.forEach { bmp ->
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
    }

    private fun flushAnyExistingPendingDelete() {
        val old = pendingDeleteIds
        if (old.isNotEmpty()) {
            pendingDeleteIds = emptySet()
            viewModelScope.launch {
                withContext(Dispatchers.IO) {
                    libraryRepo.deletePairFiles(old)
                }
            }
        }
    }

    private fun updateVisibleStateAfterPendingDeleteChange() {
        val visible = allLoadedPairs.filter { it.id !in pendingDeleteIds }
        val activeId = preferences.appliedPairId?.takeIf { id -> visible.any { it.id == id } }
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) {
                libraryRepo.computeStorageBytes(excludeIds = pendingDeleteIds)
            }
            _uiState.update { state ->
                state.copy(
                    pairs = visible,
                    appliedPairId = activeId,
                    storageBytes = bytes,
                )
            }
        }
    }

    companion object {
        private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
