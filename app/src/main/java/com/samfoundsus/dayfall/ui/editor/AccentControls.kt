package com.samfoundsus.dayfall.ui.editor

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.animateDpAsState
import com.example.R
import com.samfoundsus.dayfall.data.AccentColors
import com.samfoundsus.dayfall.data.AccentSwatch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AccentToolPanel(
    selectedAccentArgb: Int?,
    isDarkSlot: Boolean,
    enabled: Boolean,
    onAccentSelected: (Int?) -> Unit,
    onOpenMoreColors: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val inlineSwatches = remember {
        AccentColors.CURATED_SWATCHES.take(AccentColors.INLINE_SWATCH_COUNT)
    }
    val selectedInFirstEight = selectedAccentArgb != null &&
        inlineSwatches.any { it.argb == selectedAccentArgb }
    val showNinthSwatch = selectedAccentArgb != null && !selectedInFirstEight

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.tool_accent),
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
            )

            if (selectedAccentArgb != null) {
                AccentPalettePreviewChip(
                    accentArgb = selectedAccentArgb,
                    isDarkSlot = isDarkSlot,
                    modifier = Modifier.testTag("accent_preview_chip"),
                )
            } else {
                Text(
                    text = stringResource(R.string.label_auto),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("accent_auto_status"),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = selectedAccentArgb == null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ToggleOn)
                    onAccentSelected(null)
                },
                enabled = enabled,
                label = {
                    Text(
                        text = stringResource(R.string.label_auto),
                        style = MaterialTheme.typography.labelMedium,
                    )
                },
                leadingIcon = if (selectedAccentArgb == null) {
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
                shape = FilterChipDefaults.shape,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .heightIn(min = FilterChipDefaults.Height)
                    .padding(end = 4.dp)
                    .testTag("accent_auto_chip"),
            )

            inlineSwatches.forEachIndexed { index, swatch ->
                ColorSwatchButton(
                    argb = swatch.argb,
                    selected = selectedAccentArgb == swatch.argb,
                    enabled = enabled,
                    contentDesc = swatch.name,
                    circleSize = 36.dp,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onAccentSelected(swatch.argb)
                    },
                    testTag = "accent_swatch_$index",
                )
            }

            if (showNinthSwatch) {
                val activeArgb = selectedAccentArgb
                val label = AccentColors.swatchNameFor(activeArgb)
                    ?: stringResource(R.string.label_custom)
                ColorSwatchButton(
                    argb = activeArgb,
                    selected = true,
                    enabled = enabled,
                    contentDesc = label,
                    circleSize = 36.dp,
                    onClick = onOpenMoreColors,
                    testTag = "accent_swatch_active_extra",
                )
            }

            AssistChip(
                onClick = onOpenMoreColors,
                enabled = enabled,
                label = {
                    Text(
                        text = stringResource(R.string.action_more),
                        style = MaterialTheme.typography.labelMedium,
                    )
                },
                leadingIcon = {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_grid_view),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .heightIn(min = FilterChipDefaults.Height)
                    .padding(start = 4.dp)
                    .testTag("accent_more_chip"),
            )
        }

        Text(
            text = stringResource(R.string.accent_helper_text),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("accent_helper_text"),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AccentColorsSheet(
    selectedAccentArgb: Int?,
    isDarkSlot: Boolean,
    onDismiss: () -> Unit,
    onAccentSelected: (Int?) -> Unit,
    onOpenCustomPicker: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current
    val isPresetSelected = selectedAccentArgb != null &&
        AccentColors.CURATED_SWATCHES.any { it.argb == selectedAccentArgb }
    val customSelectedArgb = if (selectedAccentArgb != null && !isPresetSelected) {
        selectedAccentArgb
    } else {
        null
    }

    // Build rows of 6 items (28 curated swatches + 1 trailing Custom swatch = 29 items).
    val gridItems: List<AccentSwatch?> = remember {
        AccentColors.CURATED_SWATCHES + listOf(null)
    }
    val rows = remember(gridItems) { gridItems.chunked(6) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.accent_colors_sheet_title),
                        style = MaterialTheme.typography.headlineSmallEmphasized,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("accent_sheet_title"),
                    )

                    if (selectedAccentArgb != null) {
                        AccentPalettePreviewChip(
                            accentArgb = selectedAccentArgb,
                            isDarkSlot = isDarkSlot,
                        )
                    }
                }

                FilterChip(
                    selected = selectedAccentArgb == null,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ToggleOn)
                        onAccentSelected(null)
                        onDismiss()
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.label_auto),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    },
                    leadingIcon = if (selectedAccentArgb == null) {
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
                    shape = FilterChipDefaults.shape,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = FilterChipDefaults.Height)
                        .testTag("accent_sheet_auto_chip"),
                )

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val gap = 12.dp
                    val rawSize = (maxWidth - gap * 5) / 6f
                    val swatchSize = rawSize.coerceAtMost(48.dp)

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(gap),
                    ) {
                        rows.forEachIndexed { rowIndex, rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(gap),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                rowItems.forEachIndexed { colIndex, swatch ->
                                    if (swatch != null) {
                                        val globalIndex = rowIndex * 6 + colIndex
                                        ColorSwatchButton(
                                            argb = swatch.argb,
                                            selected = selectedAccentArgb == swatch.argb,
                                            enabled = true,
                                            contentDesc = swatch.name,
                                            circleSize = swatchSize,
                                            touchSize = swatchSize.coerceAtLeast(48.dp),
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                                onAccentSelected(swatch.argb)
                                                onDismiss()
                                            },
                                            testTag = "accent_sheet_swatch_$globalIndex",
                                        )
                                    } else {
                                        CustomAccentSwatchButton(
                                            customArgb = customSelectedArgb,
                                            enabled = true,
                                            circleSize = swatchSize,
                                            touchSize = swatchSize.coerceAtLeast(48.dp),
                                            onClick = onOpenCustomPicker,
                                            testTag = "accent_custom_button",
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AccentPalettePreviewChip(
    accentArgb: Int,
    isDarkSlot: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = remember(accentArgb, isDarkSlot) {
        AccentColors.derivePalette(accentArgb, isDarkSlot)
    }
    val shape = RoundedCornerShape(10.dp)
    val tones = listOf(
        palette.primaryArgb,
        palette.secondaryArgb,
        palette.tertiaryArgb,
        palette.surfaceTintArgb,
    )

    Row(
        modifier = modifier
            .height(26.dp)
            .width(104.dp)
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
    ) {
        tones.forEach { toneArgb ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(Color(toneArgb)),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ColorSwatchButton(
    argb: Int,
    selected: Boolean,
    enabled: Boolean,
    contentDesc: String,
    circleSize: Dp,
    touchSize: Dp = 48.dp,
    onClick: () -> Unit,
    testTag: String,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val cornerRadius by animateDpAsState(
        targetValue = when {
            pressed -> 10.dp
            selected -> 14.dp
            else -> circleSize / 2f
        },
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "swatch_corner",
    )
    val swatchShape = RoundedCornerShape(cornerRadius)
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val borderWidth = if (selected) 2.dp else 1.dp
    val checkTint = if (AccentColors.relativeLuminance(argb) > 0.55f) {
        Color.Black
    } else {
        Color.White
    }

    Box(
        modifier = Modifier
            .size(touchSize)
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics { contentDescription = contentDesc }
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(circleSize)
                .clip(swatchShape)
                .background(Color(argb))
                .border(borderWidth, borderColor, swatchShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    tint = checkTint,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CustomAccentSwatchButton(
    customArgb: Int?,
    enabled: Boolean,
    circleSize: Dp,
    touchSize: Dp = 48.dp,
    onClick: () -> Unit,
    testTag: String,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val cornerRadius by animateDpAsState(
        targetValue = when {
            pressed -> 10.dp
            customArgb != null -> 14.dp
            else -> circleSize / 2f
        },
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "custom_swatch_corner",
    )
    val swatchShape = RoundedCornerShape(cornerRadius)
    val fillColor = customArgb?.let { Color(it) } ?: MaterialTheme.colorScheme.surfaceContainerHigh
    val borderColor = if (customArgb != null) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val borderWidth = if (customArgb != null) 2.dp else 1.dp
    val iconTint = if (customArgb != null) {
        if (AccentColors.relativeLuminance(customArgb) > 0.55f) Color.Black else Color.White
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val cdText = stringResource(R.string.cd_custom_accent)

    Box(
        modifier = Modifier
            .size(touchSize)
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = cdText }
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(circleSize)
                .clip(swatchShape)
                .background(fillColor)
                .border(borderWidth, borderColor, swatchShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CustomColorPickerSheet(
    initialArgb: Int?,
    isDarkSlot: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current
    val startArgb = initialArgb ?: AccentColors.CURATED_SWATCHES.first().argb
    val startHsl = remember(startArgb) { AccentColors.rgbToHsl(startArgb) }

    var hue by remember(startArgb) { mutableFloatStateOf(startHsl[0]) }
    var saturation by remember(startArgb) { mutableFloatStateOf(startHsl[1]) }
    var lightness by remember(startArgb) { mutableFloatStateOf(startHsl[2]) }

    val currentArgb = AccentColors.hslToRgb(hue, saturation, lightness)
    val quantizedHue = (hue * 2f).roundToInt() / 2f
    val slBitmap = remember(quantizedHue) { buildSaturationLightnessBitmap(quantizedHue) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.accent_custom_title),
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    AccentPalettePreviewChip(
                        accentArgb = currentArgb,
                        isDarkSlot = isDarkSlot,
                        modifier = Modifier.testTag("custom_picker_preview_chip"),
                    )
                }

                SaturationLightnessSquare(
                    slBitmap = slBitmap,
                    saturation = saturation,
                    lightness = lightness,
                    currentArgb = currentArgb,
                    onPositionChanged = { newSat, newLight ->
                        saturation = newSat
                        lightness = newLight
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .testTag("custom_picker_sl_square"),
                )

                HueSliderBar(
                    hue = hue,
                    onHueChanged = { hue = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("custom_picker_hue_slider"),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        shapes = ButtonDefaults.shapes(),
                        contentPadding = ButtonDefaults.SmallContentPadding,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = ButtonDefaults.MinHeight)
                            .testTag("custom_picker_cancel_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.action_cancel),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }

                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                            onConfirm(currentArgb)
                        },
                        shapes = ButtonDefaults.shapes(),
                        contentPadding = ButtonDefaults.SmallContentPadding,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = ButtonDefaults.MinHeight)
                            .testTag("custom_picker_done_button"),
                    ) {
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
private fun SaturationLightnessSquare(
    slBitmap: ImageBitmap,
    saturation: Float,
    lightness: Float,
    currentArgb: Int,
    onPositionChanged: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(20.dp)
    val outlineColor = MaterialTheme.colorScheme.outlineVariant

    Canvas(
        modifier = modifier
            .clip(shape)
            .border(1.dp, outlineColor, shape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    fun update(pos: Offset) {
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val s = (pos.x / w).coerceIn(0f, 1f)
                        val l = (1f - pos.y / h).coerceIn(0f, 1f)
                        onPositionChanged(s, l)
                    }
                    update(down.position)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) break
                        change.consume()
                        update(change.position)
                    }
                }
            },
    ) {
        drawImage(
            image = slBitmap,
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1)),
            filterQuality = FilterQuality.Medium,
        )

        val cx = (saturation * size.width).coerceIn(0f, size.width)
        val cy = ((1f - lightness) * size.height).coerceIn(0f, size.height)
        val radiusPx = 11.dp.toPx()

        drawCircle(
            color = Color(currentArgb),
            radius = radiusPx,
            center = Offset(cx, cy),
        )
        drawCircle(
            color = Color.White,
            radius = radiusPx,
            center = Offset(cx, cy),
            style = Stroke(width = 2.5.dp.toPx()),
        )
        drawCircle(
            color = Color.Black.copy(alpha = 0.35f),
            radius = radiusPx + 1.5.dp.toPx(),
            center = Offset(cx, cy),
            style = Stroke(width = 1.dp.toPx()),
        )
    }
}

@Composable
private fun HueSliderBar(
    hue: Float,
    onHueChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hueBrush = remember {
        Brush.horizontalGradient(
            colors = listOf(
                Color(0xFFFF0000),
                Color(0xFFFFFF00),
                Color(0xFF00FF00),
                Color(0xFF00FFFF),
                Color(0xFF0000FF),
                Color(0xFFFF00FF),
                Color(0xFFFF0000),
            ),
        )
    }
    val outlineColor = MaterialTheme.colorScheme.outlineVariant

    Canvas(
        modifier = modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                fun update(pos: Offset) {
                    val trackInset = 14.dp.toPx()
                    val usableWidth = (size.width - trackInset * 2f).coerceAtLeast(1f)
                    val fraction = ((pos.x - trackInset) / usableWidth).coerceIn(0f, 1f)
                    onHueChanged(fraction * 360f)
                }
                update(down.position)
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull() ?: break
                    if (!change.pressed) break
                    change.consume()
                    update(change.position)
                }
            }
        },
    ) {
        val trackHeight = 16.dp.toPx()
        val trackInset = 14.dp.toPx()
        val trackTop = (size.height - trackHeight) * 0.5f
        val trackWidth = (size.width - trackInset * 2f).coerceAtLeast(1f)
        val corner = CornerRadius(trackHeight * 0.5f, trackHeight * 0.5f)

        drawRoundRect(
            brush = hueBrush,
            topLeft = Offset(trackInset, trackTop),
            size = Size(trackWidth, trackHeight),
            cornerRadius = corner,
        )
        drawRoundRect(
            color = outlineColor,
            topLeft = Offset(trackInset, trackTop),
            size = Size(trackWidth, trackHeight),
            cornerRadius = corner,
            style = Stroke(width = 1.dp.toPx()),
        )

        val thumbX = trackInset + ((hue / 360f).coerceIn(0f, 1f) * trackWidth)
        val thumbCenter = Offset(thumbX, size.height * 0.5f)
        val thumbRadius = 13.dp.toPx()
        val hueColor = Color(AccentColors.hslToRgb(hue, 1f, 0.5f))

        drawCircle(
            color = hueColor,
            radius = thumbRadius,
            center = thumbCenter,
        )
        drawCircle(
            color = Color.White,
            radius = thumbRadius,
            center = thumbCenter,
            style = Stroke(width = 2.5.dp.toPx()),
        )
        drawCircle(
            color = Color.Black.copy(alpha = 0.35f),
            radius = thumbRadius + 1.5.dp.toPx(),
            center = thumbCenter,
            style = Stroke(width = 1.dp.toPx()),
        )
    }
}

private fun buildSaturationLightnessBitmap(hue: Float): ImageBitmap {
    val size = 64
    val pixels = IntArray(size * size)
    val maxIdx = (size - 1).toFloat()
    for (y in 0 until size) {
        val l = 1f - (y / maxIdx)
        val rowOffset = y * size
        for (x in 0 until size) {
            val s = x / maxIdx
            pixels[rowOffset + x] = AccentColors.hslToRgb(hue, s, l)
        }
    }
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    bmp.setPixels(pixels, 0, size, 0, 0, size, size)
    return bmp.asImageBitmap()
}
