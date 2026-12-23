package com.snake.mobilespoofing.ui.social

import com.snake.mobilespoofing.social.ConversationDto
import com.snake.mobilespoofing.social.FriendDto
import com.snake.mobilespoofing.social.FriendRequestDto
import com.snake.mobilespoofing.social.MemberDto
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
    /** Live filter for the list (matches name / lastContent). */
    val conversationQuery: String = "",
    /** Conversation ids the user pinned (local preference, pinned ones sort first). */
    val pinnedConversationIds: Set<Long> = emptySet(),
    /** Conversation ids the user muted (no unread badge, shows 免打扰). */
    val mutedConversationIds: Set<Long> = emptySet(),

    // ChatRoomScreen
    val activeConversationId: Long? = null,
    val activeConversationName: String = "",
    /** "dm" or "group" (empty when no room is open). */
    val activeConversationType: String = "",
    val messages: List<MessageDto> = emptyList(),
    val messagesLoading: Boolean = false,
    val messagesLoadingOlder: Boolean = false,
    val messagesHasMore: Boolean = true,
    val messagesError: String? = null,
    val input: String = "",
    val sending: Boolean = false,
    /** The text of a failed send, kept so the composer can offer 发送失败，点击重试. */
    val sendFailedText: String? = null,
    /** The message the composer will quote when the next send goes out. */
    val replyTo: MessageDto? = null,
    /** message id -> translated text (from the LLM), shown under the bubble. */
    val translations: Map<Long, String> = emptyMap(),
    /** Message id currently being translated (null when idle). */
    val translatingId: Long? = null,
    /** Unread count the conversation had when it was opened (drives the 以下为未读 divider). */
    val unreadAtOpen: Int = 0,

    // Group members
    val members: List<MemberDto> = emptyList(),
    val membersLoading: Boolean = false,
    val membersError: String? = null,
    val showMembers: Boolean = false,

    // FriendsScreen
    val friends: List<FriendDto> = emptyList(),
    val friendRequests: List<FriendRequestDto> = emptyList(),
    val friendsLoading: Boolean = false,
    val friendsError: String? = null,
    val userQuery: String = "",
    val userResults: List<UserDto> = emptyList(),
    /**
     * The trimmed query [userResults] belongs to ("" when there are none). The UI must not render,
     * and must not let the user tap, results whose query is not the text currently in the box.
     */
    val userResultsQuery: String = "",
    /** Users already sent a friend request to in this session (drives the 已发送 state). */
    val sentFriendRequestIds: Set<Long> = emptySet(),
    val searching: Boolean = false,
    val searchError: String? = null,
    val actionMessage: String? = null,

    // 编辑资料（昵称 / 头像）
    val profileSaving: Boolean = false,
    val avatarUploading: Boolean = false,

    /** The contact whose 备注 dialog is open (null = closed). */
    val remarkTarget: FriendDto? = null,
    val remarkSaving: Boolean = false,
) {
    val isGroup: Boolean get() = activeConversationType == "group"

    /** Sum of unread counts; drives the 聊天 tab badge. */
    val totalUnread: Int get() = conversations.sumOf { it.unread }
}
