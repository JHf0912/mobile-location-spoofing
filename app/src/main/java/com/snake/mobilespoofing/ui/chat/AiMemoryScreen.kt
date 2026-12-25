package com.snake.mobilespoofing.ui.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.ai.AiMemoryPolicy
import com.snake.mobilespoofing.ui.components.ScreenTopBar
import com.snake.mobilespoofing.ui.theme.AppRadius
import com.snake.mobilespoofing.ui.theme.AppSpacing
import com.snake.mobilespoofing.ui.theme.appColors

/**
 * Full-screen editor for the assistant's local long-term memory.
 *
 * Everything shown here reads from and writes to [AiMemoryStore] (SharedPreferences) through the
 * view-model; there is deliberately no server API involved.
 */
@Composable
fun AiMemoryScreen(
    memories: List<String>,
    onBack: () -> Unit,
    onAdd: (String) -> Unit,
    onUpdate: (Int, String) -> Unit,
    onDelete: (Int) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.appColors
    var editor by remember { mutableStateOf<MemoryEditor?>(null) }
    var pendingClear by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        topBar = {
            ScreenTopBar(
                title = stringResource(R.string.memory_page_title),
                onBack = onBack,
                actions = {
                    TextButton(onClick = { editor = MemoryEditor(index = null, initial = "") }) {
                        Text(
                            text = stringResource(R.string.memory_add),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.primary,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Text(
                text = stringResource(R.string.memory_page_subtitle),
                modifier = Modifier.padding(
                    start = AppSpacing.xl,
                    end = AppSpacing.xl,
                    top = AppSpacing.md,
                    bottom = AppSpacing.xs,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
            if (memories.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.xl),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(AppRadius.control),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.hairline),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xl),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        ) {
                            Text(
                                text = stringResource(R.string.memory_empty),
                                modifier = Modifier.fillMaxWidth(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.ink,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = stringResource(R.string.memory_empty_hint),
                                modifier = Modifier.fillMaxWidth(),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.muted,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.memory_count, memories.size),
                    modifier = Modifier.padding(horizontal = AppSpacing.xl, vertical = AppSpacing.xs),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted,
                )
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(
                        start = AppSpacing.xl,
                        end = AppSpacing.xl,
                        bottom = AppSpacing.md,
                    ),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                    itemsIndexed(memories) { index, memory ->
                        MemoryRow(
                            memory = memory,
                            onClick = { editor = MemoryEditor(index = index, initial = memory) },
                            onDelete = { onDelete(index) },
                        )
                    }
                }
                TextButton(
                    onClick = { pendingClear = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.xl, vertical = AppSpacing.md),
                ) {
                    Text(
                        text = stringResource(R.string.memory_clear),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.danger,
                    )
                }
            }
        }
    }

    editor?.let { editing ->
        AiMemoryEditDialog(
            initialText = editing.initial,
            titleRes = if (editing.index == null) R.string.memory_add_title else R.string.memory_edit_title,
            onDismiss = { editor = null },
            onSave = { text ->
                if (editing.index == null) onAdd(text) else onUpdate(editing.index, text)
                editor = null
            },
        )
    }

    if (pendingClear) {
        AlertDialog(
            onDismissRequest = { pendingClear = false },
            title = { Text(stringResource(R.string.memory_clear_title)) },
            text = { Text(stringResource(R.string.memory_clear_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClear()
                        pendingClear = false
                    },
                ) {
                    Text(stringResource(R.string.memory_clear_confirm), color = colors.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingClear = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun MemoryRow(
    memory: String,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MaterialTheme.appColors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppRadius.control),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.hairline),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .padding(start = AppSpacing.lg, end = AppSpacing.xs, top = AppSpacing.sm, bottom = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = memory,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.ink,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = stringResource(R.string.memory_delete),
                    tint = colors.muted,
                )
            }
        }
    }
}

@Composable
private fun AiMemoryEditDialog(
    initialText: String,
    titleRes: Int,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    val colors = MaterialTheme.appColors
    var text by remember { mutableStateOf(initialText) }
    var showError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(titleRes)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(AiMemoryPolicy.MAX_ENTRY_LENGTH) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.memory_input_hint)) },
                    shape = RoundedCornerShape(AppRadius.control),
                )
                if (showError) {
                    Text(
                        text = stringResource(R.string.memory_input_required),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.danger,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (text.isBlank()) {
                        showError = true
                    } else {
                        onSave(text)
                    }
                },
            ) {
                Text(stringResource(R.string.memory_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

/** A transient editor handle: [index] is null for a new memory. */
private class MemoryEditor(val index: Int?, val initial: String)
