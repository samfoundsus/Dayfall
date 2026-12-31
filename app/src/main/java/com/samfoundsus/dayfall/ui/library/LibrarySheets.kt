package com.samfoundsus.dayfall.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.samfoundsus.dayfall.data.LibraryRepository
import com.samfoundsus.dayfall.ui.components.ExpressiveWavyProgressBar

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class,
)
@Composable
fun SavePairBottomSheet(
    sheetStateModel: SavePairSheetState,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSaveAsNew: (name: String) -> Unit,
    onUpdateExisting: (pairId: String, name: String) -> Unit,
    onOpenLibrary: () -> Unit,
) {
    val modalState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current
    var updateExistingSelected by remember(sheetStateModel) {
        mutableStateOf(sheetStateModel.canUpdateExisting)
    }
    var nameText by remember(sheetStateModel) {
        mutableStateOf(sheetStateModel.defaultName)
    }

    val blockedByLimit = sheetStateModel.isLimitReached && !updateExistingSelected

    ModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = modalState,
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
                Text(
                    text = stringResource(R.string.save_pair_sheet_title),
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                if (sheetStateModel.canUpdateExisting && sheetStateModel.existingPairName != null) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = updateExistingSelected,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.ToggleOn)
                                updateExistingSelected = true
                                nameText = sheetStateModel.existingPairName
                            },
                            label = {
                                Text(
                                    text = stringResource(
                                        R.string.action_update_pair_named,
                                        sheetStateModel.existingPairName,
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            },
                            leadingIcon = if (updateExistingSelected) {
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
                                .testTag("save_mode_update_chip"),
                        )

                        FilterChip(
                            selected = !updateExistingSelected,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.ToggleOn)
                                updateExistingSelected = false
                                if (nameText == sheetStateModel.existingPairName) {
                                    nameText = ""
                                }
                            },
                            label = {
                                Text(
                                    text = stringResource(R.string.action_save_as_new),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            },
                            leadingIcon = if (!updateExistingSelected) {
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
                                .testTag("save_mode_new_chip"),
                        )
                    }
                }

                if (blockedByLimit) {
                    Text(
                        text = stringResource(
                            R.string.library_limit_reached_message,
                            LibraryRepository.MAX_SAVED_PAIRS,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("save_limit_message"),
                    )
                } else {
                    OutlinedTextField(
                        value = nameText,
                        onValueChange = { if (it.length <= 48) nameText = it },
                        singleLine = true,
                        enabled = !isSaving,
                        shape = RoundedCornerShape(16.dp),
                        label = {
                            Text(
                                text = stringResource(R.string.label_pair_name),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_pair_name_input"),
                    )
                }

                if (isSaving) {
                    ExpressiveWavyProgressBar(modifier = Modifier.fillMaxWidth())
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        enabled = !isSaving,
                        shapes = ButtonDefaults.shapes(),
                        contentPadding = ButtonDefaults.SmallContentPadding,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = ButtonDefaults.MinHeight)
                            .testTag("save_pair_cancel_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.action_cancel),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }

                    if (blockedByLimit) {
                        Button(
                            onClick = {
                                onDismiss()
                                onOpenLibrary()
                            },
                            shapes = ButtonDefaults.shapes(),
                            contentPadding = ButtonDefaults.SmallContentPadding,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = ButtonDefaults.MinHeight)
                                .testTag("save_open_library_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.action_open_library),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    } else {
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                val existingId = sheetStateModel.existingPairId
                                if (updateExistingSelected && existingId != null) {
                                    onUpdateExisting(existingId, nameText)
                                } else {
                                    onSaveAsNew(nameText)
                                }
                            },
                            enabled = !isSaving,
                            shapes = ButtonDefaults.shapes(),
                            contentPadding = ButtonDefaults.SmallContentPadding,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = ButtonDefaults.MinHeight)
                                .testTag("save_pair_confirm_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.action_save),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RenamePairBottomSheet(
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val modalState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current
    var nameText by remember(initialName) { mutableStateOf(initialName) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = modalState,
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
                Text(
                    text = stringResource(R.string.rename_pair_sheet_title),
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                OutlinedTextField(
                    value = nameText,
                    onValueChange = { if (it.length <= 48) nameText = it },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    label = {
                        Text(
                            text = stringResource(R.string.label_pair_name),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rename_pair_name_input"),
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
                            .testTag("rename_pair_cancel_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.action_cancel),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }

                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                            onConfirm(nameText.trim())
                        },
                        enabled = nameText.isNotBlank(),
                        shapes = ButtonDefaults.shapes(),
                        contentPadding = ButtonDefaults.SmallContentPadding,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = ButtonDefaults.MinHeight)
                            .testTag("rename_pair_confirm_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.action_save),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}
