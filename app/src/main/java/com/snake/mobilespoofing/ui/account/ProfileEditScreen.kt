package com.snake.mobilespoofing.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.ui.components.ScreenTopBar
import com.snake.mobilespoofing.ui.theme.AppRadius
import com.snake.mobilespoofing.ui.theme.AppSize
import com.snake.mobilespoofing.ui.theme.AppSpacing
import com.snake.mobilespoofing.ui.theme.appColors

/** 我的资料: edit nickname / email / bio via PATCH /api/me. */
@Composable
fun ProfileEditScreen(
    state: AccountUiState,
    onBack: () -> Unit,
    onSave: (nickname: String, email: String?, bio: String) -> Unit,
    onClearError: () -> Unit,
    onClearNotice: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.appColors
    val user = state.user
    var nickname by rememberSaveable(user?.id) { mutableStateOf(user?.nickname.orEmpty()) }
    var email by rememberSaveable(user?.id) { mutableStateOf(user?.email.orEmpty()) }
    var bio by rememberSaveable(user?.id) { mutableStateOf(user?.bio.orEmpty()) }
    var localError by remember { mutableStateOf<String?>(null) }
    val nicknameRequired = stringResource(R.string.account_error_nickname_empty)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        topBar = { ScreenTopBar(title = stringResource(R.string.account_profile_title), onBack = onBack) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.xl, vertical = AppSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            if (user == null) {
                Text(
                    text = stringResource(R.string.account_not_logged_in),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                )
                return@Column
            }

            if (!state.notice.isNullOrBlank()) {
                Surface(shape = RoundedCornerShape(AppRadius.control), color = colors.cyanSoft) {
                    Text(
                        text = state.notice,
                        modifier = Modifier.fillMaxWidth().padding(AppSpacing.md),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.ink,
                    )
                }
            }

            OutlinedTextField(
                value = nickname,
                onValueChange = {
                    nickname = it
                    localError = null
                    onClearError()
                    onClearNotice()
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.account_profile_nickname)) },
                shape = RoundedCornerShape(AppRadius.control),
            )
            OutlinedTextField(
                value = email,
                onValueChange = {
                    email = it
                    localError = null
                    onClearError()
                    onClearNotice()
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.account_profile_email)) },
                shape = RoundedCornerShape(AppRadius.control),
            )
            OutlinedTextField(
                value = bio,
                onValueChange = {
                    bio = it
                    localError = null
                    onClearError()
                    onClearNotice()
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.account_profile_bio)) },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(AppRadius.control),
            )

            val errorText = localError ?: state.error
            if (errorText != null) {
                Text(text = errorText, style = MaterialTheme.typography.bodyMedium, color = colors.danger)
            }

            Button(
                onClick = {
                    val trimmedNickname = nickname.trim()
                    localError = if (trimmedNickname.isEmpty()) nicknameRequired else null
                    if (localError == null) {
                        onSave(
                            trimmedNickname,
                            email.trim(),
                            bio.trim(),
                        )
                    }
                },
                enabled = !state.loading,
                modifier = Modifier.fillMaxWidth().height(AppSize.primaryButton),
                shape = RoundedCornerShape(AppRadius.control),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                    disabledContainerColor = colors.surfaceMuted,
                    disabledContentColor = colors.muted,
                ),
            ) {
                if (state.loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = colors.accentCyan,
                    )
                } else {
                    Text(text = stringResource(R.string.account_profile_save), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
