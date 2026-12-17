package com.snake.mobilespoofing.account

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AccountValidationTest {

    @Test
    fun `nickname accepts one to thirty non-blank characters`() {
        assertNull(AccountValidation.nicknameError("a"))
        assertNull(AccountValidation.nicknameError("  alice  "))
        assertNull(AccountValidation.nicknameError("a".repeat(30)))
        assertNull(AccountValidation.nicknameError("中文昵称"))
        assertEquals(AccountFieldError.NICKNAME_EMPTY, AccountValidation.nicknameError(""))
        assertEquals(AccountFieldError.NICKNAME_EMPTY, AccountValidation.nicknameError("   "))
        assertEquals(AccountFieldError.NICKNAME_LENGTH, AccountValidation.nicknameError("a".repeat(31)))
    }

    @Test
    fun `password accepts six or more characters`() {
        assertNull(AccountValidation.passwordError("123456"))
        assertNull(AccountValidation.passwordError("a".repeat(200)))
        assertEquals(AccountFieldError.PASSWORD_EMPTY, AccountValidation.passwordError(""))
        assertEquals(AccountFieldError.PASSWORD_LENGTH, AccountValidation.passwordError("12345"))
    }

    @Test
    fun `registration error reports the first problem`() {
        assertEquals(
            AccountFieldError.NICKNAME_EMPTY,
            AccountValidation.registrationError("", "123456", "123456"),
        )
        assertEquals(
            AccountFieldError.PASSWORD_LENGTH,
            AccountValidation.registrationError("alice", "123", "123"),
        )
        assertEquals(
            AccountFieldError.CONFIRM_MISMATCH,
            AccountValidation.registrationError("alice", "123456", "123457"),
        )
        assertNull(AccountValidation.registrationError("alice", "123456", "123456"))
    }

    @Test
    fun `login error checks nickname then password`() {
        assertEquals(AccountFieldError.NICKNAME_EMPTY, AccountValidation.loginError("", "123456"))
        assertEquals(AccountFieldError.PASSWORD_LENGTH, AccountValidation.loginError("alice", "123"))
        assertNull(AccountValidation.loginError("alice", "123456"))
    }
}
