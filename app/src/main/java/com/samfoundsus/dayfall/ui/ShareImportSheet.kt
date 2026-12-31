package com.samfoundsus.dayfall.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.samfoundsus.dayfall.ui.components.ExpressiveLoadingIndicator
import com.samfoundsus.dayfall.ui.components.ExpressiveWavyProgressBar

data class ShareImportItem(
    val uri: Uri,
    val displayName: String?,
    val thumbnail: Bitmap,
)

sealed interface ShareImportSession {
    data object Loading : ShareImportSession

    data class SingleImage(
        val item: ShareImportItem,
        val isImporting: Boolean = false,
    ) : ShareImportSession

    data class TwoImages(
        val lightItem: ShareImportItem,
        val darkItem: ShareImportItem,
        val isImporting: Boolean = false,
    ) : ShareImportSession
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ShareImportBottomSheet(
    session: ShareImportSession,
    onDismiss: () -> Unit,
    onSwapTwoImages: () -> Unit,
    onConfirmImport: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current
    val isBusy = session is ShareImportSession.Loading ||
        (session is ShareImportSession.SingleImage && session.isImporting) ||
        (session is ShareImportSession.TwoImages && session.isImporting)
    val isImporting = (session is ShareImportSession.SingleImage && session.isImporting) ||
        (session is ShareImportSession.TwoImages && session.isImporting)

    ModalBottomSheet(
        onDismissRequest = { if (!isBusy) onDismiss() },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.share_import_title),
                style = MaterialTheme.typography.headlineSmallEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("share_import_title"),
            )

            when (session) {
                ShareImportSession.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        ExpressiveLoadingIndicator(size = 44.dp)
                    }
                }

                is ShareImportSession.SingleImage -> {
                    Text(
                        text = stringResource(R.string.share_import_single_summary),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    ShareThumbCard(
                        bitmap = session.item.thumbnail,
                        label = stringResource(R.string.mode_one_image),
                        contentDescription = stringResource(R.string.cd_shared_image_preview),
                        modifier = Modifier.width(128.dp),
                    )
                }

                is ShareImportSession.TwoImages -> {
                    Text(
                        text = stringResource(R.string.share_import_two_summary),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 320.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                    ) {
                        ShareThumbCard(
                            bitmap = session.lightItem.thumbnail,
                            label = stringResource(R.string.label_light_mode),
                            contentDescription = stringResource(R.string.cd_light_wallpaper_preview),
                            modifier = Modifier.weight(1f),
                        )
                        ShareThumbCard(
                            bitmap = session.darkItem.thumbnail,
                            label = stringResource(R.string.label_dark_mode),
                            contentDescription = stringResource(R.string.cd_dark_wallpaper_preview),
                            modifier = Modifier.weight(1f),
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.ToggleOn)
                            onSwapTwoImages()
                        },
                        enabled = !session.isImporting,
                        shapes = ButtonDefaults.shapes(),
                        contentPadding = ButtonDefaults.SmallContentPadding,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = ButtonDefaults.MinHeight)
                            .testTag("share_import_swap_button"),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_swap_horiz),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_swap),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }

            if (isImporting) {
                ExpressiveWavyProgressBar(
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onDismiss,
                    enabled = !isBusy,
                    shapes = ButtonDefaults.shapes(),
                    contentPadding = ButtonDefaults.SmallContentPadding,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = ButtonDefaults.MinHeight)
                        .testTag("share_import_cancel_button"),
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        onConfirmImport()
                    },
                    enabled = !isBusy,
                    shapes = ButtonDefaults.shapes(),
                    contentPadding = ButtonDefaults.SmallContentPadding,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = ButtonDefaults.MinHeight)
                        .testTag("share_import_confirm_button"),
                ) {
                    Text(
                        text = stringResource(R.string.action_import),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun ShareThumbCard(
    bitmap: Bitmap,
    label: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(9f / 19.5f)
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            if (!bitmap.isRecycled) {
                val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
                Image(
                    bitmap = imageBitmap,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLargeEmphasized,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
