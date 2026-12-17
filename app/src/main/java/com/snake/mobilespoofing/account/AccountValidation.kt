package com.snake.mobilespoofing.account

/** Field-level validation results for the login / register / change-password forms. */
enum class AccountFieldError {
    USERNAME_EMPTY,
    USERNAME_LENGTH,
    USERNAME_FORMAT,
    PASSWORD_EMPTY,
    PASSWORD_LENGTH,
    CONFIRM_MISMATCH,
    OLD_PASSWORD_EMPTY,
    NEW_PASSWORD_EMPTY,
    NEW_PASSWORD_LENGTH,
}

/**
 * The client-side form rules from the auth contract:
 * username trimmed 3–20 chars of [A-Za-z0-9_], password 6–64 chars, confirm must match.
 *
 * Pure functions so they can be unit-tested without Android. The server re-validates anyway.
 */
object AccountValidation {
    const val USERNAME_MIN_LENGTH = 3
    const val USERNAME_MAX_LENGTH = 20
    const val PASSWORD_MIN_LENGTH = 6
    const val PASSWORD_MAX_LENGTH = 64

    private val USERNAME_PATTERN = Regex("^[A-Za-z0-9_]+$")

    fun usernameError(raw: String): AccountFieldError? {
        val value = raw.trim()
        return when {
            value.isEmpty() -> AccountFieldError.USERNAME_EMPTY
            value.length !in USERNAME_MIN_LENGTH..USERNAME_MAX_LENGTH -> AccountFieldError.USERNAME_LENGTH
            !USERNAME_PATTERN.matches(value) -> AccountFieldError.USERNAME_FORMAT
            else -> null
        }
    }

    fun passwordError(password: String): AccountFieldError? = when {
        password.isEmpty() -> AccountFieldError.PASSWORD_EMPTY
        password.length !in PASSWORD_MIN_LENGTH..PASSWORD_MAX_LENGTH -> AccountFieldError.PASSWORD_LENGTH
        else -> null
    }

    fun confirmPasswordError(password: String, confirm: String): AccountFieldError? =
        if (password != confirm) AccountFieldError.CONFIRM_MISMATCH else null

    /** First error of the registration form, or null when the form is valid. */
    fun registrationError(username: String, password: String, confirm: String): AccountFieldError? =
        usernameError(username)
            ?: passwordError(password)
            ?: confirmPasswordError(password, confirm)

    /** First error of the change-password form, or null when the form is valid. */
    fun changePasswordError(oldPassword: String, newPassword: String, confirm: String): AccountFieldError? = when {
        oldPassword.isEmpty() -> AccountFieldError.OLD_PASSWORD_EMPTY
        newPassword.isEmpty() -> AccountFieldError.NEW_PASSWORD_EMPTY
        newPassword.length !in PASSWORD_MIN_LENGTH..PASSWORD_MAX_LENGTH -> AccountFieldError.NEW_PASSWORD_LENGTH
        newPassword != confirm -> AccountFieldError.CONFIRM_MISMATCH
        else -> null
    }
}
