package com.samfoundsus.dayfall

import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.samfoundsus.dayfall.service.DayfallWallpaperService
import com.samfoundsus.dayfall.ui.CropScreen
import com.samfoundsus.dayfall.ui.EditorTool
import com.samfoundsus.dayfall.ui.HomeScreen
import com.samfoundsus.dayfall.ui.HomeViewModel
import com.samfoundsus.dayfall.ui.SettingsScreen
import com.samfoundsus.dayfall.ui.editor.SlotEditorScreen
import com.samfoundsus.dayfall.ui.library.LibraryScreen
import com.samfoundsus.dayfall.ui.library.LibraryViewModel
import com.samfoundsus.dayfall.ui.library.SavePairBottomSheet
import com.samfoundsus.dayfall.ui.library.SavePairSheetState
import com.samfoundsus.dayfall.ui.theme.DayfallTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class AppRoute {
    HOME,
    LIBRARY,
    SETTINGS,
}

class MainActivity : ComponentActivity() {

    private val viewModel: HomeViewModel by viewModels()
    private val libraryViewModel: LibraryViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        viewModel.refreshStatus()

        setContent {
            DayfallTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val libraryUiState by libraryViewModel.uiState.collectAsStateWithLifecycle()
                val snackbarHostState = remember { SnackbarHostState() }
                val scope = rememberCoroutineScope()
                val lifecycleOwner = LocalLifecycleOwner.current
                var pendingPickIsDark by rememberSaveable { mutableStateOf(false) }
                var pendingPickForEditor by rememberSaveable { mutableStateOf(false) }
                var currentRoute by rememberSaveable { mutableStateOf(AppRoute.HOME) }
                var saveSheetState by remember { mutableStateOf<SavePairSheetState?>(null) }

                BackHandler(enabled = saveSheetState != null) {
                    if (!libraryUiState.isSaving) {
                        saveSheetState = null
                    }
                }

                val photoPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickVisualMedia(),
                ) { uri ->
                    if (uri != null) {
                        if (pendingPickForEditor) {
                            viewModel.onEditorReplaceImagePicked(uri)
                        } else {
                            viewModel.onDirectReplaceImagePicked(isDark = pendingPickIsDark, uri = uri)
                        }
                    }
                }

                fun launchPhotoPicker(isDark: Boolean, forEditor: Boolean) {
                    pendingPickIsDark = isDark
                    pendingPickForEditor = forEditor
                    try {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageOnly
                            )
                        )
                    } catch (_: ActivityNotFoundException) {
                        scope.launch {
                            snackbarHostState.showSnackbar(getString(R.string.error_image_read))
                        }
                    }
                }

                fun openWallpaperScreens() {
                    val launched = launchLiveWallpaperPreview()
                    if (!launched) {
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                getString(R.string.error_no_wallpaper_picker)
                            )
                        }
                    }
                }

                fun openSavePairSheet() {
                    saveSheetState = libraryViewModel.buildSaveSheetState(
                        draft = uiState.draft,
                        pairPrefix = getString(R.string.library_default_pair_prefix),
                    )
                }

                LaunchedEffect(viewModel) {
                    viewModel.snackbarMessages.collect { messageRes ->
                        snackbarHostState.showSnackbar(getString(messageRes))
                    }
                }

                LaunchedEffect(libraryViewModel) {
                    libraryViewModel.snackbarMessages.collect { messageRes ->
                        snackbarHostState.showSnackbar(getString(messageRes))
                    }
                }

                LaunchedEffect(viewModel) {
                    viewModel.discardUndoEvents.collect { backup ->
                        val result = snackbarHostState.showSnackbar(
                            message = getString(R.string.snackbar_changes_discarded),
                            actionLabel = getString(R.string.action_undo),
                            duration = SnackbarDuration.Long,
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            viewModel.onUndoDiscard(backup)
                        } else {
                            viewModel.onDiscardUndoDismissed()
                        }
                    }
                }

                LaunchedEffect(viewModel) {
                    viewModel.loadedPairUndoEvents.collect { event ->
                        val result = snackbarHostState.showSnackbar(
                            message = getString(R.string.snackbar_pair_loaded, event.pairName),
                            actionLabel = getString(R.string.action_undo),
                            duration = SnackbarDuration.Long,
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            viewModel.onUndoDiscard(event.backup)
                        } else {
                            viewModel.onDiscardUndoDismissed()
                        }
                    }
                }

                LaunchedEffect(libraryViewModel) {
                    libraryViewModel.deleteUndoEvents.collect { event ->
                        val message = if (event.isClearAll) {
                            getString(R.string.snackbar_library_cleared)
                        } else {
                            getString(R.string.snackbar_pair_deleted, event.pairName.orEmpty())
                        }
                        val autoDismissJob = launch {
                            delay(DELETE_UNDO_TIMEOUT_MS)
                            snackbarHostState.currentSnackbarData?.dismiss()
                        }
                        val result = snackbarHostState.showSnackbar(
                            message = message,
                            actionLabel = getString(R.string.action_undo),
                            duration = SnackbarDuration.Indefinite,
                        )
                        autoDismissJob.cancel()
                        if (result == SnackbarResult.ActionPerformed) {
                            libraryViewModel.undoPendingDelete(event.pairIds)
                        } else {
                            libraryViewModel.commitPendingDelete(event.pairIds)
                        }
                    }
                }

                LaunchedEffect(viewModel) {
                    viewModel.updateSnackbarEvents.collect { release ->
                        val result = snackbarHostState.showSnackbar(
                            message = getString(R.string.snackbar_update_available),
                            actionLabel = getString(R.string.action_update),
                            duration = SnackbarDuration.Long,
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            openUrlInBrowser(release.apkDownloadUrl)
                        }
                    }
                }

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            viewModel.refreshStatus()
                            libraryViewModel.syncAppliedPairId()
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                val cropSession = uiState.cropSession
                val editorSession = uiState.editorSession

                when {
                    cropSession != null -> {
                        CropScreen(
                            session = cropSession,
                            onCancel = viewModel::onCropCancel,
                            onDone = viewModel::onCropDone,
                        )
                    }

                    editorSession != null -> {
                        SlotEditorScreen(
                            session = editorSession,
                            snackbarHostState = snackbarHostState,
                            onClose = viewModel::onEditorCancel,
                            onBlurChanged = viewModel::onEditorBlurChanged,
                            onAccentChanged = viewModel::onEditorAccentChanged,
                            onSelectBlurTool = { viewModel.onEditorToolSelected(EditorTool.BLUR) },
                            onSelectAccentTool = { viewModel.onEditorToolSelected(EditorTool.ACCENT) },
                            onSelectPositionTool = { viewModel.onEditorToolSelected(EditorTool.POSITION) },
                            onSelectReplaceTool = {
                                launchPhotoPicker(isDark = editorSession.isDark, forEditor = true)
                            },
                            onDone = viewModel::onEditorDone,
                        )
                    }

                    else -> {
                        AnimatedContent(
                            targetState = currentRoute,
                            transitionSpec = {
                                val isLibraryHomeTransform =
                                    (initialState == AppRoute.LIBRARY && targetState == AppRoute.HOME) ||
                                        (initialState == AppRoute.HOME && targetState == AppRoute.LIBRARY)
                                if (isLibraryHomeTransform) {
                                    (fadeIn(tween(220)) + scaleIn(initialScale = 0.92f, animationSpec = tween(220)))
                                        .togetherWith(
                                            fadeOut(tween(180)) + scaleOut(targetScale = 0.96f, animationSpec = tween(180))
                                        )
                                } else {
                                    fadeIn(tween(180)).togetherWith(fadeOut(tween(150)))
                                }
                            },
                            label = "dayfall_route_transition",
                        ) { route ->
                            when (route) {
                                AppRoute.LIBRARY -> {
                                    LibraryScreen(
                                        uiState = libraryUiState,
                                        snackbarHostState = snackbarHostState,
                                        onNavigateBack = { currentRoute = AppRoute.HOME },
                                        onSaveCurrentPair = ::openSavePairSheet,
                                        onSelectPair = { pair ->
                                            viewModel.onLoadPairIntoDraft(pair) {
                                                currentRoute = AppRoute.HOME
                                            }
                                        },
                                        onApplyPairNow = { pair ->
                                            libraryViewModel.setApplyingPairId(pair.id)
                                            viewModel.onApplyPairNow(pair) { _ ->
                                                libraryViewModel.setApplyingPairId(null)
                                                libraryViewModel.syncAppliedPairId()
                                            }
                                        },
                                        onRenamePair = libraryViewModel::renamePair,
                                        onDuplicatePair = { pair ->
                                            libraryViewModel.duplicatePair(
                                                pairId = pair.id,
                                                copySuffix = getString(R.string.library_copy_suffix),
                                            )
                                        },
                                        onDeletePair = libraryViewModel::requestDeletePair,
                                    )
                                }

                                AppRoute.SETTINGS -> {
                                    SettingsScreen(
                                        updateState = uiState.updateState,
                                        autoCheckUpdates = uiState.autoCheckUpdates,
                                        hasUnappliedChanges = uiState.draft.hasUnappliedChanges,
                                        savedPairCount = libraryUiState.pairCount,
                                        libraryStorageBytes = libraryUiState.storageBytes,
                                        snackbarHostState = snackbarHostState,
                                        onNavigateBack = { currentRoute = AppRoute.HOME },
                                        onOpenWallpaperScreens = ::openWallpaperScreens,
                                        onResetDraftToLive = viewModel::onDiscardDraft,
                                        onOpenLibrary = {
                                            libraryViewModel.refreshLibrary()
                                            currentRoute = AppRoute.LIBRARY
                                        },
                                        onClearLibrary = libraryViewModel::requestClearLibrary,
                                        onCheckForUpdates = viewModel::checkForUpdatesManually,
                                        onAutoCheckUpdatesChanged = viewModel::onAutoCheckUpdatesChanged,
                                        onOpenUrl = ::openUrlInBrowser,
                                    )
                                }

                                AppRoute.HOME -> {
                                    HomeScreen(
                                        uiState = uiState,
                                        snackbarHostState = snackbarHostState,
                                        onModeSelected = viewModel::onModeSelected,
                                        onEditSlot = viewModel::onOpenEditor,
                                        onReplaceImage = { isDark ->
                                            launchPhotoPicker(isDark = isDark, forEditor = false)
                                        },
                                        onRegenerateAutomatically = viewModel::onRegenerateAutomatically,
                                        onResetWallpaper = viewModel::onResetWallpaper,
                                        onAutoStyleSelected = viewModel::onAutoStyleSelected,
                                        onAutoStrengthChanged = viewModel::onAutoStrengthChanged,
                                        onAutoStrengthChangeFinished = viewModel::onAutoStrengthChangeFinished,
                                        onDiscardChanges = viewModel::onDiscardDraft,
                                        onSavePairClick = ::openSavePairSheet,
                                        onOpenLibrary = {
                                            libraryViewModel.refreshLibrary()
                                            currentRoute = AppRoute.LIBRARY
                                        },
                                        onOpenSettings = {
                                            libraryViewModel.refreshLibrary()
                                            currentRoute = AppRoute.SETTINGS
                                        },
                                        onApplyClick = {
                                            viewModel.onApplyDraft {
                                                libraryViewModel.syncAppliedPairId()
                                            }
                                        },
                                        onSetWallpaperClick = {
                                            viewModel.onSetWallpaperRequested {
                                                libraryViewModel.syncAppliedPairId()
                                                openWallpaperScreens()
                                            }
                                        },
                                        onChangeScreensClick = ::openWallpaperScreens,
                                    )
                                }
                            }
                        }
                    }
                }

                val activeSaveSheet = saveSheetState
                if (activeSaveSheet != null) {
                    SavePairBottomSheet(
                        sheetStateModel = activeSaveSheet,
                        isSaving = libraryUiState.isSaving,
                        onDismiss = { saveSheetState = null },
                        onSaveAsNew = { chosenName ->
                            libraryViewModel.saveDraftAsNew(
                                draft = uiState.draft,
                                name = chosenName,
                                onSuccess = { saved ->
                                    saveSheetState = null
                                    viewModel.onPairSavedFromDraft(saved)
                                    libraryViewModel.syncAppliedPairId()
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            getString(R.string.snackbar_pair_saved, saved.name)
                                        )
                                    }
                                },
                            )
                        },
                        onUpdateExisting = { pairId, chosenName ->
                            libraryViewModel.updateExistingPairFromDraft(
                                pairId = pairId,
                                draft = uiState.draft,
                                name = chosenName,
                                onSuccess = { saved ->
                                    saveSheetState = null
                                    viewModel.onPairSavedFromDraft(saved)
                                    libraryViewModel.syncAppliedPairId()
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            getString(R.string.snackbar_pair_saved, saved.name)
                                        )
                                    }
                                },
                            )
                        },
                        onOpenLibrary = {
                            libraryViewModel.refreshLibrary()
                            currentRoute = AppRoute.LIBRARY
                        },
                    )
                }
            }
        }
    }

    private fun openUrlInBrowser(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: ActivityNotFoundException) {
            // Ignore silently if no browser can handle the link.
        }
    }

    private fun launchLiveWallpaperPreview(): Boolean {
        val directIntent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
            putExtra(
                WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                ComponentName(this@MainActivity, DayfallWallpaperService::class.java),
            )
        }
        return try {
            startActivity(directIntent)
            true
        } catch (_: ActivityNotFoundException) {
            try {
                startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
                true
            } catch (_: ActivityNotFoundException) {
                false
            }
        }
    }

    companion object {
        private const val DELETE_UNDO_TIMEOUT_MS = 5_000L
    }
}
