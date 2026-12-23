package com.snake.mobilespoofing.ui.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.admin.AdminLoginLogDto
import com.snake.mobilespoofing.admin.AdminFeedbackDto
import com.snake.mobilespoofing.admin.AdminStatsDto
import com.snake.mobilespoofing.admin.AdminUserDto
import com.snake.mobilespoofing.ui.MainUiState
import com.snake.mobilespoofing.ui.components.ScreenTopBar
import com.snake.mobilespoofing.ui.social.formatSocialTime
import com.snake.mobilespoofing.ui.theme.AppRadius
import com.snake.mobilespoofing.ui.theme.AppSpacing
import com.snake.mobilespoofing.ui.theme.appColors
import kotlinx.coroutines.delay

/**
 * 管理入口: the admin key gate → dashboard.
 *
 * The key is typed into the gate screen only, kept in memory in [AdminUiState] and never stored
 * anywhere (no SavedStateHandle, no DataStore, no log). The gate checks it with
 * `GET /admin/api/stats` using `Authorization: Basic base64("admin:" + key)`; a 401/403 shows
 * 「密钥不正确」.
 */
@Composable
fun AdminScreen(
    uiState: MainUiState,
    onKeyChange: (String) -> Unit,
    onLogin: () -> Unit,
    onRefresh: () -> Unit,
    onSetBlocked: (userId: Long, block: Boolean) -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    onLoadAppVersion: () -> Unit = {},
    onPublishVersion: (String, String, String, String, Boolean) -> Unit = { _, _, _, _, _ -> },
) {
    if (uiState.admin.authenticated) {
        AdminDashboardScreen(
            state = uiState.admin,
            onRefresh = onRefresh,
            onSetBlocked = onSetBlocked,
            onExit = onExit,
            onLoadAppVersion = onLoadAppVersion,
            onPublishVersion = onPublishVersion,
            modifier = modifier,
        )
    } else {
        AdminGateScreen(
            state = uiState.admin,
            onKeyChange = onKeyChange,
            onLogin = onLogin,
            onExit = onExit,
            modifier = modifier,
        )
    }
}

@Composable
private fun AdminGateScreen(
    state: AdminUiState,
    onKeyChange: (String) -> Unit,
    onLogin: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.appColors
    Column(modifier.fillMaxSize()) {
        ScreenTopBar(title = stringResource(R.string.admin_title), onBack = onExit)
        Column(
            modifier = Modifier.fillMaxWidth().padding(AppSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            Text(
                text = stringResource(R.string.admin_key_note),
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
            OutlinedTextField(
                value = state.key,
                onValueChange = onKeyChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.admin_key_label)) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                shape = RoundedCornerShape(AppRadius.control),
            )
            state.authError?.let { error ->
                Text(text = error, style = MaterialTheme.typography.bodyMedium, color = colors.danger)
            }
            Button(
                onClick = onLogin,
                enabled = !state.authenticating,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(AppRadius.control),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                ),
            ) {
                if (state.authenticating) {
                    CircularProgressIndicator(strokeWidth = 2.dp, color = colors.accentCyan)
                } else {
                    Text(stringResource(R.string.admin_enter), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun AdminDashboardScreen(
    state: AdminUiState,
    onRefresh: () -> Unit,
    onSetBlocked: (userId: Long, block: Boolean) -> Unit,
    onExit: () -> Unit,
    onLoadAppVersion: () -> Unit,
    onPublishVersion: (String, String, String, String, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.appColors
    var confirmTarget by remember { mutableStateOf<AdminUserDto?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(5_000)
            onRefresh()
        }
    }
    LaunchedEffect(Unit) { onLoadAppVersion() }

    Column(modifier.fillMaxSize()) {
        ScreenTopBar(
            title = stringResource(R.string.admin_dashboard_title),
            onBack = onExit,
            actions = {
                TextButton(onClick = onRefresh, enabled = !state.loading) {
                    Text(stringResource(R.string.admin_refresh), style = MaterialTheme.typography.labelMedium)
                }
            },
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = AppSpacing.xl, vertical = AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            val stats = state.stats
            item(key = "stats") {
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    AdminStatCard(
                        modifier = Modifier.weight(1f),
                        label = stringResource(R.string.admin_stat_total_users),
                        value = stats?.totalUsers?.toString() ?: "—",
                    )
                    AdminStatCard(
                        modifier = Modifier.weight(1f),
                        label = stringResource(R.string.admin_stat_online_users),
                        value = stats?.onlineUsers?.toString() ?: "—",
                    )
                    AdminStatCard(
                        modifier = Modifier.weight(1f),
                        label = stringResource(R.string.admin_stat_logins_today),
                        value = stats?.loginsToday?.toString() ?: "—",
                    )
                }
            }
            item(key = "version-management") {
                AdminVersionSection(state = state, onPublish = onPublishVersion)
            }
            item(key = "feedback-title") {
                Text(stringResource(R.string.admin_feedback_title), style = MaterialTheme.typography.titleSmall, color = colors.ink)
            }
            if (stats?.feedback.isNullOrEmpty()) {
                item(key = "feedback-empty") {
                    Text(stringResource(R.string.admin_feedback_empty), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                }
            } else {
                items(stats?.feedback.orEmpty(), key = { "admin-feedback-${it.id}" }) { item ->
                    AdminFeedbackRow(item)
                }
            }
            if (state.error != null) {
                item(key = "refresh-error") {
                    Text(
                        text = stringResource(R.string.admin_refresh_failed, state.error),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.danger,
                    )
                }
            }
            if (state.actionError != null) {
                item(key = "action-error") {
                    Text(
                        text = stringResource(R.string.admin_action_failed, state.actionError),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.danger,
                    )
                }
            }
            item(key = "users-title") {
                Text(stringResource(R.string.admin_users_title), style = MaterialTheme.typography.titleSmall, color = colors.ink)
            }
            items(stats?.users.orEmpty(), key = { "admin-user-${it.id}" }) { user ->
                AdminUserRow(
                    user = user,
                    busy = state.busyUserId == user.id,
                    onAction = { confirmTarget = user },
                )
            }
            item(key = "logins-title") {
                Text(stringResource(R.string.admin_logins_title), style = MaterialTheme.typography.titleSmall, color = colors.ink)
            }
            items(stats?.logins.orEmpty(), key = { "admin-log-${it.id}" }) { log ->
                AdminLoginRow(log)
            }
        }
    }

    confirmTarget?.let { user ->
        AlertDialog(
            onDismissRequest = { confirmTarget = null },
            title = {
                Text(
                    stringResource(
                        if (user.blocked) R.string.admin_unblock_confirm_title else R.string.admin_block_confirm_title,
                    ),
                )
            },
            text = {
                Text(
                    stringResource(
                        if (user.blocked) R.string.admin_unblock_confirm_message else R.string.admin_block_confirm_message,
                        user.nickname,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onSetBlocked(user.id, !user.blocked)
                    confirmTarget = null
                }) {
                    Text(
                        stringResource(
                            if (user.blocked) R.string.admin_user_unblock else R.string.admin_user_block,
                        ),
                        color = colors.danger,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmTarget = null }) { Text(stringResource(R.string.social_cancel)) }
            },
        )
    }
}

@Composable
private fun AdminStatCard(modifier: Modifier, label: String, value: String) {
    val colors = MaterialTheme.appColors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(AppRadius.control),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.hairline),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(AppSpacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(text = value, style = MaterialTheme.typography.headlineSmall, color = colors.ink)
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = colors.muted)
        }
    }
}

@Composable
private fun AdminUserRow(user: AdminUserDto, busy: Boolean, onAction: () -> Unit) {
    val colors = MaterialTheme.appColors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppRadius.control),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.hairline),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "#${user.id}  ${user.nickname}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.ink,
                )
                Text(
                    text = listOf(
                        if (user.online) stringResource(R.string.admin_user_online) else stringResource(R.string.admin_user_offline),
                        stringResource(R.string.admin_user_last_seen, formatSocialTime(user.lastSeen).ifBlank { "—" }),
                        stringResource(R.string.admin_user_created, formatSocialTime(user.createdAt).ifBlank { "—" }),
                        stringResource(R.string.admin_user_sessions, user.sessions),
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted,
                )
                if (user.blocked) {
                    Text(
                        text = stringResource(R.string.admin_user_blocked),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.danger,
                    )
                }
            }
            TextButton(onClick = onAction, enabled = !busy) {
                Text(
                    stringResource(if (user.blocked) R.string.admin_user_unblock else R.string.admin_user_block),
                    color = if (user.blocked) colors.accentCyan else colors.danger,
                )
            }
        }
    }
}

@Composable
private fun AdminLoginRow(log: AdminLoginLogDto) {
    val colors = MaterialTheme.appColors
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(
            text = listOf(
                formatSocialTime(log.createdAt).ifBlank { "—" },
                log.nickname,
                if (log.ok) stringResource(R.string.admin_log_ok) else stringResource(R.string.admin_log_fail),
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = if (log.ok) colors.ink else colors.danger,
        )
        Text(
            text = listOf(
                stringResource(R.string.admin_log_ip, log.ip.ifBlank { "—" }),
                if (log.reason.isBlank()) "" else stringResource(R.string.admin_log_reason, log.reason),
                log.ua,
            ).filter { it.isNotBlank() }.joinToString(" · "),
            style = MaterialTheme.typography.labelSmall,
            color = colors.muted,
        )
    }
}

@Composable
private fun AdminFeedbackRow(feedback: AdminFeedbackDto) {
    val colors = MaterialTheme.appColors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppRadius.card),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.hairline),
    ) {
        Column(Modifier.fillMaxWidth().padding(AppSpacing.md)) {
            Text(
                text = listOf(
                    feedback.nickname.ifBlank { "用户${feedback.userId}" },
                    feedback.userCode,
                    formatSocialTime(feedback.createdAt).ifBlank { "—" },
                ).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
            )
            Text(
                text = feedback.content,
                modifier = Modifier.padding(top = AppSpacing.xs),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.ink,
            )
            Text(
                text = stringResource(
                    R.string.admin_feedback_meta,
                    feedback.appVersion.ifBlank { "—" },
                    feedback.device.ifBlank { "—" },
                    if (feedback.status == "open") "待处理" else "已处理",
                ),
                modifier = Modifier.padding(top = AppSpacing.xs),
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
            )
        }
    }
}

@Composable
private fun AdminVersionSection(
    state: AdminUiState,
    onPublish: (String, String, String, String, Boolean) -> Unit,
) {
    val colors = MaterialTheme.appColors
    var versionCode by rememberSaveable { mutableStateOf("") }
    var versionName by rememberSaveable { mutableStateOf("") }
    var downloadUrl by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    var mandatory by rememberSaveable { mutableStateOf(false) }
    val latest = state.appVersion?.latest
    val history = state.appVersion?.history.orEmpty()

    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        Text(
            text = stringResource(R.string.admin_version_title),
            style = MaterialTheme.typography.titleSmall,
            color = colors.ink,
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(AppRadius.control),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.hairline),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(AppSpacing.md),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (latest == null) {
                    Text(
                        text = stringResource(R.string.admin_version_none),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.admin_version_current, latest.versionName, latest.versionCode),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.ink,
                    )
                    Text(
                        text = stringResource(R.string.admin_version_download, latest.downloadUrl),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.muted,
                    )
                    if (latest.notes.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.admin_version_notes, latest.notes),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.muted,
                        )
                    }
                    Text(
                        text = stringResource(
                            if (latest.mandatory) R.string.admin_version_mandatory else R.string.admin_version_optional,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (latest.mandatory) colors.danger else colors.muted,
                    )
                }
            }
        }
        if (history.isNotEmpty()) {
            Text(
                text = stringResource(R.string.admin_version_history_title),
                style = MaterialTheme.typography.labelMedium,
                color = colors.muted,
            )
            history.forEach { item ->
                val suffix = if (item.mandatory) " · " + stringResource(R.string.admin_version_mandatory) else ""
                Text(
                    text = stringResource(R.string.admin_version_history_item, item.versionName, item.versionCode) + suffix,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted,
                )
            }
        }
        OutlinedTextField(
            value = versionCode,
            onValueChange = { versionCode = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(stringResource(R.string.admin_version_code_label)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(AppRadius.control),
        )
        OutlinedTextField(
            value = versionName,
            onValueChange = { versionName = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(stringResource(R.string.admin_version_name_label)) },
            shape = RoundedCornerShape(AppRadius.control),
        )
        OutlinedTextField(
            value = downloadUrl,
            onValueChange = { downloadUrl = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(stringResource(R.string.admin_version_url_label)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            shape = RoundedCornerShape(AppRadius.control),
        )
        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.admin_version_notes_label)) },
            shape = RoundedCornerShape(AppRadius.control),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = mandatory, onCheckedChange = { mandatory = it })
            Text(
                text = stringResource(R.string.admin_version_mandatory_label),
                style = MaterialTheme.typography.bodySmall,
                color = colors.ink,
            )
        }
        Button(
            onClick = { onPublish(versionCode, versionName, downloadUrl, notes, mandatory) },
            enabled = !state.versionPublishing,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(AppRadius.control),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.primary,
                contentColor = colors.onPrimary,
            ),
        ) {
            if (state.versionPublishing) {
                CircularProgressIndicator(strokeWidth = 2.dp, color = colors.accentCyan)
            } else {
                Text(stringResource(R.string.admin_version_publish), style = MaterialTheme.typography.labelLarge)
            }
        }
        state.versionError?.let { error ->
            Text(text = error, style = MaterialTheme.typography.bodySmall, color = colors.danger)
        }
        state.versionMessage?.let { message ->
            Text(text = message, style = MaterialTheme.typography.bodySmall, color = colors.accentCyan)
        }
    }
}
