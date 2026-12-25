package com.snake.mobilespoofing.ai.action

/**
 * One parsed assistant turn: the text to show the user plus the ordered actions to execute.
 *
 * [actions] is empty for a normal conversational reply; the UI should then just render [reply].
 * An empty [reply] is legal too (the plan is actions-only), though the prompt asks for both.
 */
data class AiPlan(
    val reply: String,
    val actions: List<AppAiAction> = emptyList(),
    /** Optional personal facts extracted from this turn and added to the local long-term memory. */
    val memories: List<String> = emptyList(),
)

/**
 * Exception-free outcome of [AiActionParser.parseResult].
 *
 * Exactly one of [plan] / [errors] carries meaning: a successful parse has a non-null [plan] and
 * no errors, a rejected reply has a null [plan] and at least one human-readable Chinese error.
 * The UI can show [errors] instead of guessing why nothing happened; tests use them to assert
 * rejection reasons.
 */
data class AiActionParseResult(
    val plan: AiPlan?,
    val errors: List<String> = emptyList(),
) {
    val isSuccess: Boolean get() = plan != null
}
