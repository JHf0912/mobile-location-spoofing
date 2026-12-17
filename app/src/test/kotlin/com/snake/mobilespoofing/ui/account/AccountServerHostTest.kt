package com.snake.mobilespoofing.ui.account

import org.junit.Assert.assertEquals
import org.junit.Test

class AccountServerHostTest {

    @Test
    fun `host is extracted from the base url`() {
        assertEquals("127.0.0.1", accountServerHost("http://127.0.0.1:8000"))
        assertEquals("10.0.2.2", accountServerHost("http://10.0.2.2:8000/"))
        assertEquals("example.test", accountServerHost("https://example.test"))
    }

    @Test
    fun `unparseable url falls back to the raw string`() {
        assertEquals("not a url", accountServerHost("not a url"))
    }
}
