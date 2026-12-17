package com.snake.mobilespoofing.ui.account

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.account.AccountFieldError

/** Maps a pure [AccountFieldError] to its localized message resource. */
@Composable
internal fun accountFieldErrorText(error: AccountFieldError): String = stringResource(
    when (error) {
        AccountFieldError.USERNAME_EMPTY -> R.string.account_error_username_empty
        AccountFieldError.USERNAME_LENGTH -> R.string.account_error_username_length
        AccountFieldError.USERNAME_FORMAT -> R.string.account_error_username_format
        AccountFieldError.PASSWORD_EMPTY -> R.string.account_error_password_empty
        AccountFieldError.PASSWORD_LENGTH -> R.string.account_error_password_length
        AccountFieldError.CONFIRM_MISMATCH -> R.string.account_error_confirm_mismatch
        AccountFieldError.OLD_PASSWORD_EMPTY -> R.string.account_error_old_password_empty
        AccountFieldError.NEW_PASSWORD_EMPTY -> R.string.account_error_new_password_empty
        AccountFieldError.NEW_PASSWORD_LENGTH -> R.string.account_error_new_password_length
    },
)

/** "已连接 · host" needs the host of BuildConfig.API_BASE_URL, not the whole URL. */
internal fun accountServerHost(url: String): String {
    val trimmed = url.trim()
    return runCatching { java.net.URI(trimmed).host }.getOrNull()?.takeIf { it.isNotBlank() } ?: trimmed
}
