package com.snake.mobilespoofing.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatAttachmentCodecTest {

    private val image = ChatAttachment(
        id = "1",
        kind = ChatAttachmentKind.IMAGE,
        path = "/data/user/0/app/files/chat_attachments/a.jpg",
        displayName = "a.jpg",
        mime = "image/jpeg",
        sizeBytes = 1234L,
    )

    private val file = ChatAttachment(
        id = "2",
        kind = ChatAttachmentKind.FILE,
        path = "/data/user/0/app/files/chat_attachments/b.txt",
        displayName = "b.txt",
        mime = "text/plain",
        sizeBytes = 42L,
        textPreview = "hello world",
    )

    @Test
    fun `encode then decode is a round trip`() {
        val encoded = ChatAttachmentCodec.encode(listOf(image, file))

        assertEquals(listOf(image, file), ChatAttachmentCodec.decode(encoded))
    }

    @Test
    fun `decode null blank or malformed is empty`() {
        assertEquals(emptyList<ChatAttachment>(), ChatAttachmentCodec.decode(null))
        assertEquals(emptyList<ChatAttachment>(), ChatAttachmentCodec.decode(""))
        assertEquals(emptyList<ChatAttachment>(), ChatAttachmentCodec.decode("   "))
        assertEquals(emptyList<ChatAttachment>(), ChatAttachmentCodec.decode("not json"))
        assertEquals(emptyList<ChatAttachment>(), ChatAttachmentCodec.decode("{}"))
        assertEquals(emptyList<ChatAttachment>(), ChatAttachmentCodec.decode("[{\"id\":\"x\"}]"))
        assertEquals(
            emptyList<ChatAttachment>(),
            ChatAttachmentCodec.decode(
                "[{\"id\":\"x\",\"kind\":\"BOGUS\",\"path\":\"/p\",\"displayName\":\"n\",\"mime\":\"\",\"sizeBytes\":1}]",
            ),
        )
    }

    @Test
    fun `textPreview is optional and empty list encodes as an array`() {
        val decodedImage = ChatAttachmentCodec.decode(ChatAttachmentCodec.encode(listOf(image))).single()
        assertNull(decodedImage.textPreview)

        assertTrue(ChatAttachmentCodec.encode(emptyList()) == "[]")
        assertTrue(ChatAttachmentCodec.decode("[]").isEmpty())
    }
}
