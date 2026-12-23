package com.snake.mobilespoofing.ui.social

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import com.snake.mobilespoofing.ui.MainUiState
import com.snake.mobilespoofing.ui.components.ScreenTopBar
import com.snake.mobilespoofing.ui.theme.AppRadius
import com.snake.mobilespoofing.ui.theme.AppSpacing
import com.snake.mobilespoofing.ui.theme.appColors

/** 发起聊天：在好友里选一个人，直接进单聊（不再要求手输昵称）。 */
@Composable
fun NewChatScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onReload: () -> Unit,
    onOpenFriend: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.appColors
    val social = uiState.social
    var query by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { onReload() }
    val list = remember(social.friends, query) {
        social.friends.filter {
            query.isBlank() ||
                it.displayName.contains(query.trim(), ignoreCase = true) ||
                it.userCode.contains(query.trim(), ignoreCase = true)
        }
    }
    Column(modifier.fillMaxSize()) {
        ScreenTopBar(title = "发起聊天", onBack = onBack)
        OutlinedTextField(
            value = query,
            onValueChange = { query = it.take(30) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.xl, vertical = AppSpacing.sm),
            singleLine = true,
            label = { Text("搜索好友") },
            shape = RoundedCornerShape(AppRadius.control),
        )
        if (social.friendsLoading) Text("加载中…", Modifier.padding(AppSpacing.xl), color = colors.muted)
        if (!social.friendsLoading && list.isEmpty()) {
            Text("没有找到好友，先去通讯录添加朋友", Modifier.padding(AppSpacing.xl), color = colors.muted)
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(list, key = { it.id }) { friend ->
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpenFriend(friend.nickname) }
                        .padding(horizontal = AppSpacing.xl, vertical = AppSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SocialAvatar(name = friend.displayName, url = friend.avatarUrl, size = 44.dp)
                    Spacer(Modifier.width(AppSpacing.md))
                    Column(Modifier.weight(1f)) {
                        Text(friend.displayName, style = MaterialTheme.typography.bodyLarge, color = colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (friend.userCode.isNotBlank()) Text("ID：${friend.userCode}", style = MaterialTheme.typography.bodySmall, color = colors.muted)
                    }
                    Text("发消息", style = MaterialTheme.typography.labelMedium, color = colors.muted)
                }
            }
        }
    }
}

/** 发起群聊：头像多选 + 底部已选人数 → 下一步填群名。 */
@Composable
fun NewGroupScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onReload: () -> Unit,
    onCreateGroup: (name: String, members: List<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.appColors
    val social = uiState.social
    var query by rememberSaveable { mutableStateOf("") }
    var groupName by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf(setOf<String>()) }
    LaunchedEffect(Unit) { onReload() }
    val list = remember(social.friends, query) {
        social.friends.filter { query.isBlank() || it.displayName.contains(query.trim(), ignoreCase = true) }
    }
    Column(modifier.fillMaxSize()) {
        ScreenTopBar(title = "发起群聊", onBack = onBack)
        OutlinedTextField(
            value = query,
            onValueChange = { query = it.take(30) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.xl, vertical = AppSpacing.sm),
            singleLine = true,
            label = { Text("搜索好友") },
            shape = RoundedCornerShape(AppRadius.control),
        )
        OutlinedTextField(
            value = groupName,
            onValueChange = { groupName = it.take(30) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.xl),
            singleLine = true,
            label = { Text("群名称") },
            shape = RoundedCornerShape(AppRadius.control),
        )
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(list, key = { it.id }) { friend ->
                val checked = friend.nickname in selected
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Checkbox) {
                        selected = if (checked) selected - friend.nickname else selected + friend.nickname
                    }.padding(horizontal = AppSpacing.xl, vertical = AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = checked, onCheckedChange = { on ->
                        selected = if (on) selected + friend.nickname else selected - friend.nickname
                    })
                    SocialAvatar(name = friend.displayName, url = friend.avatarUrl, size = 44.dp)
                    Spacer(Modifier.width(AppSpacing.md))
                    Text(friend.displayName, style = MaterialTheme.typography.bodyLarge, color = colors.ink)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = AppSpacing.xl, vertical = AppSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            Text(
                "已选 ${selected.size} 人",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
            )
            Button(
                onClick = {
                    if (groupName.isNotBlank() && selected.isNotEmpty()) {
                        onCreateGroup(groupName.trim(), selected.toList())
                    }
                },
                enabled = groupName.isNotBlank() && selected.isNotEmpty(),
            ) { Text("创建群聊") }
        }
    }
}
