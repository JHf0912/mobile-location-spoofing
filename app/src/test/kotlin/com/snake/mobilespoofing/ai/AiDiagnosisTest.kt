package com.snake.mobilespoofing.ai

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiDiagnosisTest {

    private fun ready(
        permissionGranted: Boolean = true,
        canMock: Boolean = true,
        batteryWhitelisted: Boolean = true,
        notificationsGranted: Boolean = true,
        sessionPhase: String = "Idle",
        sessionReason: String? = null,
        canStartSession: Boolean = true,
    ) = DiagnosticsSnapshot(
        permissionGranted = permissionGranted,
        canMock = canMock,
        batteryWhitelisted = batteryWhitelisted,
        notificationsGranted = notificationsGranted,
        sessionPhase = sessionPhase,
        sessionReason = sessionReason,
        canStartSession = canStartSession,
    )

    private fun DiagnosisResult.actionSet() = nextActions.map { it.second }.toSet()

    @Test
    fun `ready idle state is reported as ready with no action`() {
        val result = AiDiagnosis.ruleBasedDiagnosis(ready())

        assertTrue(result.summary.contains("可以开始"))
        assertTrue(result.nextActions.isEmpty())
        assertTrue(result.causes.isEmpty())
    }

    @Test
    fun `missing permission requests the permission`() {
        val result = AiDiagnosis.ruleBasedDiagnosis(ready(permissionGranted = false, canStartSession = false))

        assertTrue(DiagnosticAction.REQUEST_PERMISSIONS in result.actionSet())
        assertTrue(result.causes.any { it.contains("定位权限") })
        assertTrue(result.summary.contains("定位权限"))
    }

    @Test
    fun `missing mock app capability opens developer options`() {
        val result = AiDiagnosis.ruleBasedDiagnosis(ready(canMock = false, canStartSession = false))

        assertTrue(DiagnosticAction.OPEN_DEV_OPTIONS in result.actionSet())
        assertTrue(result.causes.any { it.contains("模拟位置信息应用") })
    }

    @Test
    fun `missing battery whitelist opens battery settings`() {
        val result = AiDiagnosis.ruleBasedDiagnosis(ready(batteryWhitelisted = false))

        assertTrue(DiagnosticAction.OPEN_BATTERY in result.actionSet())
        assertTrue(result.causes.any { it.contains("电池") })
    }

    @Test
    fun `missing notification permission opens notification settings`() {
        val result = AiDiagnosis.ruleBasedDiagnosis(ready(notificationsGranted = false))

        assertTrue(DiagnosticAction.OPEN_NOTIFICATION in result.actionSet())
        assertTrue(result.causes.any { it.contains("通知") })
    }

    @Test
    fun `error phase with PermissionDenied explains and asks for the permission`() {
        val result = AiDiagnosis.ruleBasedDiagnosis(
            ready(sessionPhase = "Error", sessionReason = "PermissionDenied", canStartSession = false),
        )

        assertTrue(result.summary.contains("报错"))
        assertTrue(result.causes.any { it.contains("定位权限") })
        assertTrue(DiagnosticAction.REQUEST_PERMISSIONS in result.actionSet())
    }

    @Test
    fun `error phase with MockAppNotSelected opens developer options`() {
        val result = AiDiagnosis.ruleBasedDiagnosis(
            ready(sessionPhase = "Error", sessionReason = "MockAppNotSelected", canStartSession = false),
        )

        assertTrue(DiagnosticAction.OPEN_DEV_OPTIONS in result.actionSet())
    }

    @Test
    fun `degraded phase explains its reason`() {
        val result = AiDiagnosis.ruleBasedDiagnosis(
            ready(sessionPhase = "Degraded", sessionReason = "PermissionRevoked", canStartSession = false),
        )

        assertTrue(result.summary.contains("降级"))
        assertTrue(result.causes.any { it.contains("权限") })
        assertTrue(DiagnosticAction.REQUEST_PERMISSIONS in result.actionSet())
    }

    @Test
    fun `accepts class-name style phase and qualified reason names`() {
        val result = AiDiagnosis.ruleBasedDiagnosis(
            ready(
                sessionPhase = "SessionState.Error",
                sessionReason = "SessionErrorReason.MockAppNotSelected",
                canStartSession = false,
            ),
        )

        assertTrue(DiagnosticAction.OPEN_DEV_OPTIONS in result.actionSet())
    }

    @Test
    fun `all setup good but no startable target mentions the missing coordinate`() {
        val result = AiDiagnosis.ruleBasedDiagnosis(ready(canStartSession = false))

        assertTrue(result.summary.contains("坐标") || result.summary.contains("路线"))
    }

    @Test
    fun `never suggests root hook or evasion`() {
        val result = AiDiagnosis.ruleBasedDiagnosis(
            ready(
                permissionGranted = false,
                canMock = false,
                batteryWhitelisted = false,
                notificationsGranted = false,
                sessionPhase = "Error",
                sessionReason = "Unknown",
                canStartSession = false,
            ),
        )
        val text = (listOf(result.summary) + result.causes + result.nextActions.map { it.first })
            .joinToString(" ")
            .lowercase()

        assertFalse(text.contains("root"))
        assertFalse(text.contains("hook"))
        assertFalse(text.contains("绕过"))
    }

    @Test
    fun `diagnose without a client returns the deterministic answer`() = runTest {
        val snapshot = ready(permissionGranted = false, canStartSession = false)

        val result = AiDiagnosis.diagnose(snapshot, null)

        assertEquals(AiDiagnosis.ruleBasedDiagnosis(snapshot), result)
    }

    @Test
    fun `diagnose uses the LLM json response when available`() = runTest {
        val client = object : LlmClient {
            override suspend fun complete(systemPrompt: String, userText: String): String =
                """{"summary":"模型总结","causes":["原因A"],"nextActions":[{"label":"去授权","action":"REQUEST_PERMISSIONS"}]}"""
        }

        val result = AiDiagnosis.diagnose(ready(), client)

        assertEquals("模型总结", result.summary)
        assertEquals(listOf("原因A"), result.causes)
        assertEquals(listOf("去授权" to DiagnosticAction.REQUEST_PERMISSIONS), result.nextActions)
    }

    @Test
    fun `diagnose falls back to rules when the LLM throws`() = runTest {
        val client = object : LlmClient {
            override suspend fun complete(systemPrompt: String, userText: String): String =
                throw LlmException("network down")
        }
        val snapshot = ready(canMock = false, canStartSession = false)

        val result = AiDiagnosis.diagnose(snapshot, client)

        assertEquals(AiDiagnosis.ruleBasedDiagnosis(snapshot), result)
    }

    @Test
    fun `diagnose falls back to rules when the LLM reply is not usable json`() = runTest {
        val client = object : LlmClient {
            override suspend fun complete(systemPrompt: String, userText: String): String = "抱歉，我无法回答"
        }
        val snapshot = ready(batteryWhitelisted = false)

        val result = AiDiagnosis.diagnose(snapshot, client)

        assertEquals(AiDiagnosis.ruleBasedDiagnosis(snapshot), result)
    }

    @Test
    fun `diagnose rejects unknown actions from the model`() {
        val result = AiDiagnosis.parseDiagnosisResponse(
            """{"summary":"s","causes":[],"nextActions":[{"label":"x","action":"DO_SOMETHING"}]}""",
        )

        assertEquals(DiagnosisResult("s", emptyList(), emptyList()), result)
    }
}
