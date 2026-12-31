package com.samfoundsus.dayfall.ui

import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.R
import com.samfoundsus.dayfall.imagegen.NormalizedCropRect
import com.samfoundsus.dayfall.ui.components.ExpressiveWavyProgressBar
import kotlin.math.max

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CropScreen(
    session: CropSession,
    onCancel: () -> Unit,
    onDone: (RectF) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(enabled = !session.isSaving) {
        onCancel()
    }

    val haptic = LocalHapticFeedback.current
    val bitmap = session.bitmap
    val initialCrop = session.initialCrop
    var frameSize by remember(bitmap, initialCrop) { mutableStateOf(IntSize.Zero) }
    var initializedTransform by remember(bitmap, initialCrop) { mutableStateOf(false) }
    var zoom by remember(bitmap, initialCrop) { mutableFloatStateOf(1f) }
    var offsetX by remember(bitmap, initialCrop) { mutableFloatStateOf(0f) }
    var offsetY by remember(bitmap, initialCrop) { mutableFloatStateOf(0f) }

    val drawMatrix = remember { Matrix() }
    val drawPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(session.titleRes),
                        style = MaterialTheme.typography.headlineSmallEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (session.isSaving) {
                        ExpressiveWavyProgressBar(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 568.dp),
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 568.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = onCancel,
                            enabled = !session.isSaving,
                            shapes = ButtonDefaults.shapes(),
                            contentPadding = ButtonDefaults.SmallContentPadding,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = ButtonDefaults.MinHeight)
                                .testTag("crop_cancel_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.action_cancel),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }

                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                val rect = computeSourceCropRect(
                                    bitmapWidth = bitmap.width,
                                    bitmapHeight = bitmap.height,
                                    frameWidth = frameSize.width,
                                    frameHeight = frameSize.height,
                                    zoom = zoom,
                                    offsetX = offsetX,
                                    offsetY = offsetY,
                                )
                                onDone(rect)
                            },
                            enabled = !session.isSaving && frameSize.width > 0 && frameSize.height > 0,
                            shapes = ButtonDefaults.shapes(),
                            contentPadding = ButtonDefaults.SmallContentPadding,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = ButtonDefaults.MinHeight)
                                .testTag("crop_done_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.action_done),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            val frameShape = RoundedCornerShape(28.dp)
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
                    .border(
                        width = 1.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = frameShape,
                    )
                    .onSizeChanged { newSize ->
                        frameSize = newSize
                        if (!initializedTransform && newSize.width > 0 && newSize.height > 0) {
                            val initial = computeInitialCropTransform(
                                bitmapWidth = bitmap.width,
                                bitmapHeight = bitmap.height,
                                frameWidth = newSize.width,
                                frameHeight = newSize.height,
                                initialCrop = initialCrop,
                            )
                            zoom = initial.zoom
                            offsetX = initial.offsetX
                            offsetY = initial.offsetY
                            initializedTransform = true
                        } else {
                            val clamped = clampCropOffset(
                                bitmapWidth = bitmap.width,
                                bitmapHeight = bitmap.height,
                                frameWidth = newSize.width,
                                frameHeight = newSize.height,
                                zoom = zoom,
                                offsetX = offsetX,
                                offsetY = offsetY,
                            )
                            offsetX = clamped.first
                            offsetY = clamped.second
                        }
                    }
                    .pointerInput(bitmap, initialCrop) {
                        detectTransformGestures { centroid, pan, gestureZoom, _ ->
                            val fw = frameSize.width.toFloat()
                            val fh = frameSize.height.toFloat()
                            if (fw <= 0f || fh <= 0f) return@detectTransformGestures

                            val oldZoom = zoom
                            val newZoom = (oldZoom * gestureZoom).coerceIn(MIN_ZOOM, MAX_ZOOM)
                            val zoomFactor = newZoom / oldZoom

                            // Keep the point under the user's pinch centroid anchored during zoom.
                            val rawX = (offsetX + fw * 0.5f - centroid.x) * zoomFactor +
                                centroid.x - fw * 0.5f + pan.x
                            val rawY = (offsetY + fh * 0.5f - centroid.y) * zoomFactor +
                                centroid.y - fh * 0.5f + pan.y

                            val (clampedX, clampedY) = clampCropOffset(
                                bitmapWidth = bitmap.width,
                                bitmapHeight = bitmap.height,
                                frameWidth = frameSize.width,
                                frameHeight = frameSize.height,
                                zoom = newZoom,
                                offsetX = rawX,
                                offsetY = rawY,
                            )

                            zoom = newZoom
                            offsetX = clampedX
                            offsetY = clampedY
                        }
                    }
                    .testTag("crop_frame"),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (bitmap.isRecycled || size.width <= 0f || size.height <= 0f) {
                        return@Canvas
                    }
                    val baseScale = computeBaseFillScale(
                        bitmapWidth = bitmap.width.toFloat(),
                        bitmapHeight = bitmap.height.toFloat(),
                        frameWidth = size.width,
                        frameHeight = size.height,
                    )
                    val totalScale = baseScale * zoom
                    drawMatrix.reset()
                    drawMatrix.postTranslate(-bitmap.width * 0.5f, -bitmap.height * 0.5f)
                    drawMatrix.postScale(totalScale, totalScale)
                    drawMatrix.postTranslate(
                        size.width * 0.5f + offsetX,
                        size.height * 0.5f + offsetY,
                    )
                    drawIntoCanvas { canvas ->
                        canvas.nativeCanvas.drawBitmap(bitmap, drawMatrix, drawPaint)
                    }
                }
            }
        }
    }
}

private const val MIN_ZOOM = 1f
private const val MAX_ZOOM = 5f

internal data class CropTransform(
    val zoom: Float,
    val offsetX: Float,
    val offsetY: Float,
)

internal fun computeInitialCropTransform(
    bitmapWidth: Int,
    bitmapHeight: Int,
    frameWidth: Int,
    frameHeight: Int,
    initialCrop: NormalizedCropRect,
): CropTransform {
    if (bitmapWidth <= 0 || bitmapHeight <= 0 || frameWidth <= 0 || frameHeight <= 0) {
        return CropTransform(zoom = 1f, offsetX = 0f, offsetY = 0f)
    }
    val bmpW = bitmapWidth.toFloat()
    val bmpH = bitmapHeight.toFloat()
    val fw = frameWidth.toFloat()
    val fh = frameHeight.toFloat()

    val safe = initialCrop.clamped()
    val cropW = ((safe.right - safe.left) * bmpW).coerceAtLeast(1f)
    val cropH = ((safe.bottom - safe.top) * bmpH).coerceAtLeast(1f)
    val baseScale = computeBaseFillScale(bmpW, bmpH, fw, fh)
    val desiredScale = max(fw / cropW, fh / cropH)
    val zoom = (desiredScale / baseScale).coerceIn(MIN_ZOOM, MAX_ZOOM)
    val actualScale = baseScale * zoom

    val centerX = (safe.left + safe.right) * 0.5f * bmpW
    val centerY = (safe.top + safe.bottom) * 0.5f * bmpH
    val rawOffsetX = (bmpW * 0.5f - centerX) * actualScale
    val rawOffsetY = (bmpH * 0.5f - centerY) * actualScale
    val (clampedX, clampedY) = clampCropOffset(
        bitmapWidth = bitmapWidth,
        bitmapHeight = bitmapHeight,
        frameWidth = frameWidth,
        frameHeight = frameHeight,
        zoom = zoom,
        offsetX = rawOffsetX,
        offsetY = rawOffsetY,
    )
    return CropTransform(zoom = zoom, offsetX = clampedX, offsetY = clampedY)
}

internal fun computeBaseFillScale(
    bitmapWidth: Float,
    bitmapHeight: Float,
    frameWidth: Float,
    frameHeight: Float,
): Float {
    if (bitmapWidth <= 0f || bitmapHeight <= 0f || frameWidth <= 0f || frameHeight <= 0f) {
        return 1f
    }
    return max(frameWidth / bitmapWidth, frameHeight / bitmapHeight)
}

internal fun clampCropOffset(
    bitmapWidth: Int,
    bitmapHeight: Int,
    frameWidth: Int,
    frameHeight: Int,
    zoom: Float,
    offsetX: Float,
    offsetY: Float,
): Pair<Float, Float> {
    if (bitmapWidth <= 0 || bitmapHeight <= 0 || frameWidth <= 0 || frameHeight <= 0) {
        return 0f to 0f
    }
    val baseScale = computeBaseFillScale(
        bitmapWidth = bitmapWidth.toFloat(),
        bitmapHeight = bitmapHeight.toFloat(),
        frameWidth = frameWidth.toFloat(),
        frameHeight = frameHeight.toFloat(),
    )
    val scaledWidth = bitmapWidth * baseScale * zoom
    val scaledHeight = bitmapHeight * baseScale * zoom
    val maxOffsetX = ((scaledWidth - frameWidth) * 0.5f).coerceAtLeast(0f)
    val maxOffsetY = ((scaledHeight - frameHeight) * 0.5f).coerceAtLeast(0f)
    return offsetX.coerceIn(-maxOffsetX, maxOffsetX) to offsetY.coerceIn(-maxOffsetY, maxOffsetY)
}

internal fun computeSourceCropRect(
    bitmapWidth: Int,
    bitmapHeight: Int,
    frameWidth: Int,
    frameHeight: Int,
    zoom: Float,
    offsetX: Float,
    offsetY: Float,
): RectF {
    val bmpW = bitmapWidth.toFloat().coerceAtLeast(1f)
    val bmpH = bitmapHeight.toFloat().coerceAtLeast(1f)
    if (frameWidth <= 0 || frameHeight <= 0) {
        return RectF(0f, 0f, bmpW, bmpH)
    }

    val fw = frameWidth.toFloat()
    val fh = frameHeight.toFloat()
    val scale = computeBaseFillScale(bmpW, bmpH, fw, fh) * zoom.coerceAtLeast(MIN_ZOOM)

    val left = ((-fw * 0.5f - offsetX) / scale + bmpW * 0.5f).coerceIn(0f, bmpW)
    val top = ((-fh * 0.5f - offsetY) / scale + bmpH * 0.5f).coerceIn(0f, bmpH)
    val right = ((fw * 0.5f - offsetX) / scale + bmpW * 0.5f).coerceIn(left, bmpW)
    val bottom = ((fh * 0.5f - offsetY) / scale + bmpH * 0.5f).coerceIn(top, bmpH)
    return RectF(left, top, right, bottom)
}
