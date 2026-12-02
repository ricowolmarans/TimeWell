package com.timewell.app.data.repo

import com.timewell.app.data.prefs.PrefsStore
import com.timewell.app.data.usage.ClockProvider
import com.timewell.app.enforce.DeviceOwnerEnforcer
import com.timewell.app.enforce.ReleaseOutcome
import com.timewell.core.ReleasePolicy
import com.timewell.core.ReleaseState
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReleaseRepository @Inject constructor(
    private val commitments: CommitmentRepository,
    private val clock: ClockProvider,
    private val prefs: PrefsStore,
    private val owner: DeviceOwnerEnforcer,
) {
    suspend fun state(): ReleaseState =
        ReleasePolicy.state(commitments.latest()?.endMs, prefs.releaseRequestedAt(), clock.read().nowMs)

    suspend fun request() { if (state() is ReleaseState.CanRequest) prefs.setReleaseRequestedAt(clock.read().nowMs) }
    suspend fun cancel() = prefs.setReleaseRequestedAt(null)

    /** Only goes through when the policy says Immediate or Ready, so the UI can't skip the wait. */
    suspend fun release(): ReleaseOutcome {
        val s = state()
        if (s !is ReleaseState.Immediate && s !is ReleaseState.Ready) return ReleaseOutcome.Failed("Release isn't available yet.")
        val r = owner.release()
        if (r is ReleaseOutcome.Released) prefs.setReleaseRequestedAt(null)
        return r
    }
}
