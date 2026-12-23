package com.snake.mobilespoofing.social

import com.snake.mobilespoofing.net.longOrNull
import com.snake.mobilespoofing.net.longOrZero
import com.snake.mobilespoofing.net.stringOrEmpty
import com.snake.mobilespoofing.net.stringOrNull
import org.json.JSONObject

/**
 * The live social API's JSON shapes (HANDOVER.md §7), in one place.
 *
 * Snake_case JSON keys map to the camelCase fields of the DTOs, e.g. `sender_nickname` ->
 * [MessageDto.senderNickname], `created_at` -> [MessageDto.createdAt].
 */
object SocialJson {

    // ---- conversations ---------------------------------------------------------------------

    fun parseConversation(json: JSONObject): ConversationDto = ConversationDto(
        id = json.longOrZero("id"),
        type = json.stringOrEmpty("type"),
        name = json.stringOrEmpty("name"),
        lastContent = json.stringOrNull("last_content"),
        lastAt = json.longOrNull("last_at"),
        unread = json.longOrZero("unread").toInt(),
        lastReadId = json.longOrZero("last_read_id"),
        avatarUrl = json.stringOrEmpty("avatar_url"),
        lastKind = json.stringOrNull("last_kind"),
        remark = json.stringOrEmpty("remark"),
    )

    fun parseConversations(body: String?): List<ConversationDto> =
        parseArray(body, "conversations") { parseConversation(it) }

    // ---- messages ----------------------------------------------------------------------------

    fun parseMessage(json: JSONObject): MessageDto = MessageDto(
        id = json.longOrZero("id"),
        senderId = json.longOrZero("sender_id"),
        senderNickname = json.stringOrEmpty("sender_nickname"),
        kind = json.stringOrEmpty("kind").ifBlank { "text" },
        content = json.stringOrEmpty("content"),
        createdAt = json.longOrZero("created_at"),
        senderAvatarUrl = json.stringOrEmpty("sender_avatar_url"),
        senderRemark = json.stringOrEmpty("sender_remark"),
    )

    fun parseMessages(body: String?): List<MessageDto> =
        parseArray(body, "messages") { parseMessage(it) }

    /** `POST /api/conversations/{id}/messages` -> `{"id":123}`. */
    fun parseMessageId(body: String): Long = JSONObject(body).longOrZero("id")

    // ---- friends -----------------------------------------------------------------------------

    fun parseFriend(json: JSONObject): FriendDto = FriendDto(
        id = json.longOrZero("id"),
        nickname = json.stringOrEmpty("nickname"),
        userCode = json.stringOrEmpty("user_code"),
        avatarUrl = json.stringOrEmpty("avatar_url"),
        remark = json.stringOrEmpty("remark"),
    )

    fun parseFriends(body: String?): List<FriendDto> =
        parseArray(body, "friends") { parseFriend(it) }

    fun parseFriendRequest(json: JSONObject): FriendRequestDto = FriendRequestDto(
        id = json.longOrZero("id"),
        fromId = json.longOrZero("from_id"),
        fromNickname = json.stringOrEmpty("from_nickname"),
        createdAt = json.longOrZero("created_at"),
        fromUserCode = json.stringOrEmpty("from_user_code"),
        avatarUrl = json.stringOrEmpty("avatar_url"),
        remark = json.stringOrEmpty("remark"),
    )

    fun parseFriendRequests(body: String?): List<FriendRequestDto> =
        parseArray(body, "requests") { parseFriendRequest(it) }

    // ---- members -----------------------------------------------------------------------------

    fun parseMember(json: JSONObject): MemberDto = MemberDto(
        id = json.longOrZero("id"),
        nickname = json.stringOrEmpty("nickname"),
        role = json.stringOrEmpty("role").ifBlank { "member" },
        avatarUrl = json.stringOrEmpty("avatar_url"),
        remark = json.stringOrEmpty("remark"),
    )

    fun parseMembers(body: String?): List<MemberDto> =
        parseArray(body, "members") { parseMember(it) }

    // ---- users -------------------------------------------------------------------------------

    fun parseUser(json: JSONObject): UserDto = UserDto(
        id = json.longOrZero("id"),
        nickname = json.stringOrEmpty("nickname"),
        // `user_code` on the wire; tolerate camelCase and default to "" when absent/blank.
        userCode = json.stringOrEmpty("user_code").ifBlank { json.stringOrEmpty("userCode") }.trim(),
        avatarUrl = json.stringOrEmpty("avatar_url"),
        remark = json.stringOrEmpty("remark"),
    )

    fun parseUsers(body: String?): List<UserDto> =
        parseArray(body, "users") { parseUser(it) }

    // ---- acknowledgements --------------------------------------------------------------------

    /** `POST /api/conversations` -> `{"conversation_id":5,"type":"dm"}`. */
    fun parseConversationId(body: String): Long = JSONObject(body).longOrZero("conversation_id")

    /** `POST /api/media` -> `{"ok":true,"url":"/media/<32hex>.<ext>"}`. */
    fun parseMediaUrl(body: String): String = JSONObject(body).stringOrEmpty("url")

    /** `{"ok":true}` acknowledgements (add member, friend request, accept). */
    fun parseOk(body: String?): Boolean =
        if (body.isNullOrBlank()) false
        else runCatching { JSONObject(body).optBoolean("ok", false) }.getOrDefault(false)

    private fun <T> parseArray(body: String?, key: String, parse: (JSONObject) -> T): List<T> {
        if (body.isNullOrBlank()) return emptyList()
        val array = JSONObject(body).optJSONArray(key) ?: return emptyList()
        val out = ArrayList<T>(array.length())
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            out.add(parse(item))
        }
        return out
    }
}
