package com.samfoundsus.dayfall.ui.editor

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.samfoundsus.dayfall.ui.EditorSession
import com.samfoundsus.dayfall.ui.EditorTool
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SlotEditorScreen(
    session: EditorSession,
    snackbarHostState: SnackbarHostState,
    onClose: () -> Unit,
    onBlurChanged: (Int) -> Unit,
    onDimChanged: (Int) -> Unit,
    onAccentChanged: (Int?) -> Unit,
    onSelectBlurTool: () -> Unit,
    onSelectDimTool: () -> Unit,
    onSelectAccentTool: () -> Unit,
    onSelectPositionTool: () -> Unit,
    onSelectReplaceTool: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showAccentColorsSheet by remember { mutableStateOf(false) }
    var showCustomColorPicker by remember { mutableStateOf(false) }

    BackHandler(enabled = !session.isSaving) {
        when {
            showCustomColorPicker -> showCustomColorPicker = false
            showAccentColorsSheet -> showAccentColorsSheet = false
            else -> onClose()
        }
    }

    val titleRes = if (session.isDark) R.string.editor_title_dark else R.string.editor_title_light
    val previewCdRes = if (session.isDark) {
        R.string.cd_dark_wallpaper_preview
    } else {
        R.string.cd_light_wallpaper_preview
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onClose,
                        enabled = !session.isSaving,
                        modifier = Modifier.testTag("editor_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.cd_close),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                },
                title = {
                    Text(
                        text = stringResource(titleRes),
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.testTag("editor_title"),
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            EditorBottomControls(
                session = session,
                onBlurChanged = onBlurChanged,
                onDimChanged = onDimChanged,
                onAccentChanged = onAccentChanged,
                onOpenMoreColors = { showAccentColorsSheet = true },
                onSelectBlurTool = onSelectBlurTool,
                onSelectDimTool = onSelectDimTool,
                onSelectAccentTool = onSelectAccentTool,
                onSelectPositionTool = onSelectPositionTool,
                onSelectReplaceTool = onSelectReplaceTool,
                onDone = onDone,
            )
        },
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 24.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            val frameShape = RoundedCornerShape(24.dp)
            val targetAspect = 9f / 19.5f
            val availableAspect = if (maxHeight > 0.dp) maxWidth / maxHeight else targetAspect
            val sizeModifier = if (availableAspect > targetAspect) {
                Modifier
                    .fillMaxHeight()
                    .aspectRatio(targetAspect, matchHeightConstraintsFirst = true)
            } else {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(targetAspect, matchHeightConstraintsFirst = false)
            }

            Box(
                modifier = sizeModifier
                    .clip(frameShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .testTag("editor_preview_frame"),
            ) {
                val bitmap = session.renderedPreview
                if (bitmap != null && !bitmap.isRecycled) {
                    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = stringResource(previewCdRes),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }

    if (showAccentColorsSheet) {
        AccentColorsSheet(
            selectedAccentArgb = session.workingSlot.accentArgb,
            isDarkSlot = session.isDark,
            onDismiss = { showAccentColorsSheet = false },
            onAccentSelected = onAccentChanged,
            onOpenCustomPicker = {
                showAccentColorsSheet = false
                showCustomColorPicker = true
            },
        )
    }

    if (showCustomColorPicker) {
        CustomColorPickerSheet(
            initialArgb = session.workingSlot.accentArgb,
            isDarkSlot = session.isDark,
            onDismiss = { showCustomColorPicker = false },
            onConfirm = { pickedArgb ->
                onAccentChanged(pickedArgb)
                showCustomColorPicker = false
            },
        )
    }
}

@Composable
private fun EditorBottomControls(
    session: EditorSession,
    onBlurChanged: (Int) -> Unit,
    onDimChanged: (Int) -> Unit,
    onAccentChanged: (Int?) -> Unit,
    onOpenMoreColors: () -> Unit,
    onSelectBlurTool: () -> Unit,
    onSelectDimTool: () -> Unit,
    onSelectAccentTool: () -> Unit,
    onSelectPositionTool: () -> Unit,
    onSelectReplaceTool: () -> Unit,
    onDone: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 568.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (session.selectedTool) {
                EditorTool.BLUR -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.tool_blur),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = session.workingSlot.blur.toString(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("editor_blur_value"),
                            )
                        }

                        Slider(
                            value = session.workingSlot.blur.toFloat(),
                            onValueChange = { onBlurChanged(it.roundToInt()) },
                            valueRange = 0f..100f,
                            enabled = !session.isSaving,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("editor_blur_slider"),
                        )
                    }
                }

                EditorTool.DIM -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.tool_dim),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.format_percent, session.workingSlot.dim),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("editor_dim_value"),
                            )
                        }

                        Slider(
                            value = session.workingSlot.dim.toFloat(),
                            onValueChange = { onDimChanged(it.roundToInt()) },
                            valueRange = 0f..40f,
                            enabled = !session.isSaving,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("editor_dim_slider"),
                        )
                    }
                }

                EditorTool.ACCENT -> {
                    AccentToolPanel(
                        selectedAccentArgb = session.workingSlot.accentArgb,
                        isDarkSlot = session.isDark,
                        enabled = !session.isSaving,
                        onAccentSelected = onAccentChanged,
                        onOpenMoreColors = onOpenMoreColors,
                    )
                }

                else -> Unit
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EditorToolButton(
                        iconRes = R.drawable.ic_blur_droplet,
                        label = stringResource(R.string.tool_blur),
                        selected = session.selectedTool == EditorTool.BLUR,
                        enabled = !session.isSaving,
                        onClick = onSelectBlurTool,
                        testTag = "editor_tool_blur",
                    )

                    EditorToolButton(
                        iconRes = R.drawable.ic_brightness,
                        label = stringResource(R.string.tool_dim),
                        selected = session.selectedTool == EditorTool.DIM,
                        enabled = !session.isSaving,
                        onClick = onSelectDimTool,
                        testTag = "editor_tool_dim",
                    )

                    EditorToolButton(
                        iconRes = R.drawable.ic_palette,
                        label = stringResource(R.string.tool_accent),
                        selected = session.selectedTool == EditorTool.ACCENT,
                        enabled = !session.isSaving,
                        onClick = onSelectAccentTool,
                        testTag = "editor_tool_accent",
                    )

                    EditorToolButton(
                        iconRes = R.drawable.ic_crop,
                        label = stringResource(R.string.tool_position),
                        selected = false,
                        enabled = !session.isSaving,
                        onClick = onSelectPositionTool,
                        testTag = "editor_tool_position",
                    )

                    EditorToolButton(
                        iconRes = R.drawable.ic_replace_image,
                        label = stringResource(R.string.tool_replace),
                        selected = false,
                        enabled = !session.isSaving,
                        onClick = onSelectReplaceTool,
                        testTag = "editor_tool_replace",
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Button(
                    onClick = onDone,
                    enabled = !session.isSaving,
                    shape = CircleShape,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("editor_done_button"),
                ) {
                    if (session.isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.action_done),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorToolButton(
    @DrawableRes iconRes: Int,
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        FilledIconButton(
            onClick = onClick,
            enabled = enabled,
            shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = containerColor,
                contentColor = contentColor,
            ),
            modifier = Modifier
                .size(48.dp)
                .testTag(testTag),
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = label,
                modifier = Modifier.size(24.dp),
            )
        }

        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}
