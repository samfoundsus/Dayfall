package com.samfoundsus.dayfall.ui

import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.R
import com.samfoundsus.dayfall.data.AutoStyle
import com.samfoundsus.dayfall.data.WallpaperMode
import com.samfoundsus.dayfall.ui.theme.DayfallTheme
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    snackbarHostState: SnackbarHostState,
    onModeSelected: (WallpaperMode) -> Unit,
    onPickImage: (isDark: Boolean) -> Unit,
    onResetWallpaper: (isDark: Boolean) -> Unit,
    onAutoStyleSelected: (AutoStyle) -> Unit,
    onAutoStrengthChanged: (Int) -> Unit,
    onAutoStrengthChangeFinished: () -> Unit,
    onOpenSettings: () -> Unit,
    onSetWallpaperClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.testTag("app_title"),
                    )
                },
                actions = {
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.cd_settings),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                },
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            HomeBottomAction(
                isDayfallActive = uiState.isDayfallActive,
                onSetWallpaperClick = onSetWallpaperClick,
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                ModeSelector(
                    selectedMode = uiState.mode,
                    onModeSelected = onModeSelected,
                )

                val isOneImage = uiState.mode == WallpaperMode.ONE_IMAGE
                val lightIsAuto = isOneImage && uiState.hasAutoSource && uiState.autoSourceIsDark
                val darkIsAuto = isOneImage && uiState.hasAutoSource && !uiState.autoSourceIsDark
                val showLightReset = if (isOneImage) uiState.hasAutoSource else uiState.hasCustomLight
                val showDarkReset = if (isOneImage) uiState.hasAutoSource else uiState.hasCustomDark

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    WallpaperSlot(
                        bitmap = uiState.lightPreview,
                        label = stringResource(R.string.label_light_mode),
                        subLabel = if (lightIsAuto) stringResource(R.string.label_auto) else null,
                        contentDescription = stringResource(R.string.cd_light_wallpaper_preview),
                        isCurrentSystemTheme = !uiState.isSystemDarkMode,
                        canReset = showLightReset,
                        onPick = { onPickImage(false) },
                        onReset = { onResetWallpaper(false) },
                        testTag = "light_wallpaper_preview",
                        resetTestTag = "reset_light_button",
                        modifier = Modifier.weight(1f),
                    )

                    WallpaperSlot(
                        bitmap = uiState.darkPreview,
                        label = stringResource(R.string.label_dark_mode),
                        subLabel = if (darkIsAuto) stringResource(R.string.label_auto) else null,
                        contentDescription = stringResource(R.string.cd_dark_wallpaper_preview),
                        isCurrentSystemTheme = uiState.isSystemDarkMode,
                        canReset = showDarkReset,
                        onPick = { onPickImage(true) },
                        onReset = { onResetWallpaper(true) },
                        testTag = "dark_wallpaper_preview",
                        resetTestTag = "reset_dark_button",
                        modifier = Modifier.weight(1f),
                    )
                }

                if (isOneImage) {
                    AutoModeControls(
                        style = uiState.autoStyle,
                        strength = uiState.autoStrength,
                        enabled = uiState.hasAutoSource,
                        onStyleSelected = onAutoStyleSelected,
                        onStrengthChanged = onAutoStrengthChanged,
                        onStrengthChangeFinished = onAutoStrengthChangeFinished,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModeSelector(
    selectedMode: WallpaperMode,
    onModeSelected: (WallpaperMode) -> Unit,
) {
    val options = listOf(
        WallpaperMode.TWO_IMAGES to stringResource(R.string.mode_two_images),
        WallpaperMode.ONE_IMAGE to stringResource(R.string.mode_one_image),
    )

    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("mode_segmented_row"),
    ) {
        options.forEachIndexed { index, (mode, label) ->
            SegmentedButton(
                selected = selectedMode == mode,
                onClick = { onModeSelected(mode) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                modifier = Modifier.testTag(
                    if (mode == WallpaperMode.TWO_IMAGES) "mode_two_images_button" else "mode_one_image_button"
                ),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun AutoModeControls(
    style: AutoStyle,
    strength: Int,
    enabled: Boolean,
    onStyleSelected: (AutoStyle) -> Unit,
    onStrengthChanged: (Int) -> Unit,
    onStrengthChangeFinished: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.label_style),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StyleChip(
                    label = stringResource(R.string.style_soft),
                    selected = style == AutoStyle.SOFT,
                    onClick = { onStyleSelected(AutoStyle.SOFT) },
                    testTag = "style_soft_chip",
                )
                StyleChip(
                    label = stringResource(R.string.style_flip),
                    selected = style == AutoStyle.FLIP,
                    onClick = { onStyleSelected(AutoStyle.FLIP) },
                    testTag = "style_flip_chip",
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.label_strength),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.format_percent, strength),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Slider(
                value = strength.toFloat(),
                onValueChange = { onStrengthChanged(it.roundToInt()) },
                onValueChangeFinished = onStrengthChangeFinished,
                valueRange = 0f..100f,
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("strength_slider"),
            )
        }
    }
}

@Composable
private fun StyleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
            )
        },
        leadingIcon = if (selected) {
            {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
        } else {
            null
        },
        modifier = Modifier.testTag(testTag),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WallpaperSlot(
    bitmap: Bitmap?,
    label: String,
    subLabel: String?,
    contentDescription: String,
    isCurrentSystemTheme: Boolean,
    canReset: Boolean,
    onPick: () -> Unit,
    onReset: () -> Unit,
    testTag: String,
    resetTestTag: String,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val previewShape = RoundedCornerShape(24.dp)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val outlineModifier = if (isCurrentSystemTheme) {
            Modifier.border(
                width = 2.dp,
                color = MaterialTheme.colorScheme.primary,
                shape = previewShape,
            )
        } else {
            Modifier
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(9f / 19.5f)
                .clip(previewShape)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .then(outlineModifier)
                .combinedClickable(
                    onClick = onPick,
                    onLongClick = {
                        if (canReset) {
                            menuExpanded = true
                        }
                    },
                )
                .testTag(testTag),
        ) {
            if (bitmap != null && !bitmap.isRecycled) {
                val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
                Image(
                    bitmap = imageBitmap,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
        ) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (subLabel != null) {
                    Text(
                        text = subLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (canReset) {
                Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag(resetTestTag),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MoreVert,
                            contentDescription = stringResource(R.string.cd_wallpaper_options, label),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp),
                        )
                    }

                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.action_reset),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_reset),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp),
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onReset()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeBottomAction(
    isDayfallActive: Boolean,
    onSetWallpaperClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        val buttonModifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 568.dp)
            .height(56.dp)
            .testTag("set_wallpaper_button")

        if (isDayfallActive) {
            FilledTonalButton(
                onClick = {},
                enabled = false,
                shape = CircleShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                modifier = buttonModifier,
            ) {
                Text(
                    text = stringResource(R.string.action_wallpaper_active),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        } else {
            Button(
                onClick = onSetWallpaperClick,
                shape = CircleShape,
                modifier = buttonModifier,
            ) {
                Text(
                    text = stringResource(R.string.action_set_wallpaper),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeScreenOneImagePreview() {
    DayfallTheme(darkTheme = false, dynamicColor = false) {
        HomeScreen(
            uiState = HomeUiState(
                mode = WallpaperMode.ONE_IMAGE,
                hasAutoSource = true,
                autoSourceIsDark = false,
                autoStyle = AutoStyle.SOFT,
                autoStrength = 80,
            ),
            snackbarHostState = SnackbarHostState(),
            onModeSelected = {},
            onPickImage = {},
            onResetWallpaper = {},
            onAutoStyleSelected = {},
            onAutoStrengthChanged = {},
            onAutoStrengthChangeFinished = {},
            onOpenSettings = {},
            onSetWallpaperClick = {},
        )
    }
}
