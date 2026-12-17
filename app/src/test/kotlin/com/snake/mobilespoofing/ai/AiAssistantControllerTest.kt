package com.snake.mobilespoofing.ai

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiAssistantControllerTest {

    private class FakeClient(private val reply: String) : LlmClient {
        override suspend fun complete(systemPrompt: String, userText: String): String = reply
    }

    private val validJson =
        """{"name":"AI单点","mode":"STATIC","waypoints":[{"lat":32.4698,"lng":119.9402}],"speedName":null,"endBehaviorName":null,"note":"n"}"""

    @Test
    fun `no client uses the offline parser`() = runTest {
        val outcome = AiAssistantController(null).generate("单点 32.4698,119.9402，步行")

        assertTrue(outcome.isSuccess)
        assertTrue(outcome.usedOffline)
        assertNull(outcome.error)
        assertEquals("STATIC", outcome.draft?.mode)
        assertEquals("WALKING", outcome.draft?.speedName)
        assertTrue(ScenarioValidator.isValid(outcome.draft!!))
    }

    @Test
    fun `offline parser without coordinates gives a helpful error`() = runTest {
        val outcome = AiAssistantController(null).generate("随便说点什么")

        assertNull(outcome.draft)
        assertNotNull(outcome.error)
        assertTrue(outcome.error.orEmpty().contains("离线解析"))
    }

    @Test
    fun `blank input is rejected`() = runTest {
        val outcome = AiAssistantController(null).generate("   ")

        assertNotNull(outcome.error)
        assertNull(outcome.draft)
    }

    @Test
    fun `client reply is parsed and validated`() = runTest {
        val outcome = AiAssistantController(FakeClient(validJson)).generate("whatever")

        assertTrue(outcome.isSuccess)
        assertFalse(outcome.usedOffline)
        assertEquals("AI单点", outcome.draft?.name)
    }

    @Test
    fun `client failure falls back to the offline parser with a warning`() = runTest {
        val client = object : LlmClient {
            override suspend fun complete(systemPrompt: String, userText: String): String =
                throw LlmException("boom")
        }

        val outcome = AiAssistantController(client).generate("单点 32.4698,119.9402，步行")

        assertTrue(outcome.isSuccess)
        assertTrue(outcome.usedOffline)
        assertTrue(outcome.warning.orEmpty().contains("离线"))
    }

    @Test
    fun `malformed client reply also falls back to the offline parser`() = runTest {
        val outcome = AiAssistantController(FakeClient("不是 JSON")).generate("路线 32.4698,119.9402 -> 32.4700,119.9410 骑行")

        assertTrue(outcome.isSuccess)
        assertTrue(outcome.usedOffline)
        assertEquals(2, outcome.draft?.waypoints?.size)
        assertEquals("CYCLING", outcome.draft?.speedName)
    }

    @Test
    fun `client reply that fails validation becomes an error`() = runTest {
        val bad = """{"name":"短路线","mode":"ROUTE","waypoints":[{"lat":32.4698,"lng":119.9402}],"speedName":"WALKING","endBehaviorName":"STOP"}"""

        val outcome = AiAssistantController(FakeClient(bad)).generate("一句话")

        assertNull(outcome.draft)
        assertNotNull(outcome.error)
        assertTrue(outcome.error.orEmpty().contains("校验"))
    }

    @Test
    fun `diagnose delegates to the shared diagnosis`() = runTest {
        val snapshot = DiagnosticsSnapshot(
            permissionGranted = true,
            canMock = true,
            batteryWhitelisted = true,
            notificationsGranted = true,
            sessionPhase = "Idle",
            sessionReason = null,
            canStartSession = true,
        )

        val result = AiAssistantController(null).diagnose(snapshot)

        assertEquals(AiDiagnosis.ruleBasedDiagnosis(snapshot), result)
    }
}
