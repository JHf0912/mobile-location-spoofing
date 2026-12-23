package com.snake.mobilespoofing.social

import com.snake.mobilespoofing.BuildConfig
import com.snake.mobilespoofing.net.HttpJson
import com.snake.mobilespoofing.net.httpCall
import java.net.URLEncoder
import java.util.Base64
import org.json.JSONArray
import org.json.JSONObject

/**
 * The live social API's HTTP contract (`https://mobile.uhbijn.icu`, HANDOVER.md §7).
 *
 * Every method takes the bearer [token] as its first argument and throws [SocialApiException]
 * carrying the HTTP status and the server's `{"error":"..."}` message. Status 0
 * ([HttpJson.STATUS_NETWORK_ERROR]) means no HTTP response was received.
 */
interface SocialApi {

    /** GET /api/conversations -> `{conversations:[...]}`. */
    suspend fun listConversations(token: String): List<ConversationDto>

    /** GET /api/conversations/{id}/messages?after=&limit= -> `{messages:[...]}` (advances last_read_id). */
    suspend fun listMessages(
        token: String,
        conversationId: Long,
        after: Long = 0,
        limit: Int = 50,
        before: Long? = null,
    ): List<MessageDto>

    /** POST /api/conversations/{id}/messages `{content,kind}` -> `{id}`; kind is text/system/image. */
    suspend fun sendMessage(token: String, conversationId: Long, content: String, kind: String = "text"): Long

    /**
     * POST /api/media `{data:base64,kind}` -> `{url}`. Uploads one chat image (JPG/PNG/WebP, ≤5 MB).
     * [kind] is `image`; kept as a separate method for call-site clarity.
     */
    suspend fun uploadImage(token: String, imageBytes: ByteArray): String

    /**
     * POST /api/media `{data:base64,kind}` -> `{url}`; [kind] is `image` / `voice` / `video`.
     * The server rejects payloads over 5 MB, so the caller must compress first.
     */
    suspend fun uploadMedia(token: String, bytes: ByteArray, kind: String): String

    /** POST /api/conversations `{type:"dm",nickname}` -> `{conversation_id,type}`; returns the conversation id. */
    suspend fun createDm(token: String, nickname: String): Long

    /** POST /api/conversations `{type:"group",name,members:[昵称...]}` -> `{conversation_id,type}`. */
    suspend fun createGroup(token: String, name: String, members: List<String>): Long

    /** POST /api/conversations/{id}/members `{nickname}` (owner/admin only) -> `{ok:true}`. */
    suspend fun addMember(token: String, conversationId: Long, nickname: String)

    /** GET /api/conversations/{id}/members -> `{conversation_id,members:[{id,nickname,role}]}` (403 if not a member). */
    suspend fun listMembers(token: String, conversationId: Long): List<MemberDto>

    /** POST /api/conversations/{id}/leave -> `{ok:true}`. */
    suspend fun leaveConversation(token: String, conversationId: Long)

    /**
     * GET /api/users/search?q= -> `{users:[{id,nickname,user_code}]}` (max 20, excludes self).
     * The server matches nickname OR `user_code` OR exact numeric id.
     */
    suspend fun searchUsers(token: String, q: String): List<UserDto>

    /** GET /api/friends/requests -> `{requests:[{id,from_id,from_nickname,created_at}]}`. */
    suspend fun listFriendRequests(token: String): List<FriendRequestDto>

    /** POST /api/friends/request `{nickname}` -> `{ok:true}`. */
    suspend fun sendFriendRequest(token: String, nickname: String)

    /** POST /api/friends/accept `{request_id}` -> `{ok:true}`. */
    suspend fun acceptFriendRequest(token: String, requestId: Long)

    /** GET /api/friends -> `{friends:[{id,nickname}]}`. */
    suspend fun listFriends(token: String): List<FriendDto>

    /** POST /api/friends/remark `{user_id,remark}` -> `{ok:true}`; a blank remark clears it. */
    suspend fun setRemark(token: String, userId: Long, remark: String)
}

/**
 * [SocialApi] over `HttpURLConnection` + `org.json`, sharing [httpCall] with the auth client.
 * Blocking work runs on `Dispatchers.IO`; both timeouts are 10 s.
 */
class HttpSocialApi(
    private val baseUrl: String = BuildConfig.API_BASE_URL,
) : SocialApi {

    override suspend fun listConversations(token: String): List<ConversationDto> =
        call("GET", "/api/conversations", token) { SocialJson.parseConversations(it) }

    override suspend fun listMessages(
        token: String,
        conversationId: Long,
        after: Long,
        limit: Int,
        before: Long?,
    ): List<MessageDto> =
        call(
            "GET",
            "/api/conversations/$conversationId/messages?after=$after&limit=$limit" +
                if (before != null) "&before=$before" else "",
            token,
        ) { SocialJson.parseMessages(it) }

    override suspend fun sendMessage(
        token: String,
        conversationId: Long,
        content: String,
        kind: String,
    ): Long =
        call(
            "POST",
            "/api/conversations/$conversationId/messages",
            token,
            JSONObject().apply {
                put("content", content)
                put("kind", kind)
            },
        ) { SocialJson.parseMessageId(it) }

    override suspend fun uploadImage(token: String, imageBytes: ByteArray): String =
        uploadMedia(token, imageBytes, kind = "image")

    override suspend fun uploadMedia(token: String, bytes: ByteArray, kind: String): String =
        call(
            "POST",
            "/api/media",
            token,
            JSONObject().apply {
                put("data", Base64.getEncoder().encodeToString(bytes))
                put("kind", kind)
            },
            timeoutMs = HttpJson.UPLOAD_TIMEOUT_MS,
        ) { SocialJson.parseMediaUrl(it) }

    override suspend fun createDm(token: String, nickname: String): Long =
        call(
            "POST",
            "/api/conversations",
            token,
            JSONObject().apply {
                put("type", "dm")
                put("nickname", nickname)
            },
        ) { SocialJson.parseConversationId(it) }

    override suspend fun createGroup(token: String, name: String, members: List<String>): Long =
        call(
            "POST",
            "/api/conversations",
            token,
            JSONObject().apply {
                put("type", "group")
                put("name", name)
                put("members", JSONArray(members))
            },
        ) { SocialJson.parseConversationId(it) }

    override suspend fun addMember(token: String, conversationId: Long, nickname: String) {
        call(
            "POST",
            "/api/conversations/$conversationId/members",
            token,
            JSONObject().put("nickname", nickname),
        ) { SocialJson.parseOk(it) }
    }

    override suspend fun listMembers(token: String, conversationId: Long): List<MemberDto> =
        call("GET", "/api/conversations/$conversationId/members", token) {
            SocialJson.parseMembers(it)
        }

    override suspend fun leaveConversation(token: String, conversationId: Long) {
        call(
            "POST",
            "/api/conversations/$conversationId/leave",
            token,
            JSONObject(),
        ) { SocialJson.parseOk(it) }
    }

    override suspend fun searchUsers(token: String, q: String): List<UserDto> =
        call("GET", "/api/users/search?q=" + URLEncoder.encode(q, "UTF-8"), token) {
            SocialJson.parseUsers(it)
        }

    override suspend fun listFriendRequests(token: String): List<FriendRequestDto> =
        call("GET", "/api/friends/requests", token) { SocialJson.parseFriendRequests(it) }

    override suspend fun sendFriendRequest(token: String, nickname: String) {
        call("POST", "/api/friends/request", token, JSONObject().put("nickname", nickname)) {
            SocialJson.parseOk(it)
        }
    }

    override suspend fun acceptFriendRequest(token: String, requestId: Long) {
        call("POST", "/api/friends/accept", token, JSONObject().put("request_id", requestId)) {
            SocialJson.parseOk(it)
        }
    }

    override suspend fun listFriends(token: String): List<FriendDto> =
        call("GET", "/api/friends", token) { SocialJson.parseFriends(it) }

    override suspend fun setRemark(token: String, userId: Long, remark: String) {
        call(
            "POST",
            "/api/friends/remark",
            token,
            JSONObject().apply {
                put("user_id", userId)
                put("remark", remark)
            },
        ) { SocialJson.parseOk(it) }
    }

    private suspend fun <T> call(
        method: String,
        path: String,
        token: String,
        body: JSONObject? = null,
        timeoutMs: Int = HttpJson.TIMEOUT_MS,
        parse: (String) -> T,
    ): T = httpCall(
        method = method,
        url = baseUrl.trim().trimEnd('/') + path,
        headers = mapOf("Authorization" to HttpJson.bearer(token)),
        body = body?.toString(),
        timeoutMs = timeoutMs,
        onError = { status, message -> SocialApiException(status, message) },
        parse = parse,
    )
}
