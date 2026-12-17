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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.account.AccountFieldError
import com.snake.mobilespoofing.account.AccountValidation
import com.snake.mobilespoofing.ui.components.ScreenTopBar
import com.snake.mobilespoofing.ui.theme.AppRadius
import com.snake.mobilespoofing.ui.theme.AppSize
import com.snake.mobilespoofing.ui.theme.AppSpacing
import com.snake.mobilespoofing.ui.theme.appColors

/** 账号安全 → 修改密码（Change password）页面。 */
@Composable
fun ChangePasswordScreen(
    state: AccountUiState,
    onBack: () -> Unit,
    onChangePassword: (oldPassword: String, newPassword: String) -> Unit,
    onClearError: () -> Unit,
    onClearNotice: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.appColors
    var oldPassword by rememberSaveable { mutableStateOf("") }
    var newPassword by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }
    var fieldError by remember { mutableStateOf<AccountFieldError?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        topBar = {
            ScreenTopBar(title = stringResource(R.string.account_change_password_title), onBack = onBack)
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.xl, vertical = AppSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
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
                value = oldPassword,
                onValueChange = {
                    oldPassword = it
                    fieldError = null
                    onClearError()
                    onClearNotice()
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.account_change_password_old)) },
                visualTransformation = PasswordVisualTransformation(),
                shape = RoundedCornerShape(AppRadius.control),
            )
            OutlinedTextField(
                value = newPassword,
                onValueChange = {
                    newPassword = it
                    fieldError = null
                    onClearError()
                    onClearNotice()
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.account_change_password_new)) },
                supportingText = { Text(stringResource(R.string.account_password_hint)) },
                visualTransformation = PasswordVisualTransformation(),
                shape = RoundedCornerShape(AppRadius.control),
            )
            OutlinedTextField(
                value = confirmPassword,
                onValueChange = {
                    confirmPassword = it
                    fieldError = null
                    onClearError()
                    onClearNotice()
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.account_change_password_confirm)) },
                visualTransformation = PasswordVisualTransformation(),
                shape = RoundedCornerShape(AppRadius.control),
            )

            val errorText = fieldError?.let { accountFieldErrorText(it) } ?: state.error
            if (errorText != null) {
                Text(text = errorText, style = MaterialTheme.typography.bodyMedium, color = colors.danger)
            }

            Button(
                onClick = {
                    val error = AccountValidation.changePasswordError(oldPassword, newPassword, confirmPassword)
                    fieldError = error
                    if (error == null) onChangePassword(oldPassword, newPassword)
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
                    Text(
                        text = stringResource(R.string.account_change_password_button),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}
