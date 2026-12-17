package com.snake.mobilespoofing.ui.chat

/** What the chat tab should do with a user message. */
enum class ChatIntent {
    /** General Q&A: answer through the LLM chat prompt. */
    CHAT,

    /** A request to build a mock-location scenario: route through AiAssistantController. */
    SCENARIO_REQUEST,
}

/**
 * Decides whether a chat message asks to generate a simulation scenario.
 *
 * Pure and deterministic so it can be unit-tested. The heuristic is deliberately conservative:
 * a message with coordinates is a scenario request unless it is phrased as a question; without
 * coordinates the message must contain both a generation verb and a scenario noun (or be a
 * "路线：..." / "单点 ..." shorthand). Everything else is a normal chat question.
 */
object ChatIntentRouter {

    private val COORDINATE = Regex("""-?\d{1,3}\.\d{2,}""")
    private val COORDINATE_PAIR = Regex("""-?\d{1,3}(?:\.\d+)?\s*[,，]\s*-?\d{1,3}(?:\.\d+)?""")

    private val QUESTION_HINTS = listOf(
        "为什么", "为啥", "怎么", "如何", "什么", "哪里", "哪儿", "是否",
        "能不能", "可不可以", "有没有", "吗", "？", "?",
    )

    private val GENERATION_VERBS = listOf(
        "生成", "帮我", "帮忙", "做一条", "做一个", "创建", "规划", "设计",
        "来一条", "来一个", "设置一个", "搞一个", "弄一条", "改到", "定位到",
    )

    private val SCENARIO_NOUNS = listOf(
        "路线", "单点", "途经点", "路径", "场景", "模拟点", "定位点", "坐标点",
    )

    fun classify(text: String): ChatIntent {
        val value = text.trim()
        if (value.isEmpty()) return ChatIntent.CHAT

        val hasCoords = COORDINATE.containsMatchIn(value) || COORDINATE_PAIR.containsMatchIn(value)
        if (hasCoords) {
            // "32.4698,119.9402 为什么没生效？" is a question about a point, not a generation request.
            if (hasQuestionWord(value) && !hasGenerationVerb(value)) return ChatIntent.CHAT
            return ChatIntent.SCENARIO_REQUEST
        }

        if (hasGenerationVerb(value) && hasScenarioNoun(value)) return ChatIntent.SCENARIO_REQUEST

        // Shorthand forms such as "单点：南京大学" or "路线：..." are scenario descriptions.
        if (SCENARIO_NOUNS.any { value.startsWith(it) }) return ChatIntent.SCENARIO_REQUEST

        return ChatIntent.CHAT
    }

    private fun hasQuestionWord(text: String): Boolean = QUESTION_HINTS.any { text.contains(it) }

    private fun hasGenerationVerb(text: String): Boolean = GENERATION_VERBS.any { text.contains(it) }

    private fun hasScenarioNoun(text: String): Boolean = SCENARIO_NOUNS.any { text.contains(it) }
}
