package com.timewell.core

sealed interface ReleaseState {
    /** No commitment is locked right now, so letting go costs nothing. */
    data object Immediate : ReleaseState
    /** A commitment is locked and no release has been requested. */
    data object CanRequest : ReleaseState
    data class Waiting(val readyAtMs: Long, val remainingMs: Long) : ReleaseState
    data object Ready : ReleaseState
}

/**
 * Releasing Device Owner mode is an emergency exit, not a convenience:
 * while a commitment is locked it needs a request, then a cooldown, then a confirmation.
 * Change [COOLDOWN_MS] to adjust the cost (0 makes it instant).
 */
object ReleasePolicy {
    const val COOLDOWN_MS = 24 * HOUR_MS

    fun state(lockedUntilMs: Long?, requestedAtMs: Long?, nowMs: Long): ReleaseState {
        if (lockedUntilMs == null || nowMs >= lockedUntilMs) return ReleaseState.Immediate
        if (requestedAtMs == null) return ReleaseState.CanRequest
        val readyAt = requestedAtMs + COOLDOWN_MS
        return if (nowMs >= readyAt) ReleaseState.Ready else ReleaseState.Waiting(readyAt, readyAt - nowMs)
    }
}
