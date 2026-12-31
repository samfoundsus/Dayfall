package com.samfoundsus.dayfall.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.samfoundsus.dayfall.data.ContrastLevel
import com.samfoundsus.dayfall.data.LibraryRepository
import com.samfoundsus.dayfall.ui.components.ExpressiveLoadingIndicator
import com.samfoundsus.dayfall.ui.components.ExpressiveSnackbarHost
import com.samfoundsus.dayfall.ui.theme.DayfallTheme
import com.samfoundsus.dayfall.update.ReleaseInfo

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsScreen(
    updateState: UpdateUiState,
    autoCheckUpdates: Boolean,
    contrastLevel: ContrastLevel,
    parallaxEnabled: Boolean,
    hasUnappliedChanges: Boolean,
    savedPairCount: Int,
    libraryStorageBytes: Long,
    snackbarHostState: SnackbarHostState,
    onNavigateBack: () -> Unit,
    onContrastLevelChanged: (ContrastLevel) -> Unit,
    onOpenWallpaperScreens: () -> Unit,
    onParallaxChanged: (Boolean) -> Unit,
    onResetDraftToLive: () -> Unit,
    onOpenLibrary: () -> Unit,
    onClearLibrary: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onAutoCheckUpdatesChanged: (Boolean) -> Unit,
    onOpenLicenses: () -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler {
        onNavigateBack()
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val haptic = LocalHapticFeedback.current
    val formattedStorage = LibraryRepository.formatStorageBytes(libraryStorageBytes)
    val savedPairsSummary = if (savedPairCount == 1) {
        stringResource(R.string.settings_saved_pairs_summary_one, formattedStorage)
    } else {
        stringResource(R.string.settings_saved_pairs_summary_many, savedPairCount, formattedStorage)
    }
    val repositoryUrl = "https://github.com/${BuildConfig.GITHUB_REPO}"
    val segmentedColors = ListItemDefaults.segmentedColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        supportingContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        trailingContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
        disabledSupportingContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
    )

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            LargeFlexibleTopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.testTag("settings_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.cd_navigate_back),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                ),
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { ExpressiveSnackbarHost(hostState = snackbarHostState) },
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
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                // Appearance section
                Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                    SettingsSectionHeader(text = stringResource(R.string.settings_section_appearance))

                    val contrastSummary = when (contrastLevel) {
                        ContrastLevel.STANDARD -> stringResource(R.string.settings_contrast_summary_standard)
                        ContrastLevel.MEDIUM -> stringResource(R.string.settings_contrast_summary_medium)
                        ContrastLevel.HIGH -> stringResource(R.string.settings_contrast_summary_high)
                    }

                    SegmentedListItem(
                        shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
                        colors = segmentedColors,
                        content = {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = stringResource(R.string.settings_contrast),
                                        style = MaterialTheme.typography.titleMediumEmphasized,
                                    )
                                    Text(
                                        text = contrastSummary,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                ContrastSelector(
                                    selectedLevel = contrastLevel,
                                    onLevelSelected = { level ->
                                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        onContrastLevelChanged(level)
                                    },
                                )
                            }
                        },
                        modifier = Modifier.testTag("settings_contrast_item"),
                    )
                }

                // Wallpaper section
                Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                    SettingsSectionHeader(text = stringResource(R.string.settings_section_wallpaper))

                    SegmentedListItem(
                        onClick = onOpenWallpaperScreens,
                        shapes = ListItemDefaults.segmentedShapes(index = 0, count = 3),
                        colors = segmentedColors,
                        content = {
                            Text(
                                text = stringResource(R.string.settings_home_lock_screen),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        },
                        supportingContent = {
                            Text(
                                text = stringResource(R.string.settings_home_lock_screen_summary),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        },
                        modifier = Modifier.testTag("settings_home_lock_row"),
                    )

                    SegmentedListItem(
                        checked = parallaxEnabled,
                        onCheckedChange = { checked ->
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onParallaxChanged(checked)
                        },
                        shapes = ListItemDefaults.segmentedShapes(index = 1, count = 3),
                        colors = segmentedColors,
                        content = {
                            Text(
                                text = stringResource(R.string.settings_parallax),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        },
                        supportingContent = {
                            Text(
                                text = stringResource(R.string.settings_parallax_summary),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        },
                        trailingContent = {
                            ExpressiveSwitch(
                                checked = parallaxEnabled,
                                onCheckedChange = { checked ->
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    onParallaxChanged(checked)
                                },
                                testTag = "settings_parallax_switch",
                            )
                        },
                        modifier = Modifier.testTag("settings_parallax_row"),
                    )

                    SegmentedListItem(
                        onClick = onResetDraftToLive,
                        enabled = hasUnappliedChanges,
                        shapes = ListItemDefaults.segmentedShapes(index = 2, count = 3),
                        colors = segmentedColors,
                        content = {
                            Text(
                                text = stringResource(R.string.settings_reset_draft),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        },
                        supportingContent = if (hasUnappliedChanges) {
                            null
                        } else {
                            {
                                Text(
                                    text = stringResource(R.string.settings_reset_draft_clean),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        },
                        modifier = Modifier.testTag("settings_reset_draft_row"),
                    )
                }

                // Library section
                Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                    SettingsSectionHeader(text = stringResource(R.string.settings_section_library))

                    SegmentedListItem(
                        onClick = onOpenLibrary,
                        shapes = ListItemDefaults.segmentedShapes(index = 0, count = 2),
                        colors = segmentedColors,
                        content = {
                            Text(
                                text = stringResource(R.string.settings_saved_pairs),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        },
                        supportingContent = {
                            Text(
                                text = savedPairsSummary,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        },
                        modifier = Modifier.testTag("settings_saved_pairs_row"),
                    )

                    SegmentedListItem(
                        onClick = onClearLibrary,
                        enabled = savedPairCount > 0,
                        shapes = ListItemDefaults.segmentedShapes(index = 1, count = 2),
                        colors = segmentedColors,
                        content = {
                            Text(
                                text = stringResource(R.string.settings_clear_library),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        },
                        modifier = Modifier.testTag("settings_clear_library_row"),
                    )
                }

                // Updates section
                Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                    SettingsSectionHeader(text = stringResource(R.string.settings_section_updates))

                    val updateSubtitle = when (updateState) {
                        UpdateUiState.Idle -> null
                        UpdateUiState.Checking -> stringResource(R.string.update_status_checking)
                        UpdateUiState.UpToDate -> stringResource(R.string.update_status_up_to_date)
                        is UpdateUiState.Available -> stringResource(
                            R.string.update_status_available,
                            updateState.release.versionName,
                        )
                        UpdateUiState.Failed -> stringResource(R.string.update_status_failed)
                    }

                    SegmentedListItem(
                        onClick = onCheckForUpdates,
                        enabled = updateState !is UpdateUiState.Checking,
                        shapes = ListItemDefaults.segmentedShapes(index = 0, count = 2),
                        colors = segmentedColors,
                        content = {
                            Text(
                                text = stringResource(R.string.settings_check_updates),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        },
                        supportingContent = if (updateSubtitle != null) {
                            {
                                Text(
                                    text = updateSubtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.testTag("update_status_text"),
                                )
                            }
                        } else {
                            null
                        },
                        trailingContent = when (updateState) {
                            UpdateUiState.Checking -> {
                                {
                                    ExpressiveLoadingIndicator(size = 24.dp)
                                }
                            }
                            is UpdateUiState.Available -> {
                                {
                                    TextButton(
                                        onClick = { onOpenUrl(updateState.release.apkDownloadUrl) },
                                        shapes = ButtonDefaults.shapes(),
                                        contentPadding = ButtonDefaults.SmallContentPadding,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .heightIn(min = ButtonDefaults.MinHeight)
                                            .testTag("settings_update_button"),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.action_update),
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                            else -> null
                        },
                        modifier = Modifier.testTag("check_updates_row"),
                    )

                    SegmentedListItem(
                        checked = autoCheckUpdates,
                        onCheckedChange = { checked ->
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onAutoCheckUpdatesChanged(checked)
                        },
                        shapes = ListItemDefaults.segmentedShapes(index = 1, count = 2),
                        colors = segmentedColors,
                        content = {
                            Text(
                                text = stringResource(R.string.settings_auto_check_updates),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        },
                        supportingContent = {
                            Text(
                                text = stringResource(R.string.settings_auto_check_updates_summary),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        },
                        trailingContent = {
                            ExpressiveSwitch(
                                checked = autoCheckUpdates,
                                onCheckedChange = { checked ->
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    onAutoCheckUpdatesChanged(checked)
                                },
                                testTag = "settings_auto_updates_switch",
                            )
                        },
                        modifier = Modifier.testTag("settings_auto_updates_row"),
                    )
                }

                // About section
                Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                    SettingsSectionHeader(text = stringResource(R.string.settings_section_about))

                    SegmentedListItem(
                        shapes = ListItemDefaults.segmentedShapes(index = 0, count = 4),
                        colors = segmentedColors,
                        content = {
                            Text(
                                text = stringResource(R.string.settings_app_version),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        },
                        supportingContent = {
                            Text(
                                text = BuildConfig.VERSION_NAME,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.testTag("app_version_value"),
                            )
                        },
                    )

                    SegmentedListItem(
                        shapes = ListItemDefaults.segmentedShapes(index = 1, count = 4),
                        colors = segmentedColors,
                        content = {
                            Text(
                                text = stringResource(R.string.settings_build_date),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        },
                        supportingContent = {
                            Text(
                                text = BuildConfig.BUILD_DATE,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.testTag("app_build_date_value"),
                            )
                        },
                    )

                    SegmentedListItem(
                        onClick = onOpenLicenses,
                        shapes = ListItemDefaults.segmentedShapes(index = 2, count = 4),
                        colors = segmentedColors,
                        content = {
                            Text(
                                text = stringResource(R.string.settings_open_source_licenses),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        },
                        modifier = Modifier.testTag("settings_licenses_row"),
                    )

                    SegmentedListItem(
                        onClick = { onOpenUrl(repositoryUrl) },
                        shapes = ListItemDefaults.segmentedShapes(index = 3, count = 4),
                        colors = segmentedColors,
                        content = {
                            Text(
                                text = stringResource(R.string.settings_repository),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        },
                        supportingContent = {
                            Text(
                                text = "github.com/${BuildConfig.GITHUB_REPO}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        },
                        modifier = Modifier.testTag("settings_repository_row"),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ContrastSelector(
    selectedLevel: ContrastLevel,
    onLevelSelected: (ContrastLevel) -> Unit,
) {
    val options = listOf(
        ContrastLevel.STANDARD to stringResource(R.string.contrast_standard),
        ContrastLevel.MEDIUM to stringResource(R.string.contrast_medium),
        ContrastLevel.HIGH to stringResource(R.string.contrast_high),
    )

    val showCheckIcon = LocalDensity.current.fontScale < 1.5f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("contrast_selector_row"),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        options.forEachIndexed { index, (level, label) ->
            val checked = selectedLevel == level
            ToggleButton(
                checked = checked,
                onCheckedChange = { if (it || !checked) onLevelSelected(level) },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                colors = ToggleButtonDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
                contentPadding = PaddingValues(horizontal = if (showCheckIcon) 6.dp else 4.dp, vertical = 0.dp),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .heightIn(min = ToggleButtonDefaults.MinHeight)
                    .semantics { role = Role.RadioButton }
                    .testTag("contrast_option_${level.name.lowercase()}"),
            ) {
                if (checked && showCheckIcon) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ExpressiveSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        thumbContent = {
            Icon(
                imageVector = if (checked) Icons.Outlined.Check else Icons.Outlined.Close,
                contentDescription = null,
                modifier = Modifier.size(SwitchDefaults.IconSize),
            )
        },
        modifier = Modifier.testTag(testTag),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SettingsSectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLargeEmphasized,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 6.dp),
    )
}

@Preview(showBackground = true)
@Composable
private fun SettingsScreenPreview() {
    DayfallTheme(darkTheme = false, dynamicColor = false) {
        SettingsScreen(
            updateState = UpdateUiState.Available(
                ReleaseInfo(versionName = "1.0.1", apkDownloadUrl = "https://example.com/Dayfall.apk")
            ),
            autoCheckUpdates = true,
            contrastLevel = ContrastLevel.STANDARD,
            parallaxEnabled = false,
            hasUnappliedChanges = true,
            savedPairCount = 4,
            libraryStorageBytes = 1_450_000L,
            snackbarHostState = SnackbarHostState(),
            onNavigateBack = {},
            onContrastLevelChanged = {},
            onOpenWallpaperScreens = {},
            onParallaxChanged = {},
            onResetDraftToLive = {},
            onOpenLibrary = {},
            onClearLibrary = {},
            onCheckForUpdates = {},
            onAutoCheckUpdatesChanged = {},
            onOpenLicenses = {},
            onOpenUrl = {},
        )
    }
}
