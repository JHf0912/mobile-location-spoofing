package com.snake.mobilespoofing.ui.social

import com.snake.mobilespoofing.social.ConversationDto
import com.snake.mobilespoofing.social.FriendDto
import com.snake.mobilespoofing.social.FriendRequestDto
import com.snake.mobilespoofing.social.MessageDto
import com.snake.mobilespoofing.social.UserDto

/**
 * State of the 「聊天」 tab (conversations, the open room, friends and the friend search).
 *
 * Held in [com.snake.mobilespoofing.ui.MainUiState] so a tab switch keeps the screen. Nothing
 * here is written to Room: the live social server is the only source of truth.
 */
data class SocialUiState(
    // ChatListScreen
    val conversations: List<ConversationDto> = emptyList(),
    val conversationsLoading: Boolean = false,
    val conversationsError: String? = null,
    val conversationsLoaded: Boolean = false,

    // ChatRoomScreen
    val activeConversationId: Long? = null,
    val activeConversationName: String = "",
    /** "dm" or "group" (empty when no room is open). */
    val activeConversationType: String = "",
    val messages: List<MessageDto> = emptyList(),
    val messagesLoading: Boolean = false,
    val messagesError: String? = null,
    val input: String = "",
    val sending: Boolean = false,

    // FriendsScreen
    val friends: List<FriendDto> = emptyList(),
    val friendRequests: List<FriendRequestDto> = emptyList(),
    val friendsLoading: Boolean = false,
    val friendsError: String? = null,
    val userQuery: String = "",
    val userResults: List<UserDto> = emptyList(),
    val searching: Boolean = false,
    val searchError: String? = null,
    val actionMessage: String? = null,
) {
    val isGroup: Boolean get() = activeConversationType == "group"
}
