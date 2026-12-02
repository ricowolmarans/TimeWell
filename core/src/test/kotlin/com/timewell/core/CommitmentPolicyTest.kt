package com.timewell.core

import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.*

class CommitmentPolicyTest {
    private val zone = ZoneId.of("America/New_York")
    private val cfg = AllowanceConfig(2 * HOUR_MS, mapOf("yt" to HOUR_MS, "ig" to 30 * MINUTE_MS))
    private val now = ZonedDateTime.of(2026, 3, 4, 10, 0, 0, 0, zone).toInstant().toEpochMilli()

    private fun make(current: Commitment? = null, at: Long = now, c: AllowanceConfig = cfg, ess: Set<String> = setOf("wa"), never: Set<String> = setOf("dialer")) =
        CommitmentPolicy.create("c1", at, zone, current, c, ess, never)

    @Test fun locksUntilTheSixAmResetSevenDaysOutAcrossDst() {
        val ok = make() as CommitResult.Ok
        val expected = ZonedDateTime.of(2026, 3, 11, 6, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(expected, ok.commitment.endMs)
        assertTrue(ok.commitment.essentials.containsAll(setOf("wa", "dialer")))
    }

    @Test fun sealingBeforeSixAmBelongsToThePreviousDay() {
        val threeAm = ZonedDateTime.of(2026, 3, 4, 3, 0, 0, 0, zone).toInstant().toEpochMilli()
        val ok = make(at = threeAm) as CommitResult.Ok
        val expected = ZonedDateTime.of(2026, 3, 10, 6, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(expected, ok.commitment.endMs)
    }

    @Test fun cannotReplaceWhileLocked() {
        val c = (make() as CommitResult.Ok).commitment
        val r = make(current = c, at = now + HOUR_MS) as CommitResult.Rejected
        assertTrue(r.errors.any { it is ConfigError.Locked })
    }

    @Test fun configWindowOpensAfterLockEnds() {
        val c = (make() as CommitResult.Ok).commitment
        assertIs<CommitmentPhase.Locked>(CommitmentPolicy.phase(c, c.endMs - 1))
        assertIs<CommitmentPhase.ConfigWindowOpen>(CommitmentPolicy.phase(c, c.endMs))
        assertIs<CommitResult.Ok>(make(current = c, at = c.endMs + 1))
    }

    @Test fun rejectsBadBudgets() {
        val r = make(c = AllowanceConfig(6 * HOUR_MS, mapOf("yt" to HOUR_MS))) as CommitResult.Rejected
        assertTrue(ConfigError.BudgetOutOfRange in r.errors)
    }

    @Test fun rejectsLimitAboveBudgetAndProtectedApps() {
        val r = make(c = AllowanceConfig(HOUR_MS, mapOf("yt" to 2 * HOUR_MS, "dialer" to 10 * MINUTE_MS, "wa" to 10 * MINUTE_MS))) as CommitResult.Rejected
        assertTrue(r.errors.any { it is ConfigError.LimitExceedsBudget })
        assertTrue(r.errors.any { it is ConfigError.ProtectedApp })
        assertTrue(r.errors.any { it is ConfigError.RestrictedIsEssential })
    }

    @Test fun rejectsEmptyRestrictions() {
        val r = make(c = AllowanceConfig(HOUR_MS, emptyMap())) as CommitResult.Rejected
        assertTrue(ConfigError.NoRestrictedApps in r.errors)
    }
}
