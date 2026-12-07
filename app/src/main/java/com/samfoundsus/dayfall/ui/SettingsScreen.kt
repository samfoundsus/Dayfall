package com.samfoundsus.dayfall.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.samfoundsus.dayfall.data.LibraryRepository
import com.samfoundsus.dayfall.ui.theme.DayfallTheme
import com.samfoundsus.dayfall.update.ReleaseInfo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    updateState: UpdateUiState,
    autoCheckUpdates: Boolean,
    parallaxEnabled: Boolean,
    hasUnappliedChanges: Boolean,
    savedPairCount: Int,
    libraryStorageBytes: Long,
    snackbarHostState: SnackbarHostState,
    onNavigateBack: () -> Unit,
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

    val formattedStorage = LibraryRepository.formatStorageBytes(libraryStorageBytes)
    val savedPairsSummary = if (savedPairCount == 1) {
        stringResource(R.string.settings_saved_pairs_summary_one, formattedStorage)
    } else {
        stringResource(R.string.settings_saved_pairs_summary_many, savedPairCount, formattedStorage)
    }
    val repositoryUrl = "https://github.com/${BuildConfig.GITHUB_REPO}"

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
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
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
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
                    .padding(vertical = 8.dp),
            ) {
                // Wallpaper section
                SettingsSectionHeader(text = stringResource(R.string.settings_section_wallpaper))

                SettingsRow(
                    title = stringResource(R.string.settings_home_lock_screen),
                    subtitle = stringResource(R.string.settings_home_lock_screen_summary),
                    onClick = onOpenWallpaperScreens,
                    testTag = "settings_home_lock_row",
                )

                SettingsSwitchRow(
                    title = stringResource(R.string.settings_parallax),
                    subtitle = stringResource(R.string.settings_parallax_summary),
                    checked = parallaxEnabled,
                    onCheckedChange = onParallaxChanged,
                    rowTestTag = "settings_parallax_row",
                    switchTestTag = "settings_parallax_switch",
                )

                SettingsRow(
                    title = stringResource(R.string.settings_reset_draft),
                    subtitle = if (hasUnappliedChanges) null else stringResource(R.string.settings_reset_draft_clean),
                    enabled = hasUnappliedChanges,
                    onClick = onResetDraftToLive,
                    testTag = "settings_reset_draft_row",
                )

                // Library section
                SettingsSectionHeader(text = stringResource(R.string.settings_section_library))

                SettingsRow(
                    title = stringResource(R.string.settings_saved_pairs),
                    subtitle = savedPairsSummary,
                    onClick = onOpenLibrary,
                    testTag = "settings_saved_pairs_row",
                )

                SettingsRow(
                    title = stringResource(R.string.settings_clear_library),
                    subtitle = null,
                    enabled = savedPairCount > 0,
                    onClick = onClearLibrary,
                    testTag = "settings_clear_library_row",
                )

                // Updates section
                SettingsSectionHeader(text = stringResource(R.string.settings_section_updates))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            enabled = updateState !is UpdateUiState.Checking,
                            onClick = onCheckForUpdates,
                        )
                        .padding(horizontal = 16.dp, vertical = 16.dp)
                        .testTag("check_updates_row"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_check_updates),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )

                        val subtitle = when (updateState) {
                            UpdateUiState.Idle -> null
                            UpdateUiState.Checking -> stringResource(R.string.update_status_checking)
                            UpdateUiState.UpToDate -> stringResource(R.string.update_status_up_to_date)
                            is UpdateUiState.Available -> stringResource(
                                R.string.update_status_available,
                                updateState.release.versionName,
                            )
                            UpdateUiState.Failed -> stringResource(R.string.update_status_failed)
                        }

                        if (subtitle != null) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("update_status_text"),
                            )
                        }
                    }

                    when (updateState) {
                        UpdateUiState.Checking -> {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                            )
                        }
                        is UpdateUiState.Available -> {
                            TextButton(
                                onClick = { onOpenUrl(updateState.release.apkDownloadUrl) },
                                modifier = Modifier.testTag("settings_update_button"),
                            ) {
                                Text(
                                    text = stringResource(R.string.action_update),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                        else -> Unit
                    }
                }

                SettingsSwitchRow(
                    title = stringResource(R.string.settings_auto_check_updates),
                    subtitle = stringResource(R.string.settings_auto_check_updates_summary),
                    checked = autoCheckUpdates,
                    onCheckedChange = onAutoCheckUpdatesChanged,
                    rowTestTag = "settings_auto_updates_row",
                    switchTestTag = "settings_auto_updates_switch",
                )

                // About section
                SettingsSectionHeader(text = stringResource(R.string.settings_section_about))

                SettingsStaticRow(
                    title = stringResource(R.string.settings_app_version),
                    subtitle = BuildConfig.VERSION_NAME,
                    valueTestTag = "app_version_value",
                )

                SettingsStaticRow(
                    title = stringResource(R.string.settings_build_date),
                    subtitle = BuildConfig.BUILD_DATE,
                    valueTestTag = "app_build_date_value",
                )

                SettingsRow(
                    title = stringResource(R.string.settings_open_source_licenses),
                    subtitle = null,
                    onClick = onOpenLicenses,
                    testTag = "settings_licenses_row",
                )

                SettingsRow(
                    title = stringResource(R.string.settings_repository),
                    subtitle = "github.com/${BuildConfig.GITHUB_REPO}",
                    onClick = { onOpenUrl(repositoryUrl) },
                    testTag = "settings_repository_row",
                )
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    rowTestTag: String,
    switchTestTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) },
            )
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(rowTestTag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(switchTestTag),
        )
    }
}

@Composable
private fun SettingsStaticRow(
    title: String,
    subtitle: String,
    valueTestTag: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag(valueTestTag),
        )
    }
}

@Composable
private fun SettingsSectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
    )
}

@Composable
private fun SettingsRow(
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    testTag: String,
    enabled: Boolean = true,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.5f)
            .padding(horizontal = 16.dp, vertical = 16.dp)
            .testTag(testTag),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SettingsScreenPreview() {
    DayfallTheme(darkTheme = false, dynamicColor = false) {
        SettingsScreen(
            updateState = UpdateUiState.Available(
                ReleaseInfo(versionName = "0.2.0", apkDownloadUrl = "https://example.com/Dayfall.apk")
            ),
            autoCheckUpdates = true,
            parallaxEnabled = false,
            hasUnappliedChanges = true,
            savedPairCount = 4,
            libraryStorageBytes = 1_450_000L,
            snackbarHostState = SnackbarHostState(),
            onNavigateBack = {},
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
