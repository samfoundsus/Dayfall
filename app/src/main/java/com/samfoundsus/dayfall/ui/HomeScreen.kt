package com.samfoundsus.dayfall.ui

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.Crossfade
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.R
import com.samfoundsus.dayfall.data.AutoStyle
import com.samfoundsus.dayfall.data.DraftState
import com.samfoundsus.dayfall.data.SlotDraft
import com.samfoundsus.dayfall.data.SlotOrigin
import com.samfoundsus.dayfall.data.WallpaperMode
import com.samfoundsus.dayfall.ui.components.ExpressiveSlider
import com.samfoundsus.dayfall.ui.components.ExpressiveSnackbarHost
import com.samfoundsus.dayfall.ui.components.ExpressiveWavyProgressBar
import com.samfoundsus.dayfall.ui.theme.DayfallTheme

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalSharedTransitionApi::class,
)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    snackbarHostState: SnackbarHostState,
    onModeSelected: (WallpaperMode) -> Unit,
    onEditSlot: (isDark: Boolean) -> Unit,
    onReplaceImage: (isDark: Boolean) -> Unit,
    onRegenerateAutomatically: (isDark: Boolean) -> Unit,
    onResetWallpaper: (isDark: Boolean) -> Unit,
    onAutoStyleSelected: (AutoStyle) -> Unit,
    onAutoStrengthChanged: (Int) -> Unit,
    onAutoStrengthChangeFinished: () -> Unit,
    onDiscardChanges: () -> Unit,
    onSavePairClick: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenSettings: () -> Unit,
    onApplyClick: () -> Unit,
    onSetWallpaperClick: () -> Unit,
    onChangeScreensClick: () -> Unit,
    modifier: Modifier = Modifier,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedContentScope: AnimatedContentScope? = null,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val draft = uiState.draft
    val haptic = LocalHapticFeedback.current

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
                        text = stringResource(R.string.app_name),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("app_title"),
                    )
                },
                actions = {
                    if (draft.hasUnappliedChanges) {
                        TextButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                onDiscardChanges()
                            },
                            enabled = !uiState.isApplying,
                            shapes = ButtonDefaults.shapes(),
                            contentPadding = ButtonDefaults.SmallContentPadding,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = ButtonDefaults.MinHeight)
                                .testTag("discard_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.action_discard),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                            )
                        }
                    }

                    TextButton(
                        onClick = onSavePairClick,
                        enabled = !uiState.isApplying,
                        shapes = ButtonDefaults.shapes(),
                        contentPadding = ButtonDefaults.SmallContentPadding,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = ButtonDefaults.MinHeight)
                            .testTag("save_pair_button"),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_bookmark),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.action_save),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                        )
                    }

                    IconButton(
                        onClick = onOpenLibrary,
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.testTag("library_button"),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_collections),
                            contentDescription = stringResource(R.string.cd_library),
                            modifier = Modifier.size(24.dp),
                        )
                    }

                    IconButton(
                        onClick = onOpenSettings,
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.testTag("settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.cd_settings),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { ExpressiveSnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            HomeBottomAction(
                isDayfallActive = uiState.isDayfallActive,
                showLockScreenPrompt = uiState.showLockScreenPrompt,
                hasUnappliedChanges = draft.hasUnappliedChanges,
                isApplying = uiState.isApplying,
                onApplyClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    onApplyClick()
                },
                onSetWallpaperClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    onSetWallpaperClick()
                },
                onChangeScreensClick = onChangeScreensClick,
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
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                ModeSelector(
                    selectedMode = draft.mode,
                    onModeSelected = { mode ->
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onModeSelected(mode)
                    },
                )

                val isOneImage = draft.mode == WallpaperMode.ONE_IMAGE
                val lightSlot = draft.lightSlot
                val darkSlot = draft.darkSlot

                val lightSubLabel = when {
                    !isOneImage -> null
                    lightSlot.origin == SlotOrigin.AUTO -> stringResource(R.string.label_auto)
                    lightSlot.origin == SlotOrigin.CUSTOM && uiState.hasDraftAutoSource -> {
                        stringResource(R.string.label_custom)
                    }
                    else -> null
                }
                val darkSubLabel = when {
                    !isOneImage -> null
                    darkSlot.origin == SlotOrigin.AUTO -> stringResource(R.string.label_auto)
                    darkSlot.origin == SlotOrigin.CUSTOM && uiState.hasDraftAutoSource -> {
                        stringResource(R.string.label_custom)
                    }
                    else -> null
                }

                val canRegenerateLight = isOneImage && uiState.hasDraftAutoSource && lightSlot.origin == SlotOrigin.CUSTOM
                val canRegenerateDark = isOneImage && uiState.hasDraftAutoSource && darkSlot.origin == SlotOrigin.CUSTOM
                val canResetLight = !lightSlot.isUneditedPlaceholder || (isOneImage && uiState.hasDraftAutoSource)
                val canResetDark = !darkSlot.isUneditedPlaceholder || (isOneImage && uiState.hasDraftAutoSource)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    WallpaperSlot(
                        bitmap = uiState.lightPreview,
                        label = stringResource(R.string.label_light_mode),
                        subLabel = lightSubLabel,
                        accentArgb = lightSlot.accentArgb,
                        contentDescription = stringResource(R.string.cd_light_wallpaper_preview),
                        isCurrentSystemTheme = !uiState.isSystemDarkMode,
                        canRegenerateAuto = canRegenerateLight,
                        canReset = canResetLight,
                        onEdit = { onEditSlot(false) },
                        onReplace = { onReplaceImage(false) },
                        onRegenerateAuto = { onRegenerateAutomatically(false) },
                        onReset = { onResetWallpaper(false) },
                        testTag = "light_wallpaper_preview",
                        menuTestTag = "light_wallpaper_menu_button",
                        sharedKey = "wallpaper_slot_light",
                        sharedTransitionScope = sharedTransitionScope,
                        animatedContentScope = animatedContentScope,
                        modifier = Modifier.weight(1f),
                    )

                    WallpaperSlot(
                        bitmap = uiState.darkPreview,
                        label = stringResource(R.string.label_dark_mode),
                        subLabel = darkSubLabel,
                        accentArgb = darkSlot.accentArgb,
                        contentDescription = stringResource(R.string.cd_dark_wallpaper_preview),
                        isCurrentSystemTheme = uiState.isSystemDarkMode,
                        canRegenerateAuto = canRegenerateDark,
                        canReset = canResetDark,
                        onEdit = { onEditSlot(true) },
                        onReplace = { onReplaceImage(true) },
                        onRegenerateAuto = { onRegenerateAutomatically(true) },
                        onReset = { onResetWallpaper(true) },
                        testTag = "dark_wallpaper_preview",
                        menuTestTag = "dark_wallpaper_menu_button",
                        sharedKey = "wallpaper_slot_dark",
                        sharedTransitionScope = sharedTransitionScope,
                        animatedContentScope = animatedContentScope,
                        modifier = Modifier.weight(1f),
                    )
                }

                if (
                    lightSlot.origin == SlotOrigin.PLACEHOLDER &&
                    darkSlot.origin == SlotOrigin.PLACEHOLDER
                ) {
                    Text(
                        text = stringResource(R.string.home_placeholder_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_placeholder_hint"),
                    )
                }

                if (draft.hasAnyAutoSlot) {
                    AutoModeControls(
                        style = draft.autoStyle,
                        strength = draft.autoStrength,
                        onStyleSelected = { style ->
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onAutoStyleSelected(style)
                        },
                        onStrengthChanged = onAutoStrengthChanged,
                        onStrengthChangeFinished = onAutoStrengthChangeFinished,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ModeSelector(
    selectedMode: WallpaperMode,
    onModeSelected: (WallpaperMode) -> Unit,
) {
    val options = listOf(
        WallpaperMode.TWO_IMAGES to stringResource(R.string.mode_two_images),
        WallpaperMode.ONE_IMAGE to stringResource(R.string.mode_one_image),
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("mode_segmented_row"),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        options.forEachIndexed { index, (mode, label) ->
            val checked = selectedMode == mode
            ToggleButton(
                checked = checked,
                onCheckedChange = { if (it || !checked) onModeSelected(mode) },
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
                contentPadding = ToggleButtonDefaults.contentPaddingFor(ToggleButtonDefaults.MinHeight),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .heightIn(min = ToggleButtonDefaults.MinHeight)
                    .semantics { role = Role.RadioButton }
                    .testTag(
                        if (mode == WallpaperMode.TWO_IMAGES) {
                            "mode_two_images_button"
                        } else {
                            "mode_one_image_button"
                        }
                    ),
            ) {
                if (checked) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(ToggleButtonDefaults.IconSpacing))
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AutoModeControls(
    style: AutoStyle,
    strength: Int,
    onStyleSelected: (AutoStyle) -> Unit,
    onStrengthChanged: (Int) -> Unit,
    onStrengthChangeFinished: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.label_style),
                    style = MaterialTheme.typography.titleMediumEmphasized,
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
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.format_percent, strength),
                        style = MaterialTheme.typography.labelLargeEmphasized,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                ExpressiveSlider(
                    value = strength,
                    valueRange = 0f..100f,
                    onValueChange = onStrengthChanged,
                    onValueChangeFinished = onStrengthChangeFinished,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("strength_slider"),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StyleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val cornerRadius by animateDpAsState(
        targetValue = when {
            isPressed -> 10.dp
            selected -> 24.dp
            else -> 12.dp
        },
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "${testTag}_shape_morph",
    )
    val morphedShape = RoundedCornerShape(cornerRadius)

    FilterChip(
        selected = selected,
        onClick = onClick,
        interactionSource = interactionSource,
        shapes = FilterChipDefaults.shapes(
            shape = morphedShape,
            pressedShape = RoundedCornerShape(10.dp),
            selectedShape = morphedShape,
        ),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            labelColor = MaterialTheme.colorScheme.onSurface,
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = MaterialTheme.colorScheme.outlineVariant,
            selectedBorderColor = Color.Transparent,
        ),
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
            )
        },
        leadingIcon = if (selected) {
            {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
        } else {
            null
        },
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = FilterChipDefaults.Height)
            .testTag(testTag),
    )
}

@OptIn(
    ExperimentalFoundationApi::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalSharedTransitionApi::class,
)
@Composable
private fun WallpaperSlot(
    bitmap: Bitmap?,
    label: String,
    subLabel: String?,
    accentArgb: Int?,
    contentDescription: String,
    isCurrentSystemTheme: Boolean,
    canRegenerateAuto: Boolean,
    canReset: Boolean,
    onEdit: () -> Unit,
    onReplace: () -> Unit,
    onRegenerateAuto: () -> Unit,
    onReset: () -> Unit,
    testTag: String,
    menuTestTag: String,
    sharedKey: String,
    sharedTransitionScope: SharedTransitionScope?,
    animatedContentScope: AnimatedContentScope?,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val cornerRadius by animateDpAsState(
        targetValue = if (isPressed) 16.dp else 28.dp,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "${testTag}_corner",
    )
    val previewShape = RoundedCornerShape(cornerRadius)
    val spatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<androidx.compose.ui.geometry.Rect>()
    val effectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val outlineModifier = if (isCurrentSystemTheme) {
            Modifier.border(
                width = 2.5.dp,
                color = MaterialTheme.colorScheme.primary,
                shape = previewShape,
            )
        } else {
            Modifier.border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = previewShape,
            )
        }

        val basePreviewModifier = Modifier
            .fillMaxWidth()
            .aspectRatio(9f / 19.5f)
            .clip(previewShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .then(outlineModifier)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onEdit,
                onLongClick = { menuExpanded = true },
            )
            .testTag(testTag)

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
                targetState = bitmap,
                animationSpec = effectsSpec,
                label = "${testTag}_crossfade",
                modifier = Modifier.fillMaxSize(),
            ) { currentBitmap ->
                if (currentBitmap != null && !currentBitmap.isRecycled) {
                    val imageBitmap = remember(currentBitmap) { currentBitmap.asImageBitmap() }
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = contentDescription,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(start = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (accentArgb != null) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color(accentArgb))
                                .border(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    shape = CircleShape,
                                )
                                .testTag("${testTag}_accent_dot"),
                        )
                    }
                }
                if (subLabel != null) {
                    Text(
                        text = subLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.testTag(menuTestTag),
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
                    shape = MaterialTheme.shapes.medium,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.action_edit),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_edit),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp),
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onEdit()
                        },
                    )

                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.action_replace_image),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_replace_image),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp),
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onReplace()
                        },
                    )

                    if (canRegenerateAuto) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.action_regenerate_auto),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_auto_awesome),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp),
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onRegenerateAuto()
                            },
                        )
                    }

                    if (canReset) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.action_reset),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_reset),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp),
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HomeBottomAction(
    isDayfallActive: Boolean,
    showLockScreenPrompt: Boolean,
    hasUnappliedChanges: Boolean,
    isApplying: Boolean,
    onApplyClick: () -> Unit,
    onSetWallpaperClick: () -> Unit,
    onChangeScreensClick: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (isApplying) {
                ExpressiveWavyProgressBar(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 568.dp)
                        .testTag("apply_wavy_progress"),
                )
            }

            if (showLockScreenPrompt) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 568.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.lock_screen_not_using_dayfall),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(
                        onClick = onChangeScreensClick,
                        shapes = ButtonDefaults.shapes(),
                        contentPadding = ButtonDefaults.SmallContentPadding,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = ButtonDefaults.MinHeight)
                            .testTag("use_on_lock_screen_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.action_use_on_lock_screen),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }

            val buttonModifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 568.dp)
                .minimumInteractiveComponentSize()
                .heightIn(min = 48.dp)
                .testTag("set_wallpaper_button")

            when {
                !isDayfallActive -> {
                    Button(
                        onClick = onSetWallpaperClick,
                        enabled = !isApplying,
                        shapes = ButtonDefaults.shapes(),
                        contentPadding = ButtonDefaults.ContentPadding,
                        modifier = buttonModifier,
                    ) {
                        Text(
                            text = stringResource(R.string.action_set_wallpaper),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                hasUnappliedChanges -> {
                    Button(
                        onClick = onApplyClick,
                        enabled = !isApplying,
                        shapes = ButtonDefaults.shapes(),
                        contentPadding = ButtonDefaults.ContentPadding,
                        modifier = buttonModifier,
                    ) {
                        Text(
                            text = stringResource(R.string.action_apply),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                else -> {
                    FilledTonalButton(
                        onClick = {},
                        enabled = false,
                        shapes = ButtonDefaults.shapes(),
                        contentPadding = ButtonDefaults.ContentPadding,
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
                }
            }

            if (isDayfallActive) {
                TextButton(
                    onClick = onChangeScreensClick,
                    shapes = ButtonDefaults.shapes(),
                    contentPadding = ButtonDefaults.SmallContentPadding,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = ButtonDefaults.MinHeight)
                        .testTag("change_screens_button"),
                ) {
                    Text(
                        text = stringResource(R.string.action_change_screens),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Preview(showBackground = true)
@Composable
private fun HomeScreenDraftPreview() {
    DayfallTheme(darkTheme = false, dynamicColor = false) {
        HomeScreen(
            uiState = HomeUiState(
                draft = DraftState(
                    mode = WallpaperMode.ONE_IMAGE,
                    lightSlot = SlotDraft(origin = SlotOrigin.SOURCE, accentArgb = 0xFF3B82F6.toInt()),
                    darkSlot = SlotDraft(origin = SlotOrigin.AUTO),
                    autoSourceIsDark = false,
                    autoStyle = AutoStyle.SOFT,
                    autoStrength = 80,
                    draftRevision = 2L,
                    appliedRevision = 1L,
                ),
                isDayfallActive = true,
                hasDraftAutoSource = true,
            ),
            snackbarHostState = SnackbarHostState(),
            onModeSelected = {},
            onEditSlot = {},
            onReplaceImage = {},
            onRegenerateAutomatically = {},
            onResetWallpaper = {},
            onAutoStyleSelected = {},
            onAutoStrengthChanged = {},
            onAutoStrengthChangeFinished = {},
            onDiscardChanges = {},
            onSavePairClick = {},
            onOpenLibrary = {},
            onOpenSettings = {},
            onApplyClick = {},
            onSetWallpaperClick = {},
            onChangeScreensClick = {},
        )
    }
}
