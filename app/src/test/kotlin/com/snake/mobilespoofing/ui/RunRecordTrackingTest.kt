package com.snake.mobilespoofing.ui

import com.snake.mobilespoofing.core.model.SessionDegradedReason
import com.snake.mobilespoofing.core.model.SessionErrorReason
import com.snake.mobilespoofing.core.model.SessionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RunRecordTrackingTest {

    private var wall = 1_000L
    private var elapsed = 5_000L
    private val tracker = RunRecordTracker(nowWall = { wall }, nowElapsed = { elapsed })

    private fun running(id: Long) = SessionState.Running(sessionId = id, sessionEpochElapsedMs = elapsed)

    @Test
    fun `a session that ends by itself is completed`() {
        assertNull(tracker.onSession(SessionState.Idle))
        assertNull(tracker.onSession(running(1L)))

        wall = 2_500L
        elapsed = 7_000L
        val moment = tracker.onSession(SessionState.Idle)

        assertEquals(1_000L, moment?.startedAt)
        assertEquals(2_500L, moment?.endedAt)
        assertEquals(2_000L, moment?.durationMs)
        assertEquals(RunOutcomes.COMPLETED, moment?.outcome)
    }

    @Test
    fun `a session the user stopped is stopped`() {
        tracker.onSession(running(1L))
        assertNull(tracker.onSession(SessionState.Stopping(sessionId = 1L, sessionEpochElapsedMs = elapsed)))

        wall = 2_000L
        elapsed = 6_000L
        assertEquals(RunOutcomes.STOPPED, tracker.onSession(SessionState.Idle)?.outcome)
    }

    @Test
    fun `a session that fails is an error`() {
        tracker.onSession(running(1L))

        val moment = tracker.onSession(
            SessionState.Error(sessionId = 1L, reason = SessionErrorReason.Unknown),
        )

        assertEquals(RunOutcomes.ERROR, moment?.outcome)
    }

    @Test
    fun `repeated running ticks do not reset the start`() {
        tracker.onSession(running(1L))
        val firstStart = 1_000L

        wall = 1_900L
        elapsed = 5_900L
        assertNull(tracker.onSession(running(1L)))
        assertNull(tracker.onSession(running(1L)))

        wall = 3_000L
        elapsed = 7_000L
        val moment = tracker.onSession(SessionState.Idle)
        assertEquals(firstStart, moment?.startedAt)
        assertEquals(2_000L, moment?.durationMs)
    }

    @Test
    fun `a duplicate idle does not add a second record`() {
        tracker.onSession(running(1L))
        tracker.onSession(SessionState.Idle)

        assertNull(tracker.onSession(SessionState.Idle))
        assertNull(tracker.onSession(SessionState.Idle))
    }

    @Test
    fun `degraded does not end the session`() {
        tracker.onSession(running(1L))
        assertNull(
            tracker.onSession(
                SessionState.Degraded(
                    sessionId = 1L,
                    sessionEpochElapsedMs = elapsed,
                    lastPointWgs84 = null,
                    reason = SessionDegradedReason.PushRejected,
                    consecutiveFailures = 1,
                ),
            ),
        )
        assertEquals(RunOutcomes.COMPLETED, tracker.onSession(SessionState.Idle)?.outcome)
    }

    @Test
    fun `an error for another session id is ignored`() {
        tracker.onSession(running(1L))

        assertNull(
            tracker.onSession(SessionState.Error(sessionId = 2L, reason = SessionErrorReason.Unknown)),
        )
        assertEquals(RunOutcomes.COMPLETED, tracker.onSession(SessionState.Idle)?.outcome)
    }

    @Test
    fun `an error before running never creates a record`() {
        assertNull(
            tracker.onSession(SessionState.Error(sessionId = 1L, reason = SessionErrorReason.Unknown)),
        )
        assertNull(tracker.onSession(SessionState.Idle))
    }
}
