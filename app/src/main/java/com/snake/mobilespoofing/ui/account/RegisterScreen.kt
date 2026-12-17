package com.snake.mobilespoofing.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.input.KeyboardType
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

/**
 * 注册: username (trim, 3–20, [A-Za-z0-9_]) + nickname (optional) + password (6–64) + 确认密码.
 *
 * The form is validated locally first ([AccountValidation.registrationError]); only a valid form
 * calls [onRegister]. Success is NOT an auto-login: the ViewModel sets
 * `account.registerSuccessUsername` and [onRegistered] takes the user back to Login prefilled.
 */
@Composable
fun RegisterScreen(
    state: AccountUiState,
    onBack: () -> Unit,
    onRegister: (String, String, String) -> Unit,
    onRegistered: (String) -> Unit,
    onGoLogin: () -> Unit,
    onClearError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.appColors
    var username by rememberSaveable { mutableStateOf("") }
    var nickname by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }
    var fieldError by remember { mutableStateOf<AccountFieldError?>(null) }

    LaunchedEffect(state.registerSuccessUsername) {
        state.registerSuccessUsername?.let { onRegistered(it) }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        topBar = { ScreenTopBar(title = stringResource(R.string.account_register_title), onBack = onBack) },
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
                value = username,
                onValueChange = {
                    username = it
                    fieldError = null
                    onClearError()
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.account_register_username)) },
                supportingText = { Text(stringResource(R.string.account_username_hint)) },
                shape = RoundedCornerShape(AppRadius.control),
            )

            OutlinedTextField(
                value = nickname,
                onValueChange = { nickname = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.account_register_nickname)) },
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
                label = { Text(stringResource(R.string.account_register_password)) },
                supportingText = { Text(stringResource(R.string.account_password_hint)) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                shape = RoundedCornerShape(AppRadius.control),
            )

            OutlinedTextField(
                value = confirmPassword,
                onValueChange = {
                    confirmPassword = it
                    fieldError = null
                    onClearError()
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.account_register_confirm)) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                shape = RoundedCornerShape(AppRadius.control),
            )

            val errorText = fieldError?.let { accountFieldErrorText(it) } ?: state.error
            if (errorText != null) {
                Text(text = errorText, style = MaterialTheme.typography.bodyMedium, color = colors.danger)
            }

            Button(
                onClick = {
                    val error = AccountValidation.registrationError(username, password, confirmPassword)
                    fieldError = error
                    if (error == null) {
                        onRegister(username.trim(), password, nickname.trim())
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
                    Text(text = stringResource(R.string.account_register_button), style = MaterialTheme.typography.labelLarge)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
            ) {
                TextButton(onClick = onGoLogin, enabled = !state.loading) {
                    Text(text = stringResource(R.string.account_register_has_account), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
