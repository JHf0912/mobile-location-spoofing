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
            AccountValidation.registrationError("", "123456", "123456", ""),
        )
        assertEquals(
            AccountFieldError.PASSWORD_LENGTH,
            AccountValidation.registrationError("alice", "123", "123", ""),
        )
        assertEquals(
            AccountFieldError.CONFIRM_MISMATCH,
            AccountValidation.registrationError("alice", "123456", "123457", ""),
        )
        assertNull(AccountValidation.registrationError("alice", "123456", "123456", ""))
        // The user ID argument is optional and defaults to blank (server-assigned).
        assertNull(AccountValidation.registrationError("alice", "123456", "123456"))
    }

    @Test
    fun `user id is optional and accepts three to twenty ascii word characters`() {
        assertNull(AccountValidation.userIdError(""))
        assertNull(AccountValidation.userIdError("   "))
        assertNull(AccountValidation.userIdError("abc"))
        assertNull(AccountValidation.userIdError("accept2383"))
        assertNull(AccountValidation.userIdError("u000006"))
        assertNull(AccountValidation.userIdError("A_b_9"))
        assertNull(AccountValidation.userIdError("a".repeat(20)))

        assertEquals(AccountFieldError.USER_ID_FORMAT, AccountValidation.userIdError("ab"))
        assertEquals(AccountFieldError.USER_ID_FORMAT, AccountValidation.userIdError("a".repeat(21)))
        assertEquals(AccountFieldError.USER_ID_FORMAT, AccountValidation.userIdError("ab-cd"))
        assertEquals(AccountFieldError.USER_ID_FORMAT, AccountValidation.userIdError("ab cd"))
        assertEquals(AccountFieldError.USER_ID_FORMAT, AccountValidation.userIdError(" abc"))
        assertEquals(AccountFieldError.USER_ID_FORMAT, AccountValidation.userIdError("abc "))
        assertEquals(AccountFieldError.USER_ID_FORMAT, AccountValidation.userIdError("用户abc"))
        assertEquals(AccountFieldError.USER_ID_FORMAT, AccountValidation.userIdError("éab"))
        assertEquals(AccountFieldError.USER_ID_FORMAT, AccountValidation.userIdError("a".repeat(40)))
    }

    @Test
    fun `registration error checks the optional user id after nickname password and confirm`() {
        assertNull(AccountValidation.registrationError("alice", "123456", "123456", ""))
        assertNull(AccountValidation.registrationError("alice", "123456", "123456", "   "))
        assertNull(AccountValidation.registrationError("alice", "123456", "123456", "accept2383"))

        assertEquals(
            AccountFieldError.USER_ID_FORMAT,
            AccountValidation.registrationError("alice", "123456", "123456", "ab"),
        )
        assertEquals(
            AccountFieldError.NICKNAME_EMPTY,
            AccountValidation.registrationError("", "123456", "123456", "ab"),
        )
        assertEquals(
            AccountFieldError.PASSWORD_LENGTH,
            AccountValidation.registrationError("alice", "123", "123", "ab"),
        )
        assertEquals(
            AccountFieldError.CONFIRM_MISMATCH,
            AccountValidation.registrationError("alice", "123456", "123457", "ab"),
        )
    }

    @Test
    fun `login error checks nickname then password`() {
        assertEquals(AccountFieldError.NICKNAME_EMPTY, AccountValidation.loginError("", "123456"))
        assertEquals(AccountFieldError.PASSWORD_LENGTH, AccountValidation.loginError("alice", "123"))
        assertNull(AccountValidation.loginError("alice", "123456"))
    }
}
