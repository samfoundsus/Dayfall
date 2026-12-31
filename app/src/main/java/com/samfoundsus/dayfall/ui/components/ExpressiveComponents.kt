package com.samfoundsus.dayfall.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.samfoundsus.dayfall.ui.theme.LocalReduceMotion
import kotlin.math.roundToInt

/**
 * Thick Material 3 Expressive slider built on the M3 1.5.0 [SliderState] API.
 * Emits light haptic feedback when the rounded integer step changes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpressiveSlider(
    value: Int,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
    trackHeight: Dp = 14.dp,
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val sliderState = rememberSliderState(
        value = value.toFloat(),
        trackRange = valueRange,
    )
    var lastHapticStep by remember { mutableIntStateOf(value) }

    LaunchedEffect(value) {
        if (sliderState.value.roundToInt() != value) {
            sliderState.value = value.toFloat().coerceIn(valueRange.start, valueRange.endInclusive)
        }
        lastHapticStep = value
    }

    val colors = SliderDefaults.colors(
        thumbColor = MaterialTheme.colorScheme.primary,
        activeTrackColor = MaterialTheme.colorScheme.primary,
        inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        activeTickColor = MaterialTheme.colorScheme.onPrimary,
        inactiveTickColor = MaterialTheme.colorScheme.outlineVariant,
    )

    Slider(
        state = sliderState,
        onValueChange = { nextRaw ->
            sliderState.value = nextRaw
            val nextInt = nextRaw.roundToInt()
            if (nextInt != lastHapticStep) {
                lastHapticStep = nextInt
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onValueChange(nextInt)
            }
        },
        onValueChangeFinished = onValueChangeFinished,
        enabled = enabled,
        colors = colors,
        interactionSource = interactionSource,
        thumb = {
            SliderDefaults.Thumb(
                interactionSource = interactionSource,
                colors = colors,
                enabled = enabled,
            )
        },
        track = { state ->
            SliderDefaults.Track(
                sliderState = state,
                modifier = Modifier.height(trackHeight),
                enabled = enabled,
                colors = colors,
                drawStopIndicator = null,
            )
        },
        modifier = modifier,
    )
}

/**
 * Shows an expressive morphing [LoadingIndicator] for short waits,
 * falling back to a static indicator when "Remove animations" is active.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveLoadingIndicator(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    size: Dp = 32.dp,
) {
    val reduceMotion = LocalReduceMotion.current
    if (reduceMotion) {
        CircularProgressIndicator(
            progress = { 0.72f },
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            strokeWidth = 3.dp,
            modifier = modifier.size(size),
        )
    } else {
        LoadingIndicator(
            color = color,
            modifier = modifier.size(size),
        )
    }
}

/**
 * Shows an expressive wavy linear progress bar during Apply / save actions,
 * falling back to a static bar when "Remove animations" is active.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveWavyProgressBar(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
) {
    val reduceMotion = LocalReduceMotion.current
    if (reduceMotion) {
        LinearProgressIndicator(
            progress = { 0.65f },
            color = color,
            trackColor = trackColor,
            modifier = modifier,
        )
    } else {
        LinearWavyProgressIndicator(
            color = color,
            trackColor = trackColor,
            modifier = modifier,
        )
    }
}

/**
 * Expressive rounded snackbar host styled with theme color roles.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    SnackbarHost(
        hostState = hostState,
        modifier = modifier,
    ) { data ->
        val actionLabel = data.visuals.actionLabel
        Snackbar(
            shape = MaterialTheme.shapes.medium,
            containerColor = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            actionContentColor = MaterialTheme.colorScheme.inversePrimary,
            action = if (actionLabel != null) {
                {
                    TextButton(
                        onClick = { data.performAction() },
                        shapes = ButtonDefaults.shapes(),
                        contentPadding = ButtonDefaults.SmallContentPadding,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.inversePrimary,
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = ButtonDefaults.MinHeight),
                    ) {
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                        )
                    }
                }
            } else {
                null
            },
            modifier = Modifier.padding(horizontal = 4.dp),
        ) {
            Text(
                text = data.visuals.message,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
