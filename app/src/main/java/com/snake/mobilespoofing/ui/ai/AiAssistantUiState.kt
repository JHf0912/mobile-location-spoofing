package com.snake.mobilespoofing.ui.ai

import com.snake.mobilespoofing.ai.DiagnosisResult
import com.snake.mobilespoofing.ai.ScenarioDraft

/**
 * All local state of [AiAssistantScreen]. Plain data so it can be unit-tested and copied freely;
 * the screen keeps one instance in a `remember { mutableStateOf(...) }` — no ViewModel needed.
 */
data class AiAssistantUiState(
    val input: String = "",
    val isLoading: Boolean = false,
    val draft: ScenarioDraft? = null,
    val error: String? = null,
    val warning: String? = null,
    val usedOffline: Boolean = false,
    val diagnosis: DiagnosisResult? = null,
    val isDiagnosing: Boolean = false,
    val diagnosisError: String? = null,
    val llmConfigured: Boolean = true,
)
