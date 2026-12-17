package com.snake.mobilespoofing.ui

import com.snake.mobilespoofing.core.model.SessionState

/** The outcome strings stored on `RunRecordEntity.outcome`. */
internal object RunOutcomes {
    const val STOPPED = "STOPPED"
    const val ERROR = "ERROR"
    const val COMPLETED = "COMPLETED"
}

/** One finished run, ready to be turned into a `RunRecordEntity`. */
internal data class RunRecordMoment(
    val startedAt: Long,
    val endedAt: Long,
    val durationMs: Long,
    val outcome: String,
)

/**
 * Turns the observed session phase stream into at most one run record per session.
 *
 * A record starts the first time the same session enters `Running`: a static session publishes
 * `Running` once, a route session republishes it on every moved tick, and `Degraded` interleaves
 * while the session is still alive, so only a session-id change opens a new start timestamps.
 *
 * The record closes when that session leaves the active cycle:
 *  - `Error` with the same session id → [RunOutcomes.ERROR];
 *  - `Idle` after a `Stopping` observation → [RunOutcomes.STOPPED] (the user stopped it);
 *  - `Idle` without `Stopping` → [RunOutcomes.COMPLETED] (the route ended on its own).
 *
 * After the record closes the session id is cleared, so a later `Idle` (or a duplicate terminal
 * emission) can never add the same run twice. Clock functions are injected so the logic is
 * testable without Android's `SystemClock`.
 */
internal class RunRecordTracker(
    private val nowWall: () -> Long,
    private val nowElapsed: () -> Long,
) {
    private var sessionId: Long? = null
    private var startedAt: Long = 0L
    private var startedElapsed: Long = 0L
    private var sawStopping: Boolean = false

    /** Feeds one observed phase. Returns the record when this phase ends a tracked session. */
    fun onSession(session: SessionState): RunRecordMoment? = when (session) {
        is SessionState.Running -> {
            if (sessionId != session.sessionId) {
                sessionId = session.sessionId
                startedAt = nowWall()
                startedElapsed = nowElapsed()
                sawStopping = false
            }
            null
        }

        is SessionState.Stopping -> {
            if (sessionId == session.sessionId) sawStopping = true
            null
        }

        SessionState.Idle -> finish(if (sawStopping) RunOutcomes.STOPPED else RunOutcomes.COMPLETED)

        is SessionState.Error ->
            if (sessionId != null && sessionId == session.sessionId) {
                finish(RunOutcomes.ERROR)
            } else {
                null
            }

        is SessionState.Starting, is SessionState.Degraded -> null
    }

    private fun finish(outcome: String): RunRecordMoment? {
        sessionId ?: return null
        sessionId = null
        val endedAt = nowWall()
        val endedElapsed = nowElapsed()
        return RunRecordMoment(
            startedAt = startedAt,
            endedAt = endedAt,
            durationMs = (endedElapsed - startedElapsed).coerceAtLeast(0L),
            outcome = outcome,
        )
    }
}
