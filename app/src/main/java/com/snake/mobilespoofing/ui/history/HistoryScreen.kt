package com.snake.mobilespoofing.ui.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.snake.mobilespoofing.core.data.RunRecordEntity
import com.snake.mobilespoofing.ui.MainUiState
import com.snake.mobilespoofing.ui.RunOutcomes
import com.snake.mobilespoofing.ui.SimulationMode
import com.snake.mobilespoofing.ui.components.ScreenTopBar
import com.snake.mobilespoofing.ui.theme.AppRadius
import com.snake.mobilespoofing.ui.theme.AppSpacing
import com.snake.mobilespoofing.ui.theme.appColors

/**
 * 历史记录 — one card per finished mock session, newest first (the DAO orders by started_at DESC).
 *
 * Tapping a card opens its detail; the row's delete icon asks first. "清空" clears every record
 * behind a confirmation dialog.
 */
@Composable
fun HistoryScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onDelete: (Long) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier,
    onMessageShown: () -> Unit = {},
) {
    val colors = MaterialTheme.appColors
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingDelete by remember { mutableStateOf<RunRecordEntity?>(null) }
    var pendingClear by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<RunRecordEntity?>(null) }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbarHostState.showSnackbar(it)
            onMessageShown()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        topBar = {
            ScreenTopBar(
                title = stringResource(R.string.history_title),
                onBack = onBack,
                actions = {
                    TextButton(
                        onClick = { pendingClear = true },
                        enabled = state.runRecords.isNotEmpty(),
                    ) {
                        Text(
                            text = stringResource(R.string.history_clear),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (state.runRecords.isEmpty()) colors.muted else colors.danger,
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = AppSpacing.xl,
                end = AppSpacing.xl,
                top = AppSpacing.xl,
                bottom = AppSpacing.huge,
            ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            if (state.runRecords.isEmpty()) {
                item(key = "history-empty") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(AppRadius.control),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.hairline),
                    ) {
                        Text(
                            text = stringResource(R.string.history_empty),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xl),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                item(key = "history-count") {
                    Text(
                        text = stringResource(R.string.history_count, state.runRecords.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.muted,
                    )
                }
                items(state.runRecords, key = { it.id }) { record ->
                    HistoryCard(
                        record = record,
                        onClick = { detail = record },
                        onDelete = { pendingDelete = record },
                    )
                }
            }
        }
    }

    detail?.let { record ->
        RunRecordDetailDialog(record = record, onDismiss = { detail = null })
    }

    pendingDelete?.let { record ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.history_delete_title)) },
            text = { Text(stringResource(R.string.history_delete_message, record.scenarioName)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDelete(record.id)
                        pendingDelete = null
                    },
                ) {
                    Text(stringResource(R.string.action_delete), color = colors.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (pendingClear) {
        AlertDialog(
            onDismissRequest = { pendingClear = false },
            title = { Text(stringResource(R.string.history_clear_title)) },
            text = { Text(stringResource(R.string.history_clear_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearAll()
                        pendingClear = false
                    },
                ) {
                    Text(stringResource(R.string.history_clear_confirm), color = colors.danger)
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
private fun HistoryCard(
    record: RunRecordEntity,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MaterialTheme.appColors
    val title = record.scenarioName.ifBlank { stringResource(R.string.run_record_manual_scenario) }
    val isRoute = record.mode == SimulationMode.ROUTE.name

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(AppRadius.control),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.hairline),
    ) {
        Row(
            modifier = Modifier.padding(
                start = AppSpacing.lg,
                end = AppSpacing.xs,
                top = AppSpacing.md,
                bottom = AppSpacing.md,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(
                        R.string.history_card_meta,
                        formatRunTime(record.startedAt),
                        formatRunDuration(record.durationMs),
                        stringResource(if (isRoute) R.string.mode_route else R.string.mode_static),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            }
            OutcomePill(record.outcome)
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = stringResource(R.string.history_delete_title),
                    tint = colors.muted,
                )
            }
        }
    }
}

@Composable
private fun OutcomePill(outcome: String) {
    val colors = MaterialTheme.appColors
    val (container, content) = when (outcome) {
        RunOutcomes.ERROR -> colors.dangerSoft to colors.danger
        RunOutcomes.COMPLETED -> colors.accentMint to colors.onAccentMint
        else -> colors.surfaceMuted to colors.ink
    }
    Surface(
        shape = RoundedCornerShape(AppRadius.chip),
        color = container,
    ) {
        Text(
            text = outcomeLabel(outcome),
            modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            color = content,
        )
    }
}

@Composable
private fun outcomeLabel(outcome: String): String = stringResource(
    when (outcome) {
        RunOutcomes.ERROR -> R.string.history_outcome_error
        RunOutcomes.COMPLETED -> R.string.history_outcome_completed
        else -> R.string.history_outcome_stopped
    },
)

@Composable
private fun RunRecordDetailDialog(
    record: RunRecordEntity,
    onDismiss: () -> Unit,
) {
    val title = record.scenarioName.ifBlank { stringResource(R.string.run_record_manual_scenario) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.history_detail_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                Text(text = title, style = MaterialTheme.typography.titleSmall)
                DetailRow(stringResource(R.string.history_detail_mode), modeLabel(record.mode))
                DetailRow(stringResource(R.string.history_detail_outcome), outcomeLabel(record.outcome))
                DetailRow(
                    stringResource(R.string.history_detail_started),
                    formatRunTime(record.startedAt),
                )
                DetailRow(
                    stringResource(R.string.history_detail_ended),
                    formatRunTime(record.endedAt),
                )
                DetailRow(
                    stringResource(R.string.history_detail_duration),
                    formatRunDuration(record.durationMs),
                )
                if (record.note.isNotBlank()) {
                    DetailRow(stringResource(R.string.history_detail_note), record.note)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        },
    )
}

@Composable
private fun modeLabel(mode: String): String = stringResource(
    if (mode == SimulationMode.ROUTE.name) R.string.mode_route else R.string.mode_static,
)

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
