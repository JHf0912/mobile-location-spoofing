package com.snake.mobilespoofing.ui.account

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.account.AccountFieldError

/** Maps a pure [AccountFieldError] to its localized message resource. */
@Composable
internal fun accountFieldErrorText(error: AccountFieldError): String = stringResource(
    when (error) {
        AccountFieldError.NICKNAME_EMPTY -> R.string.account_error_nickname_empty
        AccountFieldError.NICKNAME_LENGTH -> R.string.account_error_nickname_length
        AccountFieldError.PASSWORD_EMPTY -> R.string.account_error_password_empty
        AccountFieldError.PASSWORD_LENGTH -> R.string.account_error_password_length
        AccountFieldError.CONFIRM_MISMATCH -> R.string.account_error_confirm_mismatch
        AccountFieldError.USER_ID_FORMAT -> R.string.account_error_user_id_format
    },
)

/** "已连接 · host" needs the host of BuildConfig.API_BASE_URL, not the whole URL. */
internal fun accountServerHost(url: String): String {
    val trimmed = url.trim()
    return runCatching { java.net.URI(trimmed).host }.getOrNull()?.takeIf { it.isNotBlank() } ?: trimmed
}
