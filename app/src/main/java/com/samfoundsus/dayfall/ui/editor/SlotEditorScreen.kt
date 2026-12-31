package com.samfoundsus.dayfall.ui.editor

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.Crossfade
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.samfoundsus.dayfall.ui.EditorSession
import com.samfoundsus.dayfall.ui.EditorTool
import com.samfoundsus.dayfall.ui.components.ExpressiveSlider
import com.samfoundsus.dayfall.ui.components.ExpressiveSnackbarHost
import com.samfoundsus.dayfall.ui.components.ExpressiveWavyProgressBar

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalSharedTransitionApi::class,
)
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
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedContentScope: AnimatedContentScope? = null,
) {
    var showAccentColorsSheet by remember { mutableStateOf(false) }
    var showCustomColorPicker by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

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
    val sharedKey = if (session.isDark) "wallpaper_slot_dark" else "wallpaper_slot_light"
    val spatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Rect>()
    val effectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()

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
                        shapes = IconButtonDefaults.shapes(),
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
                        style = MaterialTheme.typography.headlineSmallEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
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
        snackbarHost = { ExpressiveSnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            EditorBottomControls(
                session = session,
                onBlurChanged = onBlurChanged,
                onDimChanged = onDimChanged,
                onAccentChanged = onAccentChanged,
                onOpenMoreColors = { showAccentColorsSheet = true },
                onSelectBlurTool = {
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onSelectBlurTool()
                },
                onSelectDimTool = {
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onSelectDimTool()
                },
                onSelectAccentTool = {
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onSelectAccentTool()
                },
                onSelectPositionTool = {
                    haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                    onSelectPositionTool()
                },
                onSelectReplaceTool = {
                    haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                    onSelectReplaceTool()
                },
                onDone = {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    onDone()
                },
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
            val frameShape = RoundedCornerShape(28.dp)
            val targetAspect = 9f / 19.5f
            val availableAspect = if (maxHeight > 0.dp) maxWidth / maxHeight else targetAspect
            val baseSizeModifier = if (availableAspect > targetAspect) {
                Modifier
                    .fillMaxHeight()
                    .aspectRatio(targetAspect, matchHeightConstraintsFirst = true)
            } else {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(targetAspect, matchHeightConstraintsFirst = false)
            }

            val basePreviewModifier = baseSizeModifier
                .clip(frameShape)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .testTag("editor_preview_frame")

            val previewModifier = if (sharedTransitionScope != null && animatedContentScope != null) {
                with(sharedTransitionScope) {
                    basePreviewModifier.sharedElement(
                        sharedContentState = rememberSharedContentState(key = sharedKey),
                        animatedVisibilityScope = animatedContentScope,
                        boundsTransform = { _, _ -> spatialSpec },
                    )
                }
            } else {
                basePreviewModifier
            }

            Box(modifier = previewModifier) {
                Crossfade(
                    targetState = session.renderedPreview,
                    animationSpec = effectsSpec,
                    label = "editor_preview_crossfade",
                    modifier = Modifier.fillMaxSize(),
                ) { bitmap ->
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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
    val effectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (session.isSaving) {
            ExpressiveWavyProgressBar(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 568.dp)
                    .testTag("editor_saving_progress"),
            )
        }

        AnimatedContent(
            targetState = session.selectedTool,
            transitionSpec = {
                fadeIn(animationSpec = effectsSpec) togetherWith fadeOut(animationSpec = effectsSpec)
            },
            label = "editor_tool_panel",
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 568.dp),
        ) { activeTool ->
            when (activeTool) {
                EditorTool.BLUR -> {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.tool_blur),
                                    style = MaterialTheme.typography.titleMediumEmphasized,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = session.workingSlot.blur.toString(),
                                    style = MaterialTheme.typography.labelLargeEmphasized,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.testTag("editor_blur_value"),
                                )
                            }

                            ExpressiveSlider(
                                value = session.workingSlot.blur,
                                valueRange = 0f..100f,
                                onValueChange = onBlurChanged,
                                enabled = !session.isSaving,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("editor_blur_slider"),
                            )
                        }
                    }
                }

                EditorTool.DIM -> {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.tool_dim),
                                    style = MaterialTheme.typography.titleMediumEmphasized,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(R.string.format_percent, session.workingSlot.dim),
                                    style = MaterialTheme.typography.labelLargeEmphasized,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.testTag("editor_dim_value"),
                                )
                            }

                            ExpressiveSlider(
                                value = session.workingSlot.dim,
                                valueRange = 0f..40f,
                                onValueChange = onDimChanged,
                                enabled = !session.isSaving,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("editor_dim_slider"),
                            )
                        }
                    }
                }

                EditorTool.ACCENT -> {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        AccentToolPanel(
                            selectedAccentArgb = session.workingSlot.accentArgb,
                            isDarkSlot = session.isDark,
                            enabled = !session.isSaving,
                            onAccentSelected = onAccentChanged,
                            onOpenMoreColors = onOpenMoreColors,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    }
                }

                else -> Spacer(modifier = Modifier.fillMaxWidth())
            }
        }

        HorizontalFloatingToolbar(
            expanded = true,
            colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(
                toolbarContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                toolbarContentColor = MaterialTheme.colorScheme.onSurface,
            ),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            leadingContent = {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ToolbarToggleButton(
                        iconRes = R.drawable.ic_blur_droplet,
                        contentDescription = stringResource(R.string.tool_blur),
                        checked = session.selectedTool == EditorTool.BLUR,
                        enabled = !session.isSaving,
                        onClick = onSelectBlurTool,
                        testTag = "editor_tool_blur",
                    )

                    ToolbarToggleButton(
                        iconRes = R.drawable.ic_brightness,
                        contentDescription = stringResource(R.string.tool_dim),
                        checked = session.selectedTool == EditorTool.DIM,
                        enabled = !session.isSaving,
                        onClick = onSelectDimTool,
                        testTag = "editor_tool_dim",
                    )

                    ToolbarToggleButton(
                        iconRes = R.drawable.ic_palette,
                        contentDescription = stringResource(R.string.tool_accent),
                        checked = session.selectedTool == EditorTool.ACCENT,
                        enabled = !session.isSaving,
                        onClick = onSelectAccentTool,
                        testTag = "editor_tool_accent",
                    )

                    ToolbarActionButton(
                        iconRes = R.drawable.ic_crop,
                        contentDescription = stringResource(R.string.tool_position),
                        enabled = !session.isSaving,
                        onClick = onSelectPositionTool,
                        testTag = "editor_tool_position",
                    )

                    ToolbarActionButton(
                        iconRes = R.drawable.ic_replace_image,
                        contentDescription = stringResource(R.string.tool_replace),
                        enabled = !session.isSaving,
                        onClick = onSelectReplaceTool,
                        testTag = "editor_tool_replace",
                    )
                }
            },
            content = {
                Spacer(modifier = Modifier.width(6.dp))
                Button(
                    onClick = onDone,
                    enabled = !session.isSaving,
                    shapes = ButtonDefaults.shapes(),
                    contentPadding = ButtonDefaults.SmallContentPadding,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = ButtonDefaults.MinHeight)
                        .testTag("editor_done_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_done),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                    )
                }
            },
            modifier = Modifier
                .widthIn(max = 568.dp)
                .testTag("editor_floating_toolbar"),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ToolbarToggleButton(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    checked: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = when {
            isPressed -> 10.dp
            checked -> 16.dp
            else -> 24.dp
        },
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "${testTag}_corner",
    )

    FilledIconToggleButton(
        checked = checked,
        onCheckedChange = { onClick() },
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(corner),
        colors = IconButtonDefaults.filledIconToggleButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        modifier = Modifier
            .size(48.dp)
            .testTag(testTag),
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = contentDescription,
            modifier = Modifier.size(22.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ToolbarActionButton(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        shapes = IconButtonDefaults.shapes(
            shape = CircleShape,
            pressedShape = RoundedCornerShape(12.dp),
        ),
        colors = IconButtonDefaults.iconButtonColors(
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        modifier = Modifier
            .size(48.dp)
            .testTag(testTag),
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = contentDescription,
            modifier = Modifier.size(22.dp),
        )
    }
}
