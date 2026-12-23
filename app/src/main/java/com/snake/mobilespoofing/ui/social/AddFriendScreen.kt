package com.snake.mobilespoofing.ui.social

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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.snake.mobilespoofing.ui.MainUiState
import com.snake.mobilespoofing.ui.components.ScreenTopBar
import com.snake.mobilespoofing.ui.theme.AppRadius
import com.snake.mobilespoofing.ui.theme.AppSpacing
import com.snake.mobilespoofing.ui.theme.appColors

/** 添加朋友：一个搜索框 + 一行一个候选，每行只有一个状态下按钮（加好友/已发送/发消息）。 */
@Composable
fun AddFriendScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onSendRequest: (String) -> Unit,
    onOpenFriend: (String) -> Unit,
    onReload: () -> Unit,
    onClearActionMessage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.appColors
    val social = uiState.social
    LaunchedEffect(Unit) { onReload() }
    val friendIds = remember(social.friends) { social.friends.map { it.id }.toSet() }
    // Results are tagged with the query they belong to: as soon as the input changes they are
    // stale and must neither be shown nor tappable until the new search answers.
    val resultsMatchQuery = areSearchResultsCurrent(social.userResultsQuery, social.userQuery)
    val visibleResults = if (!social.searching && resultsMatchQuery) social.userResults else emptyList()

    Column(modifier.fillMaxSize()) {
        ScreenTopBar(title = "添加朋友", onBack = onBack)
        social.actionMessage?.let { message ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.xl, vertical = AppSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(message, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = colors.ink)
                TextButton(onClick = onClearActionMessage) { Text("知道了") }
            }
        }
        Column(Modifier.padding(horizontal = AppSpacing.xl, vertical = AppSpacing.sm)) {
            OutlinedTextField(
                value = social.userQuery,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("昵称 / 用户ID / 数字 ID") },
                shape = RoundedCornerShape(AppRadius.control),
            )
            Button(
                onClick = onSearch,
                enabled = social.userQuery.isNotBlank() && !social.searching,
                modifier = Modifier.padding(top = AppSpacing.sm),
            ) { Text(if (social.searching) "搜索中…" else "搜索") }
            social.searchError?.let { Text(it, color = colors.danger, style = MaterialTheme.typography.bodySmall) }
        }

        if (social.searching) {
            CircularProgressIndicator(Modifier.padding(AppSpacing.xl), strokeWidth = 2.dp)
        }
        if (resultsMatchQuery && visibleResults.isEmpty() && social.userQuery.isNotBlank() &&
            !social.searching && social.searchError == null
        ) {
            Text(
                text = "没有找到这个用户",
                modifier = Modifier.padding(horizontal = AppSpacing.xl),
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = AppSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            items(visibleResults, key = { "search-${it.id}" }) { user ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.xl, vertical = AppSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SocialAvatar(name = user.displayName, url = user.avatarUrl, size = 44.dp)
                    Spacer(Modifier.width(AppSpacing.md))
                    Column(Modifier.weight(1f)) {
                        Text(user.displayName, style = MaterialTheme.typography.bodyLarge, color = colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (user.remark.isNotBlank()) {
                            Text(user.nickname, style = MaterialTheme.typography.bodySmall, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(
                            text = if (user.userCode.isNotBlank()) "ID：${user.userCode}" else "#${user.id}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted,
                        )
                    }
                    when {
                        user.id in friendIds -> TextButton(onClick = { onOpenFriend(user.nickname) }) { Text("发消息") }
                        user.id in social.sentFriendRequestIds -> Text("已发送", style = MaterialTheme.typography.labelMedium, color = colors.muted)
                        else -> TextButton(onClick = { onSendRequest(user.nickname) }) { Text("加好友") }
                    }
                }
            }
        }
    }
}
