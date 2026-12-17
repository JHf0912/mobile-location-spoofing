package com.snake.mobilespoofing.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class ChatIntentRouterTest {

    @Test
    fun `route request with coordinates is a scenario request`() {
        assertEquals(
            ChatIntent.SCENARIO_REQUEST,
            ChatIntentRouter.classify("帮我生成从 32.4698,119.9402 到 32.4705,119.9415 的步行路线"),
        )
    }

    @Test
    fun `single point with coordinates is a scenario request`() {
        assertEquals(ChatIntent.SCENARIO_REQUEST, ChatIntentRouter.classify("单点 32.4698,119.9402，步行"))
        assertEquals(
            ChatIntent.SCENARIO_REQUEST,
            ChatIntentRouter.classify("路线：32.4698,119.9402 -> 32.4700,119.9410 -> 32.4705,119.9415，骑行，循环"),
        )
    }

    @Test
    fun `generation verb plus scenario noun is a scenario request even without coordinates`() {
        assertEquals(ChatIntent.SCENARIO_REQUEST, ChatIntentRouter.classify("帮我做一条跑步路线"))
        assertEquals(ChatIntent.SCENARIO_REQUEST, ChatIntentRouter.classify("帮我生成一个模拟场景"))
        assertEquals(ChatIntent.SCENARIO_REQUEST, ChatIntentRouter.classify("单点：南京大学仙林校区"))
    }

    @Test
    fun `questions about mock location are chat`() {
        assertEquals(ChatIntent.CHAT, ChatIntentRouter.classify("模拟定位为什么没生效？"))
        assertEquals(ChatIntent.CHAT, ChatIntentRouter.classify("怎么设置模拟位置应用？"))
        assertEquals(ChatIntent.CHAT, ChatIntentRouter.classify("今天天气怎么样？"))
        assertEquals(ChatIntent.CHAT, ChatIntentRouter.classify("什么是模拟定位？"))
    }

    @Test
    fun `free chat is not a scenario request`() {
        assertEquals(ChatIntent.CHAT, ChatIntentRouter.classify("你好"))
        assertEquals(ChatIntent.CHAT, ChatIntentRouter.classify("帮我写一首诗"))
        assertEquals(ChatIntent.CHAT, ChatIntentRouter.classify(""))
        assertEquals(ChatIntent.CHAT, ChatIntentRouter.classify("   "))
    }

    @Test
    fun `a why-question about coordinates stays chat`() {
        assertEquals(ChatIntent.CHAT, ChatIntentRouter.classify("32.4698,119.9402 为什么没生效？"))
        assertEquals(ChatIntent.CHAT, ChatIntentRouter.classify("这个坐标 32.4698,119.9402 可以用吗？"))
    }

    @Test
    fun `a direction request with coordinates is a scenario request`() {
        assertEquals(ChatIntent.SCENARIO_REQUEST, ChatIntentRouter.classify("把定位改到 32.4698,119.9402"))
    }
}
