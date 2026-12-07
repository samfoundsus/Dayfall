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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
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
import com.samfoundsus.dayfall.ui.theme.DayfallTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: HomeViewModel by viewModels()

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
                val snackbarHostState = remember { SnackbarHostState() }
                val scope = rememberCoroutineScope()
                val lifecycleOwner = LocalLifecycleOwner.current
                var pendingPickIsDark by rememberSaveable { mutableStateOf(false) }
                var pendingPickForEditor by rememberSaveable { mutableStateOf(false) }
                var showSettings by rememberSaveable { mutableStateOf(false) }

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

                LaunchedEffect(viewModel) {
                    viewModel.snackbarMessages.collect { messageRes ->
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
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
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

                    showSettings -> {
                        SettingsScreen(
                            updateState = uiState.updateState,
                            onNavigateBack = { showSettings = false },
                            onOpenWallpaperScreens = ::openWallpaperScreens,
                            onCheckForUpdates = viewModel::checkForUpdatesManually,
                            onOpenUpdateUrl = ::openUrlInBrowser,
                        )
                    }

                    else -> {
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
                            onOpenSettings = { showSettings = true },
                            onApplyClick = viewModel::onApplyDraft,
                            onSetWallpaperClick = {
                                viewModel.onSetWallpaperRequested {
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
}
