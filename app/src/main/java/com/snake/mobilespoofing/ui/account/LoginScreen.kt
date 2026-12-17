package com.snake.mobilespoofing.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.account.AccountFieldError
import com.snake.mobilespoofing.account.AccountValidation
import com.snake.mobilespoofing.ui.components.ScreenTopBar
import com.snake.mobilespoofing.ui.theme.AppRadius
import com.snake.mobilespoofing.ui.theme.AppSize
import com.snake.mobilespoofing.ui.theme.AppSpacing
import com.snake.mobilespoofing.ui.theme.appColors

/**
 * 登录: 昵称 (nickname) + password (visibility toggle), inline error, loading, "没有账号？去注册".
 *
 * The form is validated locally with [AccountValidation.loginError] before [onLogin] is called;
 * the server still re-validates. On success the ViewModel sets `account.user` and the screen then
 * calls [onLoggedIn] so the root shell returns to the "我的" tab.
 */
@Composable
fun LoginScreen(
    state: AccountUiState,
    onBack: () -> Unit,
    onLogin: (String, String) -> Unit,
    onGoRegister: () -> Unit,
    onLoggedIn: () -> Unit,
    onClearError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.appColors
    var nickname by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var fieldError by remember { mutableStateOf<AccountFieldError?>(null) }

    LaunchedEffect(state.user?.id) {
        if (state.user != null) {
            onClearError()
            onLoggedIn()
        }
    }

    fun submit() {
        val error = AccountValidation.loginError(nickname, password)
        fieldError = error
        if (error == null) onLogin(nickname.trim(), password)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        topBar = { ScreenTopBar(title = stringResource(R.string.account_login_title), onBack = onBack) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.xl, vertical = AppSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            OutlinedTextField(
                value = nickname,
                onValueChange = {
                    nickname = it
                    fieldError = null
                    onClearError()
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.account_nickname_label)) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                shape = RoundedCornerShape(AppRadius.control),
            )

            OutlinedTextField(
                value = password,
                onValueChange = {
                    password = it
                    fieldError = null
                    onClearError()
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.account_login_password)) },
                visualTransformation = if (passwordVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                trailingIcon = {
                    TextButton(onClick = { passwordVisible = !passwordVisible }) {
                        Text(
                            text = stringResource(
                                if (passwordVisible) {
                                    R.string.account_toggle_password_hide
                                } else {
                                    R.string.account_toggle_password_show
                                },
                            ),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                shape = RoundedCornerShape(AppRadius.control),
            )

            val errorText = fieldError?.let { accountFieldErrorText(it) } ?: state.error
            if (errorText != null) {
                Text(
                    text = errorText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.danger,
                )
            }

            Button(
                onClick = { submit() },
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
                        modifier = Modifier.height(20.dp),
                        strokeWidth = 2.dp,
                        color = colors.accentCyan,
                    )
                } else {
                    Text(text = stringResource(R.string.account_login_button), style = MaterialTheme.typography.labelLarge)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
            ) {
                TextButton(onClick = onGoRegister, enabled = !state.loading) {
                    Text(
                        text = stringResource(R.string.account_login_no_account),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}
