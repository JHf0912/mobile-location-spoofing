package com.snake.mobilespoofing.account

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AccountValidationTest {

    @Test
    fun `username accepts three to twenty word characters`() {
        assertNull(AccountValidation.usernameError("abc"))
        assertNull(AccountValidation.usernameError("user_01"))
        assertNull(AccountValidation.usernameError("  user_01  "))
        assertNull(AccountValidation.usernameError("a".repeat(20)))
        assertEquals(AccountFieldError.USERNAME_EMPTY, AccountValidation.usernameError("   "))
        assertEquals(AccountFieldError.USERNAME_LENGTH, AccountValidation.usernameError("ab"))
        assertEquals(AccountFieldError.USERNAME_LENGTH, AccountValidation.usernameError("a".repeat(21)))
        assertEquals(AccountFieldError.USERNAME_FORMAT, AccountValidation.usernameError("bad name"))
        assertEquals(AccountFieldError.USERNAME_FORMAT, AccountValidation.usernameError("中文名字"))
    }

    @Test
    fun `password accepts six to sixty four characters`() {
        assertNull(AccountValidation.passwordError("123456"))
        assertNull(AccountValidation.passwordError("a".repeat(64)))
        assertEquals(AccountFieldError.PASSWORD_EMPTY, AccountValidation.passwordError(""))
        assertEquals(AccountFieldError.PASSWORD_LENGTH, AccountValidation.passwordError("12345"))
        assertEquals(AccountFieldError.PASSWORD_LENGTH, AccountValidation.passwordError("a".repeat(65)))
    }

    @Test
    fun `registration error reports the first problem`() {
        assertEquals(
            AccountFieldError.USERNAME_EMPTY,
            AccountValidation.registrationError("", "123456", "123456"),
        )
        assertEquals(
            AccountFieldError.PASSWORD_LENGTH,
            AccountValidation.registrationError("user_01", "123", "123"),
        )
        assertEquals(
            AccountFieldError.CONFIRM_MISMATCH,
            AccountValidation.registrationError("user_01", "123456", "123457"),
        )
        assertNull(AccountValidation.registrationError("user_01", "123456", "123456"))
    }

    @Test
    fun `change password validation checks old and new`() {
        assertEquals(
            AccountFieldError.OLD_PASSWORD_EMPTY,
            AccountValidation.changePasswordError("", "123456", "123456"),
        )
        assertEquals(
            AccountFieldError.NEW_PASSWORD_EMPTY,
            AccountValidation.changePasswordError("oldpass", "", ""),
        )
        assertEquals(
            AccountFieldError.NEW_PASSWORD_LENGTH,
            AccountValidation.changePasswordError("oldpass", "123", "123"),
        )
        assertEquals(
            AccountFieldError.CONFIRM_MISMATCH,
            AccountValidation.changePasswordError("oldpass", "123456", "123457"),
        )
        assertNull(AccountValidation.changePasswordError("oldpass", "123456", "123456"))
    }
}
