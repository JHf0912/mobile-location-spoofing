package com.snake.mobilespoofing.ui.feedback

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.ui.components.ScreenTopBar
import com.snake.mobilespoofing.ui.theme.AppRadius
import com.snake.mobilespoofing.ui.theme.AppSpacing
import com.snake.mobilespoofing.ui.theme.appColors

/** 用户体验反馈: signed-in users describe a bug and the message is stored on the server. */
@Composable
fun FeedbackScreen(
    state: FeedbackUiState,
    onTextChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClearMessage: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.appColors
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
    ) {
        ScreenTopBar(title = stringResource(R.string.feedback_title), onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(AppSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            Text(
                text = stringResource(R.string.feedback_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.ink,
            )
            Text(
                text = stringResource(R.string.feedback_privacy_note),
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
            OutlinedTextField(
                value = state.text,
                onValueChange = onTextChange,
                modifier = Modifier.fillMaxWidth(),
                minLines = 7,
                maxLines = 12,
                placeholder = { Text(stringResource(R.string.feedback_placeholder)) },
                shape = RoundedCornerShape(AppRadius.control),
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "${state.text.length}/2000",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted,
                )
            }
            state.error?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = colors.danger)
            }
            Button(
                onClick = onSubmit,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.submitting && state.text.isNotBlank(),
                shape = RoundedCornerShape(AppRadius.control),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                ),
            ) {
                if (state.submitting) {
                    CircularProgressIndicator(strokeWidth = 2.dp, color = colors.accentCyan)
                } else {
                    Text(stringResource(R.string.feedback_submit))
                }
            }
        }
    }

    if (state.message != null) {
        AlertDialog(
            onDismissRequest = onClearMessage,
            title = { Text(stringResource(R.string.feedback_submitted_title)) },
            text = { Text(state.message) },
            confirmButton = {
                TextButton(onClick = onClearMessage) {
                    Text(stringResource(R.string.account_close))
                }
            },
        )
    }
}
