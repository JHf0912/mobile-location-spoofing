package com.snake.mobilespoofing.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatAttachmentPolicyTest {

    private fun attachment(size: Long = 1024L, name: String = "a.txt", mime: String = "text/plain") =
        ChatAttachment(
            id = "id-$name",
            kind = ChatAttachmentKind.FILE,
            path = "/tmp/$name",
            displayName = name,
            mime = mime,
            sizeBytes = size,
        )

    @Test
    fun `adding beyond the fifth attachment is rejected`() {
        val existing = (1..5).map { attachment() }

        assertEquals("最多5个附件", ChatAttachmentPolicy.validateAdd(existing, attachment()))
        assertNull(ChatAttachmentPolicy.validateAdd(existing.take(4), attachment()))
        assertEquals(5, ChatAttachmentPolicy.MAX_COUNT)
    }

    @Test
    fun `a file over twenty megabytes is rejected`() {
        assertEquals(20L * 1024 * 1024, ChatAttachmentPolicy.MAX_BYTES)
        assertEquals("单文件≤20MB", ChatAttachmentPolicy.validateAdd(emptyList(), attachment(size = ChatAttachmentPolicy.MAX_BYTES + 1)))
        assertNull(ChatAttachmentPolicy.validateAdd(emptyList(), attachment(size = ChatAttachmentPolicy.MAX_BYTES)))
    }

    @Test
    fun `text like is decided by mime or by extension`() {
        assertTrue(ChatAttachmentPolicy.isTextLike("notes.txt", "text/plain"))
        assertTrue(ChatAttachmentPolicy.isTextLike("data.json", "application/json"))
        assertTrue(ChatAttachmentPolicy.isTextLike("README.md", "application/octet-stream"))
        assertTrue(ChatAttachmentPolicy.isTextLike("notes", "TEXT/PLAIN; charset=utf-8"))
        assertFalse(ChatAttachmentPolicy.isTextLike("photo.jpg", "image/jpeg"))
        assertFalse(ChatAttachmentPolicy.isTextLike("archive.zip", "application/zip"))
        assertFalse(ChatAttachmentPolicy.isTextLike("blob", "application/octet-stream"))
    }
}
