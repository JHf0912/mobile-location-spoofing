package com.snake.mobilespoofing.account

/** Field-level validation results for the login / register forms. */
enum class AccountFieldError {
    NICKNAME_EMPTY,
    NICKNAME_LENGTH,
    PASSWORD_EMPTY,
    PASSWORD_LENGTH,
    CONFIRM_MISMATCH,
    USER_ID_FORMAT,
}

/**
 * The client-side form rules from the live auth contract (HANDOVER.md §5):
 * nickname trimmed 1–30 chars and non-blank, password at least 6 chars, confirm must match.
 * The optional public user ID, when filled in, must be 3–20 ASCII letters, digits or underscores
 * (the server's `userCode` rule; blank means the server assigns `u%06d`).
 *
 * Pure functions so they can be unit-tested without Android. The server re-validates anyway.
 */
object AccountValidation {
    const val NICKNAME_MIN_LENGTH = 1
    const val NICKNAME_MAX_LENGTH = 30
    const val PASSWORD_MIN_LENGTH = 6

    /** The server's optional `userCode` rule: 3–20 `[A-Za-z0-9_]`. */
    val USER_ID_REGEX = Regex("^[A-Za-z0-9_]{3,20}$")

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

    /**
     * The optional user ID: blank is fine (the server assigns one), anything else must match
     * [USER_ID_REGEX]. No trimming here — surrounding whitespace is rejected like any other
     * character outside `[A-Za-z0-9_]`.
     */
    fun userIdError(userId: String): AccountFieldError? =
        if (userId.isNotBlank() && !USER_ID_REGEX.matches(userId)) AccountFieldError.USER_ID_FORMAT else null

    /** First error of the registration form, or null when the form is valid. */
    fun registrationError(
        nickname: String,
        pass: String,
        confirm: String,
        userId: String = "",
    ): AccountFieldError? =
        nicknameError(nickname)
            ?: passwordError(pass)
            ?: confirmPasswordError(pass, confirm)
            ?: userIdError(userId)

    /** First error of the login form, or null when the form is valid. */
    fun loginError(nickname: String, pass: String): AccountFieldError? =
        nicknameError(nickname) ?: passwordError(pass)
}
