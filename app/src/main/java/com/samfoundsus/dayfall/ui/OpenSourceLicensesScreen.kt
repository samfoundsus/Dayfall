package com.samfoundsus.dayfall.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R

private data class OpenSourceLibraryNotice(
    val name: String,
    val author: String,
    val license: String,
    val fullLicenseRawRes: Int? = null,
)

private val OPEN_SOURCE_LIBRARIES = listOf(
    OpenSourceLibraryNotice(
        name = "Google Sans Flex",
        author = "Copyright 2015 The Google Sans Flex Authors",
        license = "SIL Open Font License 1.1",
        fullLicenseRawRes = R.raw.google_sans_flex_ofl,
    ),
    OpenSourceLibraryNotice(
        name = "Kotlin Standard Library",
        author = "JetBrains s.r.o.",
        license = "Apache License 2.0",
    ),
    OpenSourceLibraryNotice(
        name = "Kotlinx Coroutines",
        author = "JetBrains s.r.o.",
        license = "Apache License 2.0",
    ),
    OpenSourceLibraryNotice(
        name = "Jetpack Compose & Material 3",
        author = "The Android Open Source Project",
        license = "Apache License 2.0",
    ),
    OpenSourceLibraryNotice(
        name = "AndroidX Activity, Core & Lifecycle",
        author = "The Android Open Source Project",
        license = "Apache License 2.0",
    ),
    OpenSourceLibraryNotice(
        name = "AndroidX ExifInterface",
        author = "The Android Open Source Project",
        license = "Apache License 2.0",
    ),
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OpenSourceLicensesScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler {
        onNavigateBack()
    }

    val context = LocalContext.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var expandedIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    val segmentedColors = ListItemDefaults.segmentedColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        supportingContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        text = stringResource(R.string.settings_open_source_licenses),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.testTag("licenses_back_button"),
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
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            ) {
                itemsIndexed(OPEN_SOURCE_LIBRARIES) { index, library ->
                    val hasFullText = library.fullLicenseRawRes != null
                    val isExpanded = expandedIndex == index
                    val fullText = if (hasFullText && isExpanded) {
                        remember(library.fullLicenseRawRes) {
                            runCatching {
                                context.resources.openRawResource(library.fullLicenseRawRes)
                                    .bufferedReader()
                                    .use { it.readText().trim() }
                            }.getOrDefault("")
                        }
                    } else {
                        ""
                    }

                    SegmentedListItem(
                        onClick = if (hasFullText) {
                            { expandedIndex = if (isExpanded) null else index }
                        } else {
                            {}
                        },
                        enabled = true,
                        shapes = ListItemDefaults.segmentedShapes(
                            index = index,
                            count = OPEN_SOURCE_LIBRARIES.size,
                        ),
                        colors = segmentedColors,
                        content = {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = library.name,
                                    style = MaterialTheme.typography.titleMediumEmphasized,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "${library.author} · ${library.license}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (hasFullText) {
                                    Text(
                                        text = stringResource(
                                            if (isExpanded) R.string.action_hide_license
                                            else R.string.action_view_license
                                        ),
                                        style = MaterialTheme.typography.labelLargeEmphasized,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = 2.dp),
                                    )
                                }
                                AnimatedVisibility(visible = hasFullText && isExpanded && fullText.isNotEmpty()) {
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 8.dp),
                                    ) {
                                        Text(
                                            text = fullText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier
                                                .padding(12.dp)
                                                .testTag("license_full_text_$index"),
                                        )
                                    }
                                }
                            }
                        },
                        modifier = Modifier.testTag("license_item_$index"),
                    )
                }
            }
        }
    }
}
