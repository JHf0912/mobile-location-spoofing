package com.snake.mobilespoofing.ui.social

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.snake.mobilespoofing.social.FriendDto
import com.snake.mobilespoofing.ui.MainUiState
import com.snake.mobilespoofing.ui.components.ScreenTopBar
import com.snake.mobilespoofing.ui.theme.AppRadius
import com.snake.mobilespoofing.ui.theme.AppSpacing
import com.snake.mobilespoofing.ui.theme.appColors

/**
 * 通讯录：新的朋友入口 + 按首字母分组的好友列表 + 好友资料卡。
 * 从 WeChat / Signal 的通讯录结构学习：先看人，再进资料，再发消息。
 */
@Composable
fun ContactsScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onReload: () -> Unit,
    onAcceptRequest: (Long) -> Unit,
    onOpenFriend: (String) -> Unit,
    onOpenAddFriend: () -> Unit,
    onOpenRemark: (FriendDto) -> Unit,
    onCloseRemark: () -> Unit,
    onSaveRemark: (String) -> Unit,
    onClearActionMessage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.appColors
    val social = uiState.social
    var showRequests by rememberSaveable { mutableStateOf(false) }
    var selectedFriend by remember { mutableStateOf<FriendDto?>(null) }

    LaunchedEffect(Unit) { onReload() }

    if (showRequests) {
        NewFriendsPage(
            requests = social.friendRequests,
            onBack = { showRequests = false },
            onAccept = onAcceptRequest,
        )
        return
    }

    Column(modifier.fillMaxSize()) {
        ScreenTopBar(
            title = "通讯录",
            onBack = onBack,
            actions = {
                TextButton(onClick = onOpenAddFriend) { Text("添加朋友") }
            },
        )

        social.actionMessage?.let { message ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.xl, vertical = AppSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(message, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = colors.ink)
                TextButton(onClick = onClearActionMessage) { Text("知道了", style = MaterialTheme.typography.labelMedium) }
            }
        }

        val grouped = remember(social.friends) {
            social.friends
                .sortedWith(compareBy({ initialOf(it.displayName) == "#" }, { initialOf(it.displayName) }, { it.displayName.lowercase() }))
                .groupBy { initialOf(it.displayName) }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = AppSpacing.huge),
        ) {
            item(key = "new-friends") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button) { showRequests = true }
                        .padding(horizontal = AppSpacing.xl, vertical = AppSpacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .padding(0.dp),
                    ) { SocialAvatar(name = "新", url = null, size = 44.dp) }
                    Spacer(Modifier.width(AppSpacing.md))
                    Text("新的朋友", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = colors.ink)
                    if (social.friendRequests.isNotEmpty()) {
                        Surface(shape = CircleShape, color = colors.danger) {
                            Text(
                                text = social.friendRequests.size.toString(),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onPrimary,
                            )
                        }
                    }
                    Text("  ›", style = MaterialTheme.typography.titleMedium, color = colors.muted)
                }
            }

            if (social.friendsLoading && social.friends.isEmpty()) {
                item(key = "friends-loading") {
                    Box(Modifier.fillMaxWidth().padding(AppSpacing.xl), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(strokeWidth = 2.dp)
                    }
                }
            }
            social.friendsError?.let { error ->
                item(key = "friends-error") {
                    Text(
                        text = error,
                        modifier = Modifier.padding(horizontal = AppSpacing.xl, vertical = AppSpacing.sm),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.danger,
                    )
                }
            }
            if (social.friends.isEmpty() && !social.friendsLoading) {
                item(key = "friends-empty") {
                    Column(Modifier.fillMaxWidth().padding(AppSpacing.xl)) {
                        Text("通讯录还是空的", style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                        TextButton(onClick = onOpenAddFriend) { Text("去添加朋友") }
                    }
                }
            }
            grouped.forEach { (letter, list) ->
                item(key = "letter-$letter") {
                    Text(
                        text = letter,
                        modifier = Modifier.fillMaxWidth().padding(start = AppSpacing.xl, end = AppSpacing.xl, top = AppSpacing.md, bottom = AppSpacing.xs),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.muted,
                    )
                }
                items(list, key = { "contact-${it.id}" }) { friend ->
                    ContactRow(friend = friend, onClick = { selectedFriend = friend })
                }
            }
        }
    }

    selectedFriend?.let { friend ->
        FriendProfileCard(friend = friend, onDismiss = { selectedFriend = null }, onMessage = {
            selectedFriend = null
            onOpenFriend(friend.nickname)
        }, onSetRemark = {
            selectedFriend = null
            onOpenRemark(friend)
        })
    }

    social.remarkTarget?.let { target ->
        RemarkDialog(
            friend = target,
            saving = social.remarkSaving,
            onDismiss = onCloseRemark,
            onSave = onSaveRemark,
        )
    }
}

private fun initialOf(nickname: String): String {
    val c = nickname.trim().firstOrNull()?.uppercaseChar() ?: return "#"
    return if (c in 'A'..'Z') c.toString() else "#"
}

@Composable
private fun ContactRow(friend: FriendDto, onClick: () -> Unit) {
    val colors = MaterialTheme.appColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = AppSpacing.xl, vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SocialAvatar(name = friend.displayName, url = friend.avatarUrl, size = 44.dp)
        Spacer(Modifier.width(AppSpacing.md))
        Column(Modifier.weight(1f)) {
            Text(friend.displayName, style = MaterialTheme.typography.bodyLarge, color = colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (friend.remark.isNotBlank()) {
                Text(friend.nickname, style = MaterialTheme.typography.bodySmall, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (friend.userCode.isNotBlank()) {
                Text("ID：${friend.userCode}", style = MaterialTheme.typography.bodySmall, color = colors.muted)
            }
        }
        Text("›", style = MaterialTheme.typography.titleMedium, color = colors.muted)
    }
}

@Composable
private fun FriendProfileCard(
    friend: FriendDto,
    onDismiss: () -> Unit,
    onMessage: () -> Unit,
    onSetRemark: () -> Unit,
) {
    val colors = MaterialTheme.appColors
    AlertDialog(
        onDismissRequest = onDismiss,
        title = null,
        text = {
            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                SocialAvatar(name = friend.displayName, url = friend.avatarUrl, size = 80.dp)
                Spacer(Modifier.size(AppSpacing.md))
                Text(friend.displayName, style = MaterialTheme.typography.titleLarge, color = colors.ink)
                if (friend.remark.isNotBlank()) {
                    Text(
                        text = "昵称：${friend.nickname}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                }
                if (friend.userCode.isNotBlank()) {
                    Text("ID：${friend.userCode}", style = MaterialTheme.typography.bodySmall, color = colors.muted)
                }
            }
        },
        confirmButton = { TextButton(onClick = onMessage) { Text("发消息") } },
        dismissButton = {
            Row {
                TextButton(onClick = onSetRemark) {
                    Text(androidx.compose.ui.res.stringResource(com.snake.mobilespoofing.R.string.social_remark_button))
                }
                TextButton(onClick = onDismiss) { Text("关闭") }
            }
        },
    )
}

/** The 设置备注 editor: pre-filled with the current remark; an empty value clears it. */
@Composable
private fun RemarkDialog(
    friend: FriendDto,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var remark by rememberSaveable(friend.id) { mutableStateOf(friend.remark) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(androidx.compose.ui.res.stringResource(com.snake.mobilespoofing.R.string.social_remark_title)) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text(friend.nickname, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.appColors.muted)
                OutlinedTextField(
                    value = remark,
                    onValueChange = { remark = it.take(30) },
                    modifier = Modifier.fillMaxWidth().padding(top = AppSpacing.sm),
                    singleLine = true,
                    label = {
                        Text(androidx.compose.ui.res.stringResource(com.snake.mobilespoofing.R.string.social_remark_hint))
                    },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(remark) }, enabled = !saving) {
                Text(if (saving) "保存中…" else "确定")
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { remark = "" }, enabled = !saving) {
                    Text(androidx.compose.ui.res.stringResource(com.snake.mobilespoofing.R.string.social_remark_clear))
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
}

@Composable
private fun NewFriendsPage(requests: List<com.snake.mobilespoofing.social.FriendRequestDto>, onBack: () -> Unit, onAccept: (Long) -> Unit) {
    val colors = MaterialTheme.appColors
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(title = "新的朋友", onBack = onBack)
        if (requests.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("暂时没有新的好友申请", style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(vertical = AppSpacing.sm)) {
                items(requests, key = { "request-${it.id}" }) { request ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.xl, vertical = AppSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SocialAvatar(name = request.displayName, url = request.avatarUrl, size = 44.dp)
                        Spacer(Modifier.width(AppSpacing.md))
                        Column(Modifier.weight(1f)) {
                            Text(request.displayName, style = MaterialTheme.typography.bodyLarge, color = colors.ink)
                            if (request.remark.isNotBlank()) {
                                Text(request.fromNickname, style = MaterialTheme.typography.bodySmall, color = colors.muted)
                            }
                            if (request.fromUserCode.isNotBlank()) {
                                Text("ID：${request.fromUserCode}", style = MaterialTheme.typography.bodySmall, color = colors.muted)
                            }
                        }
                        TextButton(onClick = { onAccept(request.id) }) { Text("接受") }
                    }
                }
            }
        }
    }
}
