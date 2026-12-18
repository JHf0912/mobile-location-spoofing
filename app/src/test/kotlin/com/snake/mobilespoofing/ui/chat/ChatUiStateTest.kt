package com.snake.mobilespoofing.ui.chat

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatUiStateTest {

    private val attachment = ChatAttachment(
        id = "1",
        kind = ChatAttachmentKind.IMAGE,
        path = "/tmp/a.jpg",
        displayName = "a.jpg",
        mime = "image/jpeg",
        sizeBytes = 10L,
    )

    @Test
    fun `send is enabled only with non blank input while not sending`() {
        assertTrue(ChatUiState(input = "你好").canSend)
        assertFalse(ChatUiState(input = "   ").canSend)
        assertFalse(ChatUiState(input = "").canSend)
        assertFalse(ChatUiState(input = "你好", sending = true).canSend)
    }

    @Test
    fun `pending attachments also enable send`() {
        assertTrue(ChatUiState(input = "", pendingAttachments = listOf(attachment)).canSend)
        assertTrue(ChatUiState(input = "   ", pendingAttachments = listOf(attachment)).canSend)
        assertFalse(ChatUiState(input = "", pendingAttachments = listOf(attachment), sending = true).canSend)
    }
}
