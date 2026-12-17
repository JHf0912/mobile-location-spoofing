package com.snake.mobilespoofing.ui.social

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.social.ConversationDto
import com.snake.mobilespoofing.ui.MainUiState
import com.snake.mobilespoofing.ui.theme.AppRadius
import com.snake.mobilespoofing.ui.theme.AppSpacing
import com.snake.mobilespoofing.ui.theme.appColors
import kotlinx.coroutines.delay

/**
 * 「聊天」tab: the live conversation list.
 *
 * Loads `listConversations(token)` on enter and then polls every 15 s for as long as the tab is
 * shown. Not logged in -> a 去登录 prompt. Tap a conversation -> [ChatRoomScreen].
 */
@Composable
fun ChatListScreen(
    uiState: MainUiState,
    onRefresh: () -> Unit,
    onOpenConversation: (ConversationDto) -> Unit,
    onOpenFriends: () -> Unit,
    onOpenLogin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.appColors
    val social = uiState.social
    val userId = uiState.account.user?.id

    LaunchedEffect(userId) {
        if (userId == null) return@LaunchedEffect
        onRefresh()
        while (true) {
            delay(15_000)
            onRefresh()
        }
    }

    Column(modifier.fillMaxSize().background(colors.background)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = AppSpacing.xl, end = AppSpacing.sm, top = AppSpacing.sm, bottom = AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.social_title),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                color = colors.ink,
            )
            TextButton(onClick = onOpenFriends) {
                Text(stringResource(R.string.social_friends), style = MaterialTheme.typography.labelMedium)
            }
            TextButton(onClick = onOpenFriends) {
                Text(stringResource(R.string.social_new_chat), style = MaterialTheme.typography.labelMedium)
            }
            TextButton(onClick = onOpenFriends) {
                Text(stringResource(R.string.social_new_group), style = MaterialTheme.typography.labelMedium)
            }
        }
        if (userId == null) {
            NotLoggedInPrompt(onOpenLogin = onOpenLogin)
            return@Column
        }
        when {
            social.conversationsLoading && social.conversations.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = colors.accentCyan)
                }
            }
            social.conversationsError != null && social.conversations.isEmpty() -> {
                ErrorWithRetry(message = social.conversationsError, onRetry = onRefresh)
            }
            social.conversations.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.social_conversations_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.muted,
                    )
                }
            }
            else -> {
                if (social.conversationsError != null) {
                    Text(
                        text = stringResource(R.string.social_conversations_error, social.conversationsError),
                        modifier = Modifier.padding(horizontal = AppSpacing.xl, vertical = AppSpacing.xs),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.danger,
                    )
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = AppSpacing.xl, vertical = AppSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                    items(social.conversations, key = { it.id }) { conversation ->
                        ConversationRow(conversation = conversation, onClick = { onOpenConversation(conversation) })
                    }
                }
            }
        }
    }
}

@Composable
private fun NotLoggedInPrompt(onOpenLogin: () -> Unit) {
    val colors = MaterialTheme.appColors
    Column(
        modifier = Modifier.fillMaxSize().padding(AppSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md, Alignment.CenterVertically),
    ) {
        Text(
            text = stringResource(R.string.social_login_prompt),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
        )
        Button(
            onClick = onOpenLogin,
            shape = RoundedCornerShape(AppRadius.control),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.primary,
                contentColor = colors.onPrimary,
            ),
        ) {
            Text(stringResource(R.string.social_go_login), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun ConversationRow(conversation: ConversationDto, onClick: () -> Unit) {
    val colors = MaterialTheme.appColors
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(AppRadius.card),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.hairline),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(AppSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(40.dp).background(colors.cyanSoft, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = conversation.name.trim().take(1).uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.ink,
                )
            }
            Spacer(Modifier.width(AppSpacing.md))
            Column(Modifier.weight(1f)) {
                Text(
                    text = conversation.name.ifBlank { stringResource(R.string.social_untitled) },
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = conversation.lastContent ?: stringResource(R.string.social_no_message_yet),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (conversation.unread > 0) {
                Spacer(Modifier.width(AppSpacing.sm))
                Surface(shape = CircleShape, color = colors.danger) {
                    Text(
                        text = unreadBadge(conversation.unread),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onPrimary,
                    )
                }
            }
            Spacer(Modifier.width(AppSpacing.sm))
            Text(
                text = formatSocialTime(conversation.lastAt ?: 0L),
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
            )
        }
    }
}

@Composable
internal fun ErrorWithRetry(message: String, onRetry: () -> Unit) {
    val colors = MaterialTheme.appColors
    Column(
        modifier = Modifier.fillMaxSize().padding(AppSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = message, style = MaterialTheme.typography.bodyMedium, color = colors.danger)
        TextButton(onClick = onRetry) {
            Text(stringResource(R.string.social_retry), style = MaterialTheme.typography.labelLarge)
        }
    }
}
