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
import com.samfoundsus.dayfall.ui.HomeScreen
import com.samfoundsus.dayfall.ui.HomeViewModel
import com.samfoundsus.dayfall.ui.SettingsScreen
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
                var showSettings by rememberSaveable { mutableStateOf(false) }

                val photoPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickVisualMedia(),
                ) { uri ->
                    if (uri != null) {
                        viewModel.onImagePicked(isDark = pendingPickIsDark, uri = uri)
                    }
                }

                LaunchedEffect(viewModel) {
                    viewModel.snackbarMessages.collect { messageRes ->
                        snackbarHostState.showSnackbar(getString(messageRes))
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

                val cropSession = uiState.cropSession
                when {
                    cropSession != null -> {
                        CropScreen(
                            session = cropSession,
                            onCancel = viewModel::onCropCancel,
                            onDone = viewModel::onCropDone,
                        )
                    }
                    showSettings -> {
                        SettingsScreen(
                            updateState = uiState.updateState,
                            onNavigateBack = { showSettings = false },
                            onCheckForUpdates = viewModel::checkForUpdatesManually,
                            onOpenUpdateUrl = ::openUrlInBrowser,
                        )
                    }
                    else -> {
                        HomeScreen(
                            uiState = uiState,
                            snackbarHostState = snackbarHostState,
                            onModeSelected = viewModel::onModeSelected,
                            onPickImage = { isDark ->
                                pendingPickIsDark = isDark
                                try {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(
                                            ActivityResultContracts.PickVisualMedia.ImageOnly
                                        )
                                    )
                                } catch (_: ActivityNotFoundException) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            getString(R.string.error_image_read)
                                        )
                                    }
                                }
                            },
                            onResetWallpaper = viewModel::onResetWallpaper,
                            onAutoStyleSelected = viewModel::onAutoStyleSelected,
                            onAutoStrengthChanged = viewModel::onAutoStrengthChanged,
                            onAutoStrengthChangeFinished = viewModel::onAutoStrengthChangeFinished,
                            onOpenSettings = { showSettings = true },
                            onSetWallpaperClick = {
                                viewModel.flushPendingAutoRenderThen {
                                    val launched = launchLiveWallpaperPreview()
                                    if (!launched) {
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                getString(R.string.error_no_wallpaper_picker)
                                            )
                                        }
                                    }
                                }
                            },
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
