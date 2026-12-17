package com.snake.mobilespoofing.ui.chat

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatUiStateTest {

    @Test
    fun `send is enabled only with non blank input while not sending`() {
        assertTrue(ChatUiState(input = "你好").canSend)
        assertFalse(ChatUiState(input = "   ").canSend)
        assertFalse(ChatUiState(input = "").canSend)
        assertFalse(ChatUiState(input = "你好", sending = true).canSend)
    }
}
