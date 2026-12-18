package com.snake.mobilespoofing.ui.social

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.ui.MainUiState
import com.snake.mobilespoofing.ui.components.ScreenTopBar
import com.snake.mobilespoofing.ui.theme.AppRadius
import com.snake.mobilespoofing.ui.theme.AppSpacing
import com.snake.mobilespoofing.ui.theme.appColors

/**
 * 好友 / 新聊天 / 新建群.
 *
 * One screen: search users (`searchUsers`) → 加好友 (`sendFriendRequest`); pending friend
 * requests with 接受 (`acceptFriendRequest`); the friend list → tap to `createDm` and open the
 * room; and a 新建群 form (name + pick friend nicknames → `createGroup` → open the room).
 */
@Composable
fun FriendsScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onReload: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onSendFriendRequest: (String) -> Unit,
    onAcceptRequest: (Long) -> Unit,
    onOpenFriend: (String) -> Unit,
    onCreateGroup: (name: String, members: List<String>) -> Unit,
    onClearActionMessage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.appColors
    val social = uiState.social
    var groupName by remember { mutableStateOf("") }
    var selectedMembers by remember { mutableStateOf(setOf<String>()) }

    LaunchedEffect(Unit) { onReload() }

    Column(modifier.fillMaxSize()) {
        ScreenTopBar(title = stringResource(R.string.social_friends_title), onBack = onBack)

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

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = AppSpacing.xl, vertical = AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            item(key = "search") {
                Text(stringResource(R.string.social_search_title), style = MaterialTheme.typography.titleSmall, color = colors.ink)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = social.userQuery,
                        onValueChange = onQueryChange,
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = { Text(stringResource(R.string.social_search_hint)) },
                        shape = RoundedCornerShape(AppRadius.control),
                    )
                    Spacer(Modifier.width(AppSpacing.sm))
                    Button(onClick = onSearch, enabled = !social.searching) {
                        Text(stringResource(R.string.social_search))
                    }
                }
                if (social.searching) {
                    CircularProgressIndicator(modifier = Modifier.padding(AppSpacing.sm), strokeWidth = 2.dp)
                }
                social.searchError?.let { error ->
                    Text(stringResource(R.string.social_search_failed, error), color = colors.danger, style = MaterialTheme.typography.bodySmall)
                }
                if (social.userResults.isEmpty() && social.userQuery.isNotBlank() && !social.searching && social.searchError == null) {
                    Text(stringResource(R.string.social_search_no_result), color = colors.muted, style = MaterialTheme.typography.bodySmall)
                }
            }

            items(social.userResults, key = { "user-${it.id}" }) { user ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AppRadius.control),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.hairline),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.md, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Nickname on top, public ID below. Weighted column + ellipsis keeps the
                        // two trailing action buttons on-screen even for long names.
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = user.nickname,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (user.userCode.isNotBlank()) {
                                    stringResource(R.string.account_user_code, user.userCode)
                                } else {
                                    stringResource(R.string.account_user_numeric_id, user.id)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        TextButton(onClick = { onSendFriendRequest(user.nickname) }) {
                            Text(stringResource(R.string.social_add_friend))
                        }
                        TextButton(onClick = { onOpenFriend(user.nickname) }) {
                            Text(stringResource(R.string.social_friend_chat))
                        }
                    }
                }
            }

            if (social.friendRequests.isNotEmpty()) {
                item(key = "requests-title") {
                    Text(stringResource(R.string.social_requests_title), style = MaterialTheme.typography.titleSmall, color = colors.ink)
                }
                items(social.friendRequests, key = { "request-${it.id}" }) { request ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(request.fromNickname, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = colors.ink)
                        TextButton(onClick = { onAcceptRequest(request.id) }) {
                            Text(stringResource(R.string.social_request_accept))
                        }
                    }
                }
            }

            item(key = "friends-title") {
                Text(stringResource(R.string.social_friends_list_title), style = MaterialTheme.typography.titleSmall, color = colors.ink)
                if (social.friendsLoading) {
                    CircularProgressIndicator(modifier = Modifier.padding(AppSpacing.xs), strokeWidth = 2.dp)
                }
                social.friendsError?.let { error ->
                    Text(error, color = colors.danger, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (social.friends.isEmpty() && !social.friendsLoading) {
                item(key = "friends-empty") {
                    Text(stringResource(R.string.social_friends_empty), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                }
            }
            items(social.friends, key = { "friend-${it.id}" }) { friend ->
                Surface(
                    modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpenFriend(friend.nickname) },
                    shape = RoundedCornerShape(AppRadius.control),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.hairline),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(friend.nickname, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = colors.ink)
                        Text(stringResource(R.string.social_friend_chat), style = MaterialTheme.typography.labelMedium, color = colors.muted)
                    }
                }
            }

            item(key = "group") {
                Text(stringResource(R.string.social_new_group_title), style = MaterialTheme.typography.titleSmall, color = colors.ink)
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { groupName = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.social_group_name)) },
                    shape = RoundedCornerShape(AppRadius.control),
                )
                Text(stringResource(R.string.social_group_members), style = MaterialTheme.typography.labelMedium, color = colors.muted)
                if (social.friends.isEmpty()) {
                    Text(stringResource(R.string.social_group_members_empty), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                }
                social.friends.forEach { friend ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable(role = Role.Checkbox) {
                            selectedMembers = if (friend.nickname in selectedMembers) {
                                selectedMembers - friend.nickname
                            } else {
                                selectedMembers + friend.nickname
                            }
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = friend.nickname in selectedMembers, onCheckedChange = { checked ->
                            selectedMembers = if (checked) selectedMembers + friend.nickname else selectedMembers - friend.nickname
                        })
                        Text(friend.nickname, style = MaterialTheme.typography.bodyMedium, color = colors.ink)
                    }
                }
                val canCreate = groupName.isNotBlank() && selectedMembers.isNotEmpty()
                Button(
                    onClick = {
                        if (canCreate) {
                            onCreateGroup(groupName.trim(), selectedMembers.toList())
                            groupName = ""
                            selectedMembers = emptySet()
                        }
                    },
                    enabled = canCreate,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary,
                    ),
                ) {
                    Text(stringResource(R.string.social_group_create))
                }
            }
        }
    }
}
