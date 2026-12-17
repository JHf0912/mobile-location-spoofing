package com.snake.mobilespoofing.ui.chat

import com.snake.mobilespoofing.core.data.ChatMessageEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatPromptsTest {

    private fun message(id: Long, role: String, content: String, kind: String = ChatMessageKind.TEXT) =
        ChatMessageEntity(
            id = id,
            conversationId = 1L,
            role = role,
            content = content,
            kind = kind,
            createdAt = id,
        )

    @Test
    fun `conversation title is the first twenty characters of the first message`() {
        val routeText = "帮我生成从 32.4698,119.9402 到 32.4705,119.9415 的步行路线"
        assertEquals(routeText.take(20), ChatPrompts.conversationTitle(routeText))
        assertEquals(20, ChatPrompts.conversationTitle("a".repeat(50)).length)
        assertEquals("hello world", ChatPrompts.conversationTitle("  hello \n  world  "))
    }

    @Test
    fun `buildUserMessage keeps only the last twenty messages`() {
        val history = (1..25).map { message(it.toLong(), ChatRole.USER, "message-$it") }
        val prompt = ChatPrompts.buildUserMessage(history)

        assertFalse(prompt.contains("message-1\n"))
        assertFalse(prompt.contains("message-5\n"))
        assertTrue(prompt.contains("message-6"))
        assertTrue(prompt.contains("message-25"))
    }

    @Test
    fun `buildUserMessage labels roles and collapses draft content`() {
        val prompt = ChatPrompts.buildUserMessage(
            listOf(
                message(1, ChatRole.USER, "帮我生成路线"),
                message(2, ChatRole.ASSISTANT, "{\"name\":\"x\"}", ChatMessageKind.SCENARIO_DRAFT),
                message(3, ChatRole.USER, "谢谢"),
            ),
        )

        assertTrue(prompt.contains("用户：帮我生成路线"))
        assertTrue(prompt.contains("助手：[已生成场景草稿]"))
        assertTrue(prompt.contains("用户：谢谢"))
        assertTrue(prompt.contains("请回答最后一条用户消息"))
    }

    @Test
    fun `normalizeReply unwraps the json reply and keeps plain text`() {
        assertEquals("你好", ChatPrompts.normalizeReply("{\"reply\":\"你好\"}"))
        assertEquals("plain answer", ChatPrompts.normalizeReply("  plain answer  "))
        assertEquals("from answer key", ChatPrompts.normalizeReply("{\"answer\":\"from answer key\"}"))
    }

    @Test
    fun `system prompt answers any question and knows mock location concepts`() {
        val prompt = ChatPrompts.SYSTEM_PROMPT

        assertTrue(prompt.contains("任何问题"))
        assertTrue(prompt.contains("模拟位置"))
        assertTrue(prompt.contains("权限"))
        assertTrue(prompt.contains("开发者选项"))
        assertTrue(prompt.contains("路线"))
        assertTrue(prompt.contains("\"reply\""))
    }

    @Test
    fun `input length limit is 500`() {
        assertEquals(500, ChatPrompts.MAX_INPUT_LENGTH)
        assertEquals(20, ChatPrompts.MAX_CONTEXT_MESSAGES)
        assertEquals(20, ChatPrompts.MAX_TITLE_LENGTH)
    }
}
