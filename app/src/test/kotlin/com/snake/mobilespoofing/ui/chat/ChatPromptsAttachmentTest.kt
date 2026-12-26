package com.snake.mobilespoofing.ui.chat

import com.snake.mobilespoofing.core.data.ChatMessageEntity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatPromptsAttachmentTest {

    private val image = ChatAttachment(
        id = "img",
        kind = ChatAttachmentKind.IMAGE,
        path = "/tmp/cat.png",
        displayName = "cat.png",
        mime = "image/png",
        sizeBytes = 100L,
    )

    private val textFile = ChatAttachment(
        id = "txt",
        kind = ChatAttachmentKind.FILE,
        path = "/tmp/notes.txt",
        displayName = "notes.txt",
        mime = "text/plain",
        sizeBytes = 100L,
        textPreview = "第一行\n第二行",
    )

    private val binaryFile = ChatAttachment(
        id = "bin",
        kind = ChatAttachmentKind.FILE,
        path = "/tmp/a.zip",
        displayName = "a.zip",
        mime = "application/zip",
        sizeBytes = 100L,
    )

    private fun userMessage(content: String, attachments: List<ChatAttachment>) = ChatMessageEntity(
        id = 1L,
        conversationId = 1L,
        role = ChatRole.USER,
        content = content,
        kind = ChatMessageKind.TEXT,
        createdAt = 1L,
        attachmentsJson = ChatAttachmentCodec.encode(attachments),
    )

    @Test
    fun `image attachment adds an image marker to the user message`() {
        val prompt = ChatPrompts.buildUserMessage(listOf(userMessage("这是什么？", listOf(image))))

        assertTrue(prompt.contains("用户：这是什么？"))
        assertTrue(prompt.contains("[图片：cat.png]"))
    }

    @Test
    fun `text file attachment adds its preview after the file marker`() {
        val prompt = ChatPrompts.buildUserMessage(listOf(userMessage("总结一下", listOf(textFile))))

        assertTrue(prompt.contains("[文件：notes.txt]"))
        assertTrue(prompt.contains("文件内容节选：\n第一行\n第二行"))
    }

    @Test
    fun `binary file has no text preview section`() {
        val prompt = ChatPrompts.buildUserMessage(listOf(userMessage("看看这个", listOf(binaryFile))))

        assertTrue(prompt.contains("[文件：a.zip]"))
        assertFalse(prompt.contains("文件内容节选"))
    }

    @Test
    fun `multiple attachments are appended in order`() {
        val prompt = ChatPrompts.buildUserMessage(listOf(userMessage("两个都看", listOf(image, textFile))))

        val imageIndex = prompt.indexOf("[图片：cat.png]")
        val fileIndex = prompt.indexOf("[文件：notes.txt]")
        assertTrue(imageIndex >= 0)
        assertTrue(fileIndex > imageIndex)
    }

    @Test
    fun `pdf attachment uses the pdf info label not the file excerpt label`() {
        val pdf = ChatAttachment(
            id = "pdf",
            kind = ChatAttachmentKind.FILE,
            path = "/tmp/report.pdf",
            displayName = "report.pdf",
            mime = "application/pdf",
            sizeBytes = 100L,
            textPreview = "PDF 文档，共 3 页（正文按页转为图片）",
        )

        val context = ChatPrompts.attachmentContext(pdf)

        assertTrue(context.contains("[文件：report.pdf]"))
        assertTrue(context.contains("PDF 信息：\nPDF 文档，共 3 页"))
        assertFalse(context.contains("文件内容节选"))
    }
}
