package com.snake.mobilespoofing.social

/**
 * One row of `GET /api/conversations` (HANDOVER.md §7).
 *
 * JSON is snake_case and maps to these camelCase fields. For a dm, [name] is the peer's nickname
 * (the server fills it; "私聊" is its last-resort fallback). [lastContent] / [lastAt] are null
 * until the conversation has a message. [lastReadId] is the caller's read cursor.
 */
data class ConversationDto(
    val id: Long,
    val type: String,
    val name: String,
    val lastContent: String? = null,
    val lastAt: Long? = null,
    val unread: Int = 0,
    val lastReadId: Long = 0,
    val avatarUrl: String = "",
    val lastKind: String? = null,
    /** The caller's remark for the peer (dm only; "" means none — the UI falls back to [name]). */
    val remark: String = "",
)

/**
 * One row of `GET /api/conversations/{id}/messages`. [kind] is text / image / voice / video / system.
 *
 * [senderRemark] is the caller's remark for the sender ("" when unset or for one's own messages);
 * the UI shows `senderRemark.ifBlank { senderNickname }`.
 */
data class MessageDto(
    val id: Long,
    val senderId: Long,
    val senderNickname: String,
    val kind: String = "text",
    val content: String,
    val createdAt: Long,
    val senderAvatarUrl: String = "",
    val senderRemark: String = "",
)

/** One row of `GET /api/friends`. */
data class FriendDto(
    val id: Long,
    val nickname: String,
    val userCode: String = "",
    val avatarUrl: String = "",
    /** The caller's remark for this friend ("" = none; display falls back to [nickname]). */
    val remark: String = "",
)

/**
 * One row of `GET /api/conversations/{id}/members`.
 *
 * [id] is the member's user id; [role] is `owner` / `admin` / `member` (defaults to `member`).
 */
data class MemberDto(
    val id: Long,
    val nickname: String,
    val role: String = "member",
    val avatarUrl: String = "",
    /** The caller's remark for this member (group members may carry one for friends). */
    val remark: String = "",
)

/** One row of `GET /api/friends/requests` (pending requests addressed to me). */
data class FriendRequestDto(
    val id: Long,
    val fromId: Long,
    val fromNickname: String,
    val createdAt: Long,
    val fromUserCode: String = "",
    val avatarUrl: String = "",
    /** The caller's remark for the requester, when they are already a contact. */
    val remark: String = "",
)

/**
 * One row of `GET /api/users/search`.
 *
 * [userCode] is the public, human-friendly ID (`user_code`, e.g. `u000007`); it is blank when an
 * older server omits it, in which case the UI falls back to the numeric [id].
 */
data class UserDto(
    val id: Long,
    val nickname: String,
    val userCode: String = "",
    val avatarUrl: String = "",
    /** The caller's remark for this user (set on online search results / existing friends). */
    val remark: String = "",
)

/**
 * A failed social API call.
 *
 * [status] is the HTTP status the server answered with (401 invalid token, 403 not a member,
 * 404 user not found, 409 already friends, ...). [message] is the server's `{"error":"..."}`
 * text when it sent one. Status 0 ([com.snake.mobilespoofing.net.HttpJson.STATUS_NETWORK_ERROR])
 * means no HTTP response was received at all.
 */
class SocialApiException(val status: Int, override val message: String) : Exception(message)

/** True when the server rejected the token (HTTP 401). */
val SocialApiException.isUnauthorized: Boolean get() = status == 401
