package com.snake.mobilespoofing.ui.chat

import com.snake.mobilespoofing.ai.action.AppAiAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiActionConfirmationTest {

    @Test
    fun `recognises confirm words`() {
        listOf("确认", "确定", "确认执行", "好", "yes", "OK").forEach { text ->
            assertEquals("expected CONFIRM for $text", AiActionConfirmationDecision.CONFIRM, AiActionConfirmation.classify(text))
        }
    }

    @Test
    fun `recognises cancel words`() {
        listOf("取消", "不", "算了", "cancel", "no").forEach { text ->
            assertEquals("expected CANCEL for $text", AiActionConfirmationDecision.CANCEL, AiActionConfirmation.classify(text))
        }
    }

    @Test
    fun `ordinary text is not a confirmation answer`() {
        assertNull(AiActionConfirmation.classify("打开聊天"))
        assertNull(AiActionConfirmation.classify("今天天气怎么样"))
        assertNull(AiActionConfirmation.classify(""))
    }

    @Test
    fun `prompt lists the confirmation sentence for confirmation-required actions`() {
        val prompt = AiActionConfirmation.prompt(listOf(AppAiAction.ClearRoute, AppAiAction.Logout))
        assertTrue(prompt.startsWith("确认执行吗？"))
        assertTrue(prompt.contains("清空"))
        assertTrue(prompt.contains("退出登录"))
    }
}
