package com.snake.mobilespoofing.ui.social

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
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
 *
 * The list supports a live search field and per-row pin / mute (long-press menu). Pinned rows sort
 * first and show a 置顶 mark; muted rows show 免打扰 instead of an unread badge. Both preferences
 * live in [SocialPrefs] (SharedPreferences), not on the server.
 */
@Composable
fun ChatListScreen(
    uiState: MainUiState,
    onRefresh: () -> Unit,
    onOpenConversation: (ConversationDto) -> Unit,
    onOpenContacts: () -> Unit,
    onOpenNewChat: () -> Unit,
    onOpenNewGroup: () -> Unit,
    onOpenAddFriend: () -> Unit,
    onOpenLogin: () -> Unit,
    onQueryChange: (String) -> Unit,
    onTogglePin: (Long) -> Unit,
    onToggleMute: (Long) -> Unit,
    onClearActionMessage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.appColors
    val social = uiState.social
    val userId = uiState.account.user?.id
    var addMenuOpen by remember { mutableStateOf(false) }

    LaunchedEffect(userId) {
        if (userId == null) return@LaunchedEffect
        onRefresh()
        while (true) {
            delay(15_000)
            onRefresh()
        }
    }

    val display = remember(social.conversations, social.conversationQuery, social.pinnedConversationIds) {
        sortConversationsPinnedFirst(
            filterConversations(social.conversations, social.conversationQuery),
            social.pinnedConversationIds,
        )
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
            TextButton(onClick = onOpenContacts) {
                Text("通讯录", style = MaterialTheme.typography.labelLarge)
            }
            Box {
                TextButton(onClick = { addMenuOpen = true }) {
                    Text("＋", style = MaterialTheme.typography.titleLarge)
                }
                DropdownMenu(expanded = addMenuOpen, onDismissRequest = { addMenuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("发起聊天") },
                        onClick = { addMenuOpen = false; onOpenNewChat() },
                    )
                    DropdownMenuItem(
                        text = { Text("发起群聊") },
                        onClick = { addMenuOpen = false; onOpenNewGroup() },
                    )
                    DropdownMenuItem(
                        text = { Text("添加朋友") },
                        onClick = { addMenuOpen = false; onOpenAddFriend() },
                    )
                }
            }
        }
        if (userId == null) {
            NotLoggedInPrompt(onOpenLogin = onOpenLogin)
            return@Column
        }

        social.actionMessage?.let { message ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.xl, vertical = AppSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(message, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = colors.ink)
                TextButton(onClick = onClearActionMessage) {
                    Text(stringResource(R.string.social_action_dismiss), style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        OutlinedTextField(
            value = social.conversationQuery,
            onValueChange = onQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.xl, vertical = AppSpacing.xs),
            singleLine = true,
            label = { Text(stringResource(R.string.social_list_search_hint)) },
            shape = RoundedCornerShape(AppRadius.control),
        )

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
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stringResource(R.string.social_conversations_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                        )
                        TextButton(onClick = onOpenContacts) { Text("去通讯录发起聊天") }
                    }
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
                if (display.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = stringResource(R.string.social_chat_search_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = AppSpacing.xl, vertical = AppSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    ) {
                        items(display, key = { it.id }) { conversation ->
                            ConversationRow(
                                conversation = conversation,
                                isPinned = conversation.id in social.pinnedConversationIds,
                                isMuted = conversation.id in social.mutedConversationIds,
                                onClick = { onOpenConversation(conversation) },
                                onTogglePin = { onTogglePin(conversation.id) },
                                onToggleMute = { onToggleMute(conversation.id) },
                            )
                        }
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationRow(
    conversation: ConversationDto,
    isPinned: Boolean,
    isMuted: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleMute: () -> Unit,
) {
    val colors = MaterialTheme.appColors
    var menuOpen by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = { menuOpen = true },
            ),
        shape = RoundedCornerShape(12.dp),
        color = colors.surface,
        border = null,
    ) {
        Box {
            Row(
                modifier = Modifier.fillMaxWidth().padding(AppSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SocialAvatar(name = conversation.name, url = conversation.avatarUrl, size = 48.dp)
                Spacer(Modifier.width(AppSpacing.md))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isPinned) {
                            Text(
                                text = stringResource(R.string.social_pinned),
                                modifier = Modifier.padding(end = AppSpacing.xs),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.accentCyan,
                            )
                        }
                        Text(
                            text = conversation.name.ifBlank { stringResource(R.string.social_untitled) },
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = if (conversation.lastKind == "image") {
                            "[图片]"
                        } else {
                            conversation.lastContent ?: stringResource(R.string.social_no_message_yet)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (isMuted) {
                    Text(
                        text = stringResource(R.string.social_muted),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.muted,
                    )
                } else if (conversation.unread > 0) {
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
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = {
                        Text(stringResource(if (isPinned) R.string.social_unpin else R.string.social_pin))
                    },
                    onClick = {
                        menuOpen = false
                        onTogglePin()
                    },
                )
                DropdownMenuItem(
                    text = {
                        Text(stringResource(if (isMuted) R.string.social_unmute else R.string.social_mute))
                    },
                    onClick = {
                        menuOpen = false
                        onToggleMute()
                    },
                )
            }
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
