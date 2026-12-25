package com.snake.mobilespoofing.ui.chat

import com.snake.mobilespoofing.ai.action.AppAiAction
import com.snake.mobilespoofing.core.data.ChatConversationEntity
import com.snake.mobilespoofing.core.data.ChatMessageEntity

/** `ChatMessageEntity.role` values. */
object ChatRole {
    const val USER = "USER"
    const val ASSISTANT = "ASSISTANT"
}

/** `ChatMessageEntity.kind` values. */
object ChatMessageKind {
    const val TEXT = "TEXT"
    const val SCENARIO_DRAFT = "SCENARIO_DRAFT"
}

/**
 * State of the AI chat tab. Held inside [com.snake.mobilespoofing.ui.MainUiState] so a tab switch
 * (or a configuration change) keeps the active conversation, draft input and error state.
 *
 * [conversations] and [messages] are mirrors of the Room flows; [activeConversationId] is null
 * while the welcome screen is showing a brand-new conversation that has not been written yet.
 */
data class ChatUiState(
    val conversations: List<ChatConversationEntity> = emptyList(),
    val activeConversationId: Long? = null,
    val messages: List<ChatMessageEntity> = emptyList(),
    val input: String = "",
    val sending: Boolean = false,
    /** Last chat failure, shown in an error bubble with a retry action. */
    val error: String? = null,
    /** The user text whose reply failed, so retry does not insert a duplicate user message. */
    val retryText: String? = null,
    /** Actions parsed from the last AI reply that need the user's 确认 before they run. */
    val pendingActions: List<AppAiAction> = emptyList(),
    /** Attachments waiting in the composer for the next message. */
    val pendingAttachments: List<ChatAttachment> = emptyList(),
    /** Last attachment policy / import error shown by the composer. */
    val attachmentError: String? = null,
    /**
     * Long-lived personal facts the AI has remembered across conversations, e.g. “用户喜欢喝奶茶”.
     * Stored only on this device and injected into later chats as a small profile block.
     */
    val memories: List<String> = emptyList(),
) {
    val canSend: Boolean get() = (input.isNotBlank() || pendingAttachments.isNotEmpty()) && !sending
}
