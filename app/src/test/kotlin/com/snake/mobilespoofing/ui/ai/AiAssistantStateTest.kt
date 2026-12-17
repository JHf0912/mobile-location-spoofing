package com.snake.mobilespoofing.ui.ai

import com.snake.mobilespoofing.core.model.SessionDegradedReason
import com.snake.mobilespoofing.core.model.SessionErrorReason
import com.snake.mobilespoofing.core.model.SessionState
import com.snake.mobilespoofing.ui.MainUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AiAssistantStateTest {

    @Test
    fun `snapshot takes the capability flags and the session phase from ui state`() {
        val ui = MainUiState(
            permissionGranted = true,
            canMock = false,
            batteryWhitelisted = true,
            notificationsGranted = false,
            session = SessionState.Idle,
        )

        val snapshot = buildDiagnosticsSnapshot(ui)

        assertEquals(true, snapshot.permissionGranted)
        assertEquals(false, snapshot.canMock)
        assertEquals(true, snapshot.batteryWhitelisted)
        assertEquals(false, snapshot.notificationsGranted)
        assertEquals("Idle", snapshot.sessionPhase)
        assertNull(snapshot.sessionReason)
        assertEquals(ui.canStartSession, snapshot.canStartSession)
    }

    @Test
    fun `snapshot carries the degraded reason name`() {
        val ui = MainUiState(
            session = SessionState.Degraded(
                sessionId = 1L,
                sessionEpochElapsedMs = 1000L,
                lastPointWgs84 = null,
                reason = SessionDegradedReason.PushRejected,
                consecutiveFailures = 2,
            ),
        )

        val snapshot = buildDiagnosticsSnapshot(ui)

        assertEquals("Degraded", snapshot.sessionPhase)
        assertEquals("PushRejected", snapshot.sessionReason)
    }

    @Test
    fun `snapshot carries the error reason name`() {
        val ui = MainUiState(
            session = SessionState.Error(sessionId = null, reason = SessionErrorReason.MockAppNotSelected),
        )

        val snapshot = buildDiagnosticsSnapshot(ui)

        assertEquals("Error", snapshot.sessionPhase)
        assertEquals("MockAppNotSelected", snapshot.sessionReason)
    }

    @Test
    fun `default ui state is the default assistant state`() {
        val state = AiAssistantUiState()

        assertEquals("", state.input)
        assertEquals(false, state.isLoading)
        assertEquals(null, state.draft)
        assertEquals(null, state.diagnosis)
        assertEquals(true, state.llmConfigured)
    }
}
