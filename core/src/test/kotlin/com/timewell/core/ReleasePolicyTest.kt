package com.timewell.core

import kotlin.test.*

class ReleasePolicyTest {
    private val lockedUntil = 10 * 24 * HOUR_MS

    @Test fun noCommitmentOrFinishedLockReleasesImmediately() {
        assertEquals(ReleaseState.Immediate, ReleasePolicy.state(null, null, 0))
        assertEquals(ReleaseState.Immediate, ReleasePolicy.state(lockedUntil, null, lockedUntil))
        assertEquals(ReleaseState.Immediate, ReleasePolicy.state(lockedUntil, 5, lockedUntil + 1))
    }
    @Test fun lockedNeedsARequestFirst() = assertEquals(ReleaseState.CanRequest, ReleasePolicy.state(lockedUntil, null, 1000))
    @Test fun cooldownCountsDown() {
        val s = ReleasePolicy.state(lockedUntil, 1000, 1000 + 2 * HOUR_MS) as ReleaseState.Waiting
        assertEquals(1000 + ReleasePolicy.COOLDOWN_MS, s.readyAtMs)
        assertEquals(ReleasePolicy.COOLDOWN_MS - 2 * HOUR_MS, s.remainingMs)
    }
    @Test fun readyExactlyAfterCooldown() {
        assertIs<ReleaseState.Waiting>(ReleasePolicy.state(lockedUntil, 1000, 1000 + ReleasePolicy.COOLDOWN_MS - 1))
        assertEquals(ReleaseState.Ready, ReleasePolicy.state(lockedUntil, 1000, 1000 + ReleasePolicy.COOLDOWN_MS))
    }
    @Test fun requestMadeBeforeLockEndsStillImmediateOnceLockEnds() {
        assertEquals(ReleaseState.Immediate, ReleasePolicy.state(lockedUntil, 1000, lockedUntil + HOUR_MS))
    }
}
