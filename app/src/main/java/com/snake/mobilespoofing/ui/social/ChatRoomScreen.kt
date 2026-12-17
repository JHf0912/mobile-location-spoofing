package com.snake.mobilespoofing.ui.social

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.social.MessageDto
import com.snake.mobilespoofing.ui.MainUiState
import com.snake.mobilespoofing.ui.MainViewModel
import com.snake.mobilespoofing.ui.components.ScreenTopBar
import com.snake.mobilespoofing.ui.theme.AppRadius
import com.snake.mobilespoofing.ui.theme.AppSpacing
import com.snake.mobilespoofing.ui.theme.appColors
import kotlinx.coroutines.delay

/**
 * One social chat room.
 *
 * On enter: `listMessages(token, cid, after = 0, limit = 200)`. While this screen (and its
 * composer) is composed a 5 s poll fetches `after = lastId, limit = 50`; new messages are appended
 * deduplicated by id. A bubble is right-aligned when `senderId == AuthUser.id`. In a group the
 * top bar also offers 添加成员 (POST members; a server-side 403/… error is shown as text).
 */
@Composable
fun ChatRoomScreen(
    uiState: MainUiState,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onPoll: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onAddMember: (String) -> Unit,
    onClearActionMessage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.appColors
    val social = uiState.social
    val currentUserId = uiState.account.user?.id
    var showAddMember by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(social.activeConversationId) {
        if (social.activeConversationId == null) return@LaunchedEffect
        while (true) {
            delay(5_000)
            onPoll()
        }
    }

    Column(modifier.fillMaxSize().background(colors.background)) {
        ScreenTopBar(
            title = social.activeConversationName.ifBlank { stringResource(R.string.social_room_title_fallback) },
            onBack = onBack,
            actions = {
                if (social.isGroup) {
                    TextButton(onClick = { showAddMember = true }) {
                        Text(stringResource(R.string.social_room_add_member), style = MaterialTheme.typography.labelMedium)
                    }
                }
            },
        )

        social.actionMessage?.let { message ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.xl, vertical = AppSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = message,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.ink,
                )
                TextButton(onClick = onClearActionMessage) {
                    Text(stringResource(R.string.social_action_dismiss), style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                social.messagesLoading && social.messages.isEmpty() -> CenteredLoading(
                    text = stringResource(R.string.social_room_loading),
                )
                social.messagesError != null && social.messages.isEmpty() -> ErrorWithRetry(
                    message = stringResource(R.string.social_room_load_failed, social.messagesError),
                    onRetry = onRetry,
                )
                social.messages.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.social_room_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.muted,
                    )
                }
                else -> MessageList(
                    messages = social.messages,
                    currentUserId = currentUserId,
                )
            }
        }

        if (social.messagesError != null && social.messages.isNotEmpty()) {
            Text(
                text = stringResource(R.string.social_room_load_failed, social.messagesError),
                modifier = Modifier.padding(horizontal = AppSpacing.xl, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall,
                color = colors.danger,
            )
        }

        HorizontalDivider(color = colors.hairline)
        Row(
            modifier = Modifier.fillMaxWidth().padding(
                start = AppSpacing.md,
                end = AppSpacing.sm,
                top = AppSpacing.xs,
                bottom = AppSpacing.xs,
            ),
            verticalAlignment = Alignment.Bottom,
        ) {
            OutlinedTextField(
                value = social.input,
                onValueChange = { onInputChange(it.take(MainViewModel.SOCIAL_MAX_INPUT)) },
                modifier = Modifier.weight(1f),
                placeholder = { Text(stringResource(R.string.social_room_input_placeholder)) },
                maxLines = 4,
                shape = RoundedCornerShape(AppRadius.control),
                supportingText = {
                    Text("${social.input.length}/${MainViewModel.SOCIAL_MAX_INPUT}")
                },
            )
            IconButton(
                onClick = onSend,
                enabled = social.input.isNotBlank() && !social.sending,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = stringResource(R.string.social_room_send),
                    tint = if (social.input.isNotBlank() && !social.sending) colors.primary else colors.muted,
                )
            }
        }
    }

    if (showAddMember) {
        AddMemberDialog(
            onDismiss = { showAddMember = false },
            onConfirm = { nickname ->
                showAddMember = false
                onAddMember(nickname)
            },
        )
    }
}

@Composable
private fun CenteredLoading(text: String) {
    val colors = MaterialTheme.appColors
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(color = colors.accentCyan)
        Text(text = text, style = MaterialTheme.typography.bodySmall, color = colors.muted)
    }
}

@Composable
private fun MessageList(messages: List<MessageDto>, currentUserId: Long?) {
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = AppSpacing.xl, vertical = AppSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        items(messages, key = { it.id }) { message ->
            MessageRow(message = message, isMine = message.senderId == currentUserId)
        }
    }
}

@Composable
private fun MessageRow(message: MessageDto, isMine: Boolean) {
    val colors = MaterialTheme.appColors
    if (message.kind == "system") {
        Text(
            text = message.content,
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.labelSmall,
            color = colors.muted,
            textAlign = TextAlign.Center,
        )
        return
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
    ) {
        Text(
            text = listOf(message.senderNickname, formatSocialTime(message.createdAt))
                .filter { it.isNotBlank() }
                .joinToString(" · "),
            style = MaterialTheme.typography.labelSmall,
            color = colors.muted,
        )
        Surface(
            modifier = Modifier.widthIn(max = 300.dp),
            shape = RoundedCornerShape(18.dp),
            color = if (isMine) colors.primary else colors.surface,
            border = if (isMine) null else BorderStroke(1.dp, colors.hairline),
        ) {
            Text(
                text = message.content,
                modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                style = MaterialTheme.typography.bodyMedium,
                color = if (isMine) colors.onPrimary else colors.ink,
            )
        }
    }
}

@Composable
private fun AddMemberDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var nickname by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.social_room_add_member)) },
        text = {
            OutlinedTextField(
                value = nickname,
                onValueChange = { nickname = it },
                singleLine = true,
                label = { Text(stringResource(R.string.social_room_member_hint)) },
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (nickname.isNotBlank()) onConfirm(nickname.trim()) },
                enabled = nickname.isNotBlank(),
            ) {
                Text(stringResource(R.string.social_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.social_cancel)) }
        },
    )
}
