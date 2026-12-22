package com.snake.mobilespoofing.ui.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.ui.UpdateUiState
import com.snake.mobilespoofing.ui.formatMegabytes
import com.snake.mobilespoofing.ui.theme.AppSpacing
import com.snake.mobilespoofing.ui.theme.appColors
import com.snake.mobilespoofing.update.UpdateDecision
import com.snake.mobilespoofing.update.UpdateDownloadPhase

/**
 * 版本更新提醒 dialog.
 *
 * Mandatory: a single 「立即更新」 button and no way to dismiss (back/outside taps do nothing).
 * Optional: 「立即更新」 + 「稍后」.
 *
 * The update is now downloaded in-app: while downloading the button is disabled and a progress
 * bar / percentage is shown; once the APK is fetched the dialog explains that install is starting;
 * any download or permission error is surfaced in red.
 */
@Composable
fun UpdateDialog(
    state: UpdateUiState,
    currentVersionName: String,
    onDownload: () -> Unit,
    onDismiss: () -> Unit,
    onCancelDownload: () -> Unit,
) {
    val info = state.info ?: return
    val colors = MaterialTheme.appColors
    val mandatory = state.decision == UpdateDecision.MANDATORY
    val download = state.download
    val downloading = download.phase == UpdateDownloadPhase.DOWNLOADING

    AlertDialog(
        // While downloading the dialog must not be dismissed (a stray back tap would leave the
        // download running and auto-install later); the user cancels explicitly instead.
        onDismissRequest = if (mandatory || downloading) ({}) else onDismiss,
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
                if (downloading) {
                    if (download.percent != null) {
                        LinearProgressIndicator(
                            progress = { download.percent / 100f },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = stringResource(R.string.update_dialog_download_progress, download.percent),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.ink,
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            text = stringResource(R.string.update_dialog_downloading),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.ink,
                        )
                    }
                    if (download.totalBytes > 0L) {
                        Text(
                            text = stringResource(
                                R.string.update_dialog_download_bytes,
                                formatMegabytes(download.downloadedBytes),
                                formatMegabytes(download.totalBytes),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted,
                        )
                    }
                }
                if (download.phase == UpdateDownloadPhase.DOWNLOADED) {
                    Text(
                        text = stringResource(R.string.update_dialog_downloaded_ready),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.ink,
                    )
                }
                if (download.error != null) {
                    Text(
                        text = download.error,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.danger,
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
            Button(onClick = onDownload, enabled = !downloading) {
                Text(
                    stringResource(
                        if (downloading) R.string.update_dialog_downloading else R.string.update_dialog_now,
                    ),
                )
            }
        },
        dismissButton = if (mandatory) {
            null
        } else if (downloading) {
            {
                TextButton(onClick = onCancelDownload) {
                    Text(stringResource(R.string.update_dialog_cancel_download))
                }
            }
        } else {
            {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.update_dialog_later))
                }
            }
        },
    )
}
