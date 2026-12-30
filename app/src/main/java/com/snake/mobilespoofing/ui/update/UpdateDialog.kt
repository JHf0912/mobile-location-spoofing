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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.res.stringResource
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.ui.UpdateUiState
import com.snake.mobilespoofing.ui.formatMegabytes
import com.snake.mobilespoofing.ui.theme.AppSpacing
import com.snake.mobilespoofing.ui.theme.appColors
import com.snake.mobilespoofing.update.UpdateDecision
import com.snake.mobilespoofing.update.UpdateDownloadPhase

/**
 * Matches bare http(s) URLs inside the release notes, stopping before CJK punctuation and the
 * usual closing brackets so "…见 https://example.com。" does not swallow the full stop.
 */
private val NOTES_URL_REGEX = Regex("""https?://[^\s，。；：、！？）】」』"'<>]+""")

/**
 * Turns release-note text into a string where every URL is a tappable link.
 *
 * The notes come from the server, so they are treated as data: only URL spans become
 * [LinkAnnotation.Url] (opened by the platform URI handler on tap); everything else stays plain
 * text. This is what makes "先卸载旧版，再到官网 https://… 下载" clickable in the update dialog.
 */
@Composable
private fun notesWithLinks(notes: String): AnnotatedString {
    val linkColor = MaterialTheme.colorScheme.primary
    return remember(notes, linkColor) {
        buildAnnotatedString {
            var cursor = 0
            for (match in NOTES_URL_REGEX.findAll(notes)) {
                if (match.range.first > cursor) {
                    append(notes.substring(cursor, match.range.first))
                }
                val url = match.value
                withLink(
                    LinkAnnotation.Url(
                        url = url,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                textDecoration = TextDecoration.Underline,
                            ),
                        ),
                    ),
                ) {
                    append(url)
                }
                cursor = match.range.last + 1
            }
            if (cursor < notes.length) append(notes.substring(cursor))
        }
    }
}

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
                        text = notesWithLinks(info.notes),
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
