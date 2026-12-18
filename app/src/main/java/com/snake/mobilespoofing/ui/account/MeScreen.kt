package com.snake.mobilespoofing.ui.account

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.snake.mobilespoofing.BuildConfig
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.account.AuthUser
import com.snake.mobilespoofing.ui.UpdateUiState
import com.snake.mobilespoofing.ui.components.BoundaryNote
import com.snake.mobilespoofing.ui.theme.AppRadius
import com.snake.mobilespoofing.ui.theme.AppSize
import com.snake.mobilespoofing.ui.theme.AppSpacing
import com.snake.mobilespoofing.ui.theme.appColors

/**
 * 「我的」 account tab.
 *
 * Not logged in: avatar placeholder + 登录 / 注册 buttons. Logged in: avatar initial, nickname
 * and user id. Then 我的数据 (scenario + run-record counts), the server connection status
 * (from GET /health), and the 管理入口 / 设置 / 关于 / 退出登录 rows.
 *
 * The live server has no profile-edit or password-change endpoint, so those rows are gone.
 */
@Composable
fun MeScreen(
    state: AccountUiState,
    scenarioCount: Int,
    runRecordCount: Int,
    onLogin: () -> Unit,
    onRegister: () -> Unit,
    onOpenAdmin: () -> Unit,
    onLogout: () -> Unit,
    onRefreshHealth: () -> Unit,
    modifier: Modifier = Modifier,
    update: UpdateUiState = UpdateUiState(),
    onCheckUpdate: () -> Unit = {},
    onClearUpdateMessage: () -> Unit = {},
) {
    val colors = MaterialTheme.appColors
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showAbout by rememberSaveable { mutableStateOf(false) }
    var showLogoutConfirm by rememberSaveable { mutableStateOf(false) }

    Column(modifier.fillMaxSize().background(colors.background)) {
        Text(
            text = stringResource(R.string.account_title),
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = AppSpacing.xl, vertical = AppSpacing.md),
            style = MaterialTheme.typography.titleLarge,
            color = colors.ink,
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = AppSpacing.xl,
                end = AppSpacing.xl,
                top = AppSpacing.sm,
                bottom = AppSpacing.huge,
            ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.lg),
        ) {
            item(key = "account-header") {
                AccountHeaderCard(
                    state = state,
                    onLogin = onLogin,
                    onRegister = onRegister,
                )
            }
            item(key = "account-stats") {
                AccountStats(scenarioCount = scenarioCount, runRecordCount = runRecordCount)
            }
            item(key = "server-status") {
                ServerStatusCard(state = state, onRefreshHealth = onRefreshHealth)
            }
            item(key = "account-menu") {
                AccountMenuCard(
                    onOpenAdmin = onOpenAdmin,
                    onOpenSettings = { showSettings = true },
                    onOpenAbout = { showAbout = true },
                    update = update,
                    onCheckUpdate = onCheckUpdate,
                )
            }
            if (state.user != null) {
                item(key = "account-logout") {
                    OutlinedButton(
                        onClick = { showLogoutConfirm = true },
                        modifier = Modifier.fillMaxWidth().height(AppSize.primaryButton),
                        shape = RoundedCornerShape(AppRadius.control),
                        border = BorderStroke(1.dp, colors.danger),
                    ) {
                        Text(
                            text = stringResource(R.string.account_logout),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.danger,
                        )
                    }
                }
            }
        }
    }

    if (showSettings) {
        AccountSettingsDialog(
            state = state,
            onRefreshHealth = onRefreshHealth,
            onDismiss = { showSettings = false },
        )
    }
    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            title = { Text(stringResource(R.string.account_about_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    Text(
                        text = stringResource(R.string.account_about_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.ink,
                    )
                    BoundaryNote()
                }
            },
            confirmButton = {
                TextButton(onClick = { showAbout = false }) {
                    Text(stringResource(R.string.account_close))
                }
            },
        )
    }
    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            title = { Text(stringResource(R.string.account_logout_confirm_title)) },
            text = { Text(stringResource(R.string.account_logout_confirm_message)) },
            confirmButton = {
                TextButton(onClick = {
                    showLogoutConfirm = false
                    onLogout()
                }) {
                    Text(stringResource(R.string.account_logout_confirm), color = colors.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirm = false }) {
                    Text(stringResource(R.string.account_cancel))
                }
            },
        )
    }
    if (update.message != null) {
        AlertDialog(
            onDismissRequest = onClearUpdateMessage,
            title = { Text(stringResource(R.string.update_check_result_title)) },
            text = { Text(update.message) },
            confirmButton = {
                TextButton(onClick = onClearUpdateMessage) {
                    Text(stringResource(R.string.account_close))
                }
            },
        )
    }
}

@Composable
private fun AccountHeaderCard(
    state: AccountUiState,
    onLogin: () -> Unit,
    onRegister: () -> Unit,
) {
    val colors = MaterialTheme.appColors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppRadius.card),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.hairline),
    ) {
        Column(Modifier.fillMaxWidth().padding(AppSpacing.lg)) {
            val user = state.user
            if (user == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .background(colors.surfaceMuted, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            tint = colors.muted,
                        )
                    }
                    Spacer(Modifier.width(AppSpacing.md))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.account_not_logged_in),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.ink,
                        )
                        Text(
                            text = stringResource(R.string.account_login_register),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted,
                        )
                    }
                }
                Spacer(Modifier.height(AppSpacing.md))
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    Button(
                        onClick = onLogin,
                        modifier = Modifier.weight(1f).height(AppSize.primaryButton),
                        shape = RoundedCornerShape(AppRadius.control),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary,
                        ),
                    ) {
                        Text(stringResource(R.string.account_login), style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = onRegister,
                        modifier = Modifier.weight(1f).height(AppSize.primaryButton),
                        shape = RoundedCornerShape(AppRadius.control),
                    ) {
                        Text(stringResource(R.string.account_register), style = MaterialTheme.typography.labelLarge)
                    }
                }
            } else {
                AccountProfileRow(user)
                if (state.checking) {
                    Spacer(Modifier.height(AppSpacing.sm))
                    Text(
                        text = stringResource(R.string.account_checking_session),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountProfileRow(user: AuthUser) {
    val colors = MaterialTheme.appColors
    val displayName = user.nickname.trim().ifBlank { stringResource(R.string.account_nickname_empty_fallback) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .background(colors.cyanSoft, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = displayName.take(1).uppercase(),
                style = MaterialTheme.typography.titleLarge,
                color = colors.ink,
            )
        }
        Spacer(Modifier.width(AppSpacing.md))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = displayName,
                style = MaterialTheme.typography.titleLarge,
                color = colors.ink,
            )
            Text(
                text = stringResource(R.string.account_user_id, user.id),
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
        }
    }
}

@Composable
private fun AccountStats(scenarioCount: Int, runRecordCount: Int) {
    val colors = MaterialTheme.appColors
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        Text(
            text = stringResource(R.string.account_data_section),
            style = MaterialTheme.typography.labelMedium,
            color = colors.muted,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
            AccountStatCard(
                modifier = Modifier.weight(1f),
                value = scenarioCount.toString(),
                label = stringResource(R.string.account_stat_scenarios),
            )
            AccountStatCard(
                modifier = Modifier.weight(1f),
                value = runRecordCount.toString(),
                label = stringResource(R.string.account_stat_records),
            )
        }
    }
}

@Composable
private fun AccountStatCard(modifier: Modifier, value: String, label: String) {
    val colors = MaterialTheme.appColors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(AppRadius.control),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.hairline),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(AppSpacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(text = value, style = MaterialTheme.typography.headlineSmall, color = colors.ink)
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = colors.muted)
        }
    }
}

@Composable
private fun ServerStatusCard(state: AccountUiState, onRefreshHealth: () -> Unit) {
    val colors = MaterialTheme.appColors
    val host = accountServerHost(BuildConfig.API_BASE_URL)
    val summary = when (state.serverConnected) {
        true -> stringResource(R.string.account_server_connected, host)
        false -> stringResource(
            R.string.account_server_disconnected,
            state.serverError ?: stringResource(R.string.account_server_unknown_error),
        )
        null -> if (state.serverChecking) {
            stringResource(R.string.account_server_checking)
        } else {
            stringResource(R.string.account_server_not_checked)
        }
    }
    val dotColor = when (state.serverConnected) {
        true -> colors.accentCyan
        false -> colors.danger
        null -> colors.muted
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppRadius.card),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.hairline),
    ) {
        Column(Modifier.fillMaxWidth().padding(AppSpacing.lg)) {
            Text(
                text = stringResource(R.string.account_server_status),
                style = MaterialTheme.typography.titleSmall,
                color = colors.ink,
            )
            Spacer(Modifier.height(AppSpacing.sm))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).background(dotColor, CircleShape))
                Spacer(Modifier.width(AppSpacing.sm))
                Text(
                    text = summary,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.ink,
                )
                if (state.serverChecking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = colors.accentCyan,
                    )
                }
            }
            TextButton(
                onClick = onRefreshHealth,
                enabled = !state.serverChecking,
                contentPadding = PaddingValues(horizontal = AppSpacing.sm, vertical = 0.dp),
            ) {
                Text(
                    text = stringResource(
                        if (state.serverConnected == true) {
                            R.string.account_server_recheck
                        } else {
                            R.string.account_server_retry
                        },
                    ),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun AccountMenuCard(
    onOpenAdmin: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    update: UpdateUiState,
    onCheckUpdate: () -> Unit,
) {
    val colors = MaterialTheme.appColors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppRadius.card),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.hairline),
    ) {
        Column(Modifier.fillMaxWidth()) {
            AccountMenuRow(
                icon = Icons.Default.Build,
                title = stringResource(R.string.account_row_admin),
                subtitle = stringResource(R.string.account_row_admin_sub),
                enabled = true,
                onClick = onOpenAdmin,
            )
            HorizontalDivider(color = colors.hairline)
            AccountMenuRow(
                icon = Icons.Default.Settings,
                title = stringResource(R.string.account_row_settings),
                subtitle = stringResource(R.string.account_row_settings_sub),
                enabled = true,
                onClick = onOpenSettings,
            )
            HorizontalDivider(color = colors.hairline)
            AccountMenuRow(
                icon = Icons.Default.Info,
                title = stringResource(R.string.account_row_about),
                subtitle = stringResource(R.string.account_row_about_sub),
                enabled = true,
                onClick = onOpenAbout,
            )
            HorizontalDivider(color = colors.hairline)
            AccountMenuRow(
                icon = Icons.Default.Refresh,
                title = stringResource(R.string.account_row_update),
                subtitle = if (update.checking) {
                    stringResource(R.string.account_row_update_checking)
                } else {
                    stringResource(R.string.account_row_update_sub, BuildConfig.VERSION_NAME)
                },
                enabled = !update.checking,
                onClick = onCheckUpdate,
            )
        }
    }
}

@Composable
private fun AccountMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.appColors
    val contentColor = if (enabled) colors.ink else colors.muted
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = contentColor)
        Spacer(Modifier.width(AppSpacing.md))
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, color = contentColor)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
    }
}

@Composable
private fun AccountSettingsDialog(
    state: AccountUiState,
    onRefreshHealth: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.appColors
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.account_settings_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                Text(
                    text = stringResource(R.string.account_server_address),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.muted,
                )
                Text(
                    text = BuildConfig.API_BASE_URL,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.ink,
                )
                Text(
                    text = when (state.serverConnected) {
                        true -> stringResource(
                            R.string.account_server_connected,
                            accountServerHost(BuildConfig.API_BASE_URL),
                        )
                        false -> stringResource(
                            R.string.account_server_disconnected,
                            state.serverError ?: stringResource(R.string.account_server_unknown_error),
                        )
                        null -> stringResource(R.string.account_server_not_checked)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
                TextButton(onClick = onRefreshHealth, enabled = !state.serverChecking) {
                    Text(stringResource(R.string.account_server_recheck))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.account_close))
            }
        },
    )
}
