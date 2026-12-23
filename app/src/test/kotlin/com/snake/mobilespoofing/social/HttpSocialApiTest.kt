package com.snake.mobilespoofing.social

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.net.URLDecoder
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/** End-to-end (loopback HTTP) checks of [HttpSocialApi]'s paths, headers and payloads. */
class HttpSocialApiTest {

    private lateinit var server: HttpServer
    private lateinit var api: HttpSocialApi

    @Before
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.start()
        api = HttpSocialApi("http://127.0.0.1:${server.address.port}")
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    private fun respond(exchange: HttpExchange, status: Int, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    @Test
    fun `listConversations sends the bearer token and parses the list`() = runBlocking {
        var authorization = ""
        server.createContext("/api/conversations") { ex ->
            authorization = ex.requestHeaders.getFirst("Authorization").orEmpty()
            respond(
                ex,
                200,
                """{"conversations":[{"id":1,"type":"dm","name":"bob","last_content":null,"last_at":null,"unread":0,"last_read_id":0}]}""",
            )
        }

        val list = api.listConversations("tok")

        assertEquals("Bearer tok", authorization)
        assertEquals(listOf(ConversationDto(1L, "dm", "bob", null, null, 0, 0L)), list)
    }

    @Test
    fun `listMessages passes after and limit in the query`() = runBlocking {
        var query = ""
        server.createContext("/api/conversations/9/messages") { ex ->
            query = ex.requestURI.query.orEmpty()
            respond(
                ex,
                200,
                """{"messages":[{"id":10,"sender_id":2,"sender_nickname":"bob","kind":"text","content":"你好","created_at":1797524884}]}""",
            )
        }

        val list = api.listMessages("tok", 9L, after = 5L, limit = 20)

        assertEquals("after=5&limit=20", query)
        assertEquals(MessageDto(10L, 2L, "bob", "text", "你好", 1797524884L), list.single())
    }

    @Test
    fun `sendMessage posts the content and returns the id`() = runBlocking {
        var body = ""
        server.createContext("/api/conversations/9/messages") { ex ->
            body = ex.requestBody.readBytes().toString(Charsets.UTF_8)
            respond(ex, 200, """{"id":77}""")
        }

        val id = api.sendMessage("tok", 9L, "你好")

        assertEquals(77L, id)
        assertEquals("你好", JSONObject(body).getString("content"))
    }

    @Test
    fun `createGroup posts a group name and members list`() = runBlocking {
        var body = ""
        server.createContext("/api/conversations") { ex ->
            body = ex.requestBody.readBytes().toString(Charsets.UTF_8)
            respond(ex, 200, """{"conversation_id":12,"type":"group"}""")
        }

        val id = api.createGroup("tok", "周末聚会", listOf("bob", "carol"))

        assertEquals(12L, id)
        val json = JSONObject(body)
        assertEquals("group", json.getString("type"))
        assertEquals("周末聚会", json.getString("name"))
        assertEquals(listOf("bob", "carol"), listOf(json.getJSONArray("members").getString(0), json.getJSONArray("members").getString(1)))
    }

    @Test
    fun `searchUsers url-encodes the q parameter and parses user_code`() = runBlocking {
        val rawQueries = mutableListOf<String>()
        val paths = mutableListOf<String>()
        server.createContext("/api/users/search") { ex ->
            paths += ex.requestURI.path
            rawQueries += ex.requestURI.rawQuery.orEmpty()
            respond(
                ex,
                200,
                """{"users":[{"id":4,"nickname":"小明","user_code":"u000004"}]}""",
            )
        }

        val users = api.searchUsers("tok", "小明")
        val byUserCode = api.searchUsers("tok", "u000004")

        assertEquals(listOf(UserDto(4L, "小明", "u000004")), users)
        assertEquals("u000004", users.single().userCode)
        assertEquals(listOf(UserDto(4L, "小明", "u000004")), byUserCode)
        assertEquals(listOf("/api/users/search", "/api/users/search"), paths)
        val encoded = rawQueries[0].removePrefix("q=")
        assertEquals("小明", URLDecoder.decode(encoded, "UTF-8"))
        assertTrue(rawQueries[0].startsWith("q="))
        assertEquals("q=u000004", rawQueries[1])
    }

    @Test
    fun `a 403 error body becomes SocialApiException with the status and message`() = runBlocking {
        server.createContext("/api/conversations/9/messages") { ex ->
            respond(ex, 403, """{"error":"不是该会话成员"}""")
        }

        try {
            api.listMessages("tok", 9L)
            fail("expected SocialApiException")
        } catch (e: SocialApiException) {
            assertEquals(403, e.status)
            assertEquals("不是该会话成员", e.message)
        }
    }

    @Test
    fun `listMembers calls the members path and parses roles`() = runBlocking {
        var path = ""
        server.createContext("/api/conversations/9/members") { ex ->
            path = ex.requestURI.path
            respond(
                ex,
                200,
                """{"conversation_id":9,"members":[{"id":1,"nickname":"bob","role":"owner","user_code":"u000001"}]}""",
            )
        }

        val members = api.listMembers("tok", 9L)

        assertEquals("/api/conversations/9/members", path)
        assertEquals(listOf(MemberDto(1L, "bob", "owner")), members)
    }

    @Test
    fun `leaveConversation posts to the leave path`() = runBlocking {
        var method = ""
        var path = ""
        server.createContext("/api/conversations/9/leave") { ex ->
            method = ex.requestMethod
            path = ex.requestURI.path
            respond(ex, 200, """{"ok":true}""")
        }

        api.leaveConversation("tok", 9L)

        assertEquals("POST", method)
        assertEquals("/api/conversations/9/leave", path)
    }

    @Test
    fun `uploadMedia posts base64 data and the request kind`() = runBlocking {
        var body = ""
        server.createContext("/api/media") { ex ->
            body = ex.requestBody.readBytes().toString(Charsets.UTF_8)
            respond(ex, 200, """{"ok":true,"url":"/media/abc.m4a"}""")
        }

        val url = api.uploadMedia("tok", byteArrayOf(1, 2, 3), "voice")

        assertEquals("/media/abc.m4a", url)
        val json = JSONObject(body)
        assertEquals("voice", json.getString("kind"))
        assertEquals("AQID", json.getString("data"))
    }

    @Test
    fun `setRemark posts user_id and remark to the friends remark path`() = runBlocking {
        var path = ""
        var method = ""
        var body = ""
        server.createContext("/api/friends/remark") { ex ->
            path = ex.requestURI.path
            method = ex.requestMethod
            body = ex.requestBody.readBytes().toString(Charsets.UTF_8)
            respond(ex, 200, """{"ok":true}""")
        }

        api.setRemark("tok", 12L, "老板")

        assertEquals("/api/friends/remark", path)
        assertEquals("POST", method)
        val json = JSONObject(body)
        assertEquals(12L, json.getLong("user_id"))
        assertEquals("老板", json.getString("remark"))
    }
}
