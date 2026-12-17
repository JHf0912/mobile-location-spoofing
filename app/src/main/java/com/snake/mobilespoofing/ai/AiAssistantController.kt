package com.snake.mobilespoofing.ai

import kotlinx.coroutines.CancellationException

/**
 * Result of one "生成场景" attempt.
 *
 * [draft] is set only when it passed [ScenarioValidator]. [usedOffline] tells the UI to show the
 * "离线规则解析" badge. [warning] is a non-fatal note (e.g. online call failed and the offline
 * parser took over); [error] means no usable draft was produced.
 */
data class AiGenerationOutcome(
    val draft: ScenarioDraft? = null,
    val error: String? = null,
    val warning: String? = null,
    val usedOffline: Boolean = false,
) {
    val isSuccess: Boolean get() = draft != null
}

/**
 * Orchestrates the AI assistant without any Compose dependency, so the whole flow (online first,
 * offline fallback, validation) can be tested from a ViewModel or plain coroutine test.
 *
 * - With a [LlmClient] (an API key is configured): ask the model, parse the reply, validate it.
 *   Any client exception or malformed reply falls back to [OfflineScenarioParser] if that finds a
 *   coordinate — with a [AiGenerationOutcome.warning] explaining the downgrade.
 * - Without a client (offline mode): only the deterministic keyword parser runs.
 */
class AiAssistantController(private val client: LlmClient?) {

    suspend fun generate(userText: String): AiGenerationOutcome {
        val text = userText.trim()
        if (text.isEmpty()) return AiGenerationOutcome(error = "请先描述想模拟的位置或路线。")

        if (client == null) return offlineOutcome(text)

        return try {
            val response = client.complete(
                systemPrompt = ScenarioPrompts.SYSTEM_PROMPT,
                userText = ScenarioPrompts.buildUserMessage(text),
            )
            val draft = ScenarioJsonParser.parse(response)
            val errors = ScenarioValidator.validate(draft)
            if (errors.isEmpty()) {
                AiGenerationOutcome(draft = draft)
            } else {
                AiGenerationOutcome(error = "AI 返回的场景未通过校验：\n" + bulletList(errors))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val fallback = offlineOutcome(text)
            if (fallback.draft != null) {
                fallback.copy(
                    warning = "在线 AI 解析失败，已使用离线解析：${e.message ?: e.javaClass.simpleName}",
                )
            } else {
                AiGenerationOutcome(
                    error = "在线 AI 解析失败：${e.message ?: e.javaClass.simpleName}。\n" +
                        "也可以不配置 LLM_API_KEY 使用离线解析：直接写出坐标，例如「单点 32.4698,119.9402，步行」。",
                )
            }
        }
    }

    suspend fun diagnose(snapshot: DiagnosticsSnapshot): DiagnosisResult =
        AiDiagnosis.diagnose(snapshot, client)

    private fun offlineOutcome(text: String): AiGenerationOutcome {
        val draft = OfflineScenarioParser.parse(text)
            ?: return AiGenerationOutcome(
                error = "离线解析没有找到坐标。${OfflineScenarioParser.NO_COORDINATE_MESSAGE}",
                usedOffline = true,
            )
        val errors = ScenarioValidator.validate(draft)
        return if (errors.isEmpty()) {
            AiGenerationOutcome(draft = draft, usedOffline = true)
        } else {
            AiGenerationOutcome(
                error = "离线解析结果未通过校验：\n" + bulletList(errors),
                usedOffline = true,
            )
        }
    }

    private fun bulletList(lines: List<String>): String = lines.joinToString("\n") { "· $it" }
}
