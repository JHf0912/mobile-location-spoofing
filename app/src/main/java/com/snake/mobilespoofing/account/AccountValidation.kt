package com.snake.mobilespoofing.account

/** Field-level validation results for the login / register forms. */
enum class AccountFieldError {
    NICKNAME_EMPTY,
    NICKNAME_LENGTH,
    PASSWORD_EMPTY,
    PASSWORD_LENGTH,
    CONFIRM_MISMATCH,
}

/**
 * The client-side form rules from the live auth contract (HANDOVER.md §5):
 * nickname trimmed 1–30 chars and non-blank, password at least 6 chars, confirm must match.
 *
 * Pure functions so they can be unit-tested without Android. The server re-validates anyway.
 */
object AccountValidation {
    const val NICKNAME_MIN_LENGTH = 1
    const val NICKNAME_MAX_LENGTH = 30
    const val PASSWORD_MIN_LENGTH = 6

    fun nicknameError(raw: String): AccountFieldError? {
        val value = raw.trim()
        return when {
            value.isEmpty() -> AccountFieldError.NICKNAME_EMPTY
            value.length !in NICKNAME_MIN_LENGTH..NICKNAME_MAX_LENGTH -> AccountFieldError.NICKNAME_LENGTH
            else -> null
        }
    }

    fun passwordError(pass: String): AccountFieldError? = when {
        pass.isEmpty() -> AccountFieldError.PASSWORD_EMPTY
        pass.length < PASSWORD_MIN_LENGTH -> AccountFieldError.PASSWORD_LENGTH
        else -> null
    }

    fun confirmPasswordError(pass: String, confirm: String): AccountFieldError? =
        if (pass != confirm) AccountFieldError.CONFIRM_MISMATCH else null

    /** First error of the registration form, or null when the form is valid. */
    fun registrationError(nickname: String, pass: String, confirm: String): AccountFieldError? =
        nicknameError(nickname) ?: passwordError(pass) ?: confirmPasswordError(pass, confirm)

    /** First error of the login form, or null when the form is valid. */
    fun loginError(nickname: String, pass: String): AccountFieldError? =
        nicknameError(nickname) ?: passwordError(pass)
}
