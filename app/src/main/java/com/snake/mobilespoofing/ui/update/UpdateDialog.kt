package com.snake.mobilespoofing.ui.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.ui.UpdateUiState
import com.snake.mobilespoofing.ui.theme.AppSpacing
import com.snake.mobilespoofing.ui.theme.appColors
import com.snake.mobilespoofing.update.UpdateDecision

/**
 * 版本更新提醒 dialog.
 *
 * Mandatory: a single 「立即更新」 button and no way to dismiss (back/outside taps do nothing).
 * Optional: 「立即更新」 + 「稍后」.
 */
@Composable
fun UpdateDialog(
    state: UpdateUiState,
    currentVersionName: String,
    onDownload: () -> Unit,
    onDismiss: () -> Unit,
) {
    val info = state.info ?: return
    val colors = MaterialTheme.appColors
    val mandatory = state.decision == UpdateDecision.MANDATORY

    AlertDialog(
        onDismissRequest = if (mandatory) ({}) else onDismiss,
        title = { Text(stringResource(R.string.update_dialog_title, info.versionName)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                Text(
                    text = stringResource(R.string.update_dialog_current, currentVersionName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.ink,
                )
                if (info.notes.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.update_dialog_notes_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.muted,
                    )
                    Text(
                        text = info.notes,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.ink,
                    )
                }
                if (mandatory) {
                    Text(
                        text = stringResource(R.string.update_dialog_mandatory_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.danger,
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onDownload) {
                Text(stringResource(R.string.update_dialog_now))
            }
        },
        dismissButton = if (mandatory) {
            null
        } else {
            {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.update_dialog_later))
                }
            }
        },
    )
}
