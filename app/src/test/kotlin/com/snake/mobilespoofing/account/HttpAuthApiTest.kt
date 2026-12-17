package com.snake.mobilespoofing.account

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/** End-to-end (loopback HTTP) checks of [HttpAuthApi]'s paths, headers and payloads. */
class HttpAuthApiTest {

    private lateinit var server: HttpServer
    private lateinit var api: HttpAuthApi

    @Before
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.start()
        api = HttpAuthApi("http://127.0.0.1:${server.address.port}")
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
    fun `login posts nickname and pass then parses the session`() = runBlocking {
        var method = ""
        var path = ""
        var body = ""
        var contentType: String? = null
        server.createContext("/api/login") { ex ->
            method = ex.requestMethod
            path = ex.requestURI.path
            body = ex.requestBody.readBytes().toString(Charsets.UTF_8)
            contentType = ex.requestHeaders.getFirst("Content-Type")
            respond(ex, 200, """{"token":"tok1","user":{"id":7,"nickname":"alice"}}""")
        }

        val session = api.login("alice", "hunter2")

        assertEquals("POST", method)
        assertEquals("/api/login", path)
        assertEquals("alice", org.json.JSONObject(body).getString("nickname"))
        assertEquals("hunter2", org.json.JSONObject(body).getString("pass"))
        assertTrue(contentType?.startsWith("application/json") == true)
        assertEquals(AuthSession(token = "tok1", user = AuthUser(7, "alice")), session)
    }

    @Test
    fun `me sends the bearer token and reads the user_id shape`() = runBlocking {
        var authorization = ""
        server.createContext("/api/me") { ex ->
            authorization = ex.requestHeaders.getFirst("Authorization").orEmpty()
            respond(ex, 200, """{"user":{"session_id":3,"user_id":7,"nickname":"alice"}}""")
        }

        val user = api.me("tok-abc")

        assertEquals("Bearer tok-abc", authorization)
        assertEquals(AuthUser(id = 7, nickname = "alice"), user)
    }

    @Test
    fun `health reads ok and ts without a token`() = runBlocking {
        server.createContext("/health") { ex -> respond(ex, 200, """{"ok":true,"ts":1797524884}""") }

        assertEquals(ServerHealth(ok = true, ts = 1797524884), api.health())
    }

    @Test
    fun `logout posts with the bearer token`() = runBlocking {
        var authorization = ""
        server.createContext("/api/logout") { ex ->
            authorization = ex.requestHeaders.getFirst("Authorization").orEmpty()
            respond(ex, 200, """{"ok":true}""")
        }

        api.logout("tok-abc")

        assertEquals("Bearer tok-abc", authorization)
    }

    @Test
    fun `an error body becomes AuthApiException with the status and server message`() = runBlocking {
        server.createContext("/api/login") { ex -> respond(ex, 401, """{"error":"昵称或密码错误"}""") }

        try {
            api.login("alice", "wrong")
            fail("expected AuthApiException")
        } catch (e: AuthApiException) {
            assertEquals(401, e.status)
            assertEquals("昵称或密码错误", e.message)
        }
    }
}
