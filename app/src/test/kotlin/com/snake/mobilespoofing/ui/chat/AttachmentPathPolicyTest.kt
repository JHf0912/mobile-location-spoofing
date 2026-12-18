package com.snake.mobilespoofing.ui.chat

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AttachmentPathPolicyTest {

    @Test
    fun `only paths under the chat attachments directory are allowed`() {
        val root = Files.createTempDirectory("chat-attachments-root").toFile()
        try {
            val child = File(root, "file.jpg")
            assertTrue(isAttachmentPathUnder(root, child.absolutePath))

            val traversal = File(root, "../outside.jpg")
            assertFalse(isAttachmentPathUnder(root, traversal.absolutePath))

            val sibling = File(root.parentFile, "${root.name}-other/file.jpg")
            assertFalse(isAttachmentPathUnder(root, sibling.absolutePath))

            assertFalse(isAttachmentPathUnder(root, root.absolutePath))
        } finally {
            root.deleteRecursively()
        }
    }
}
