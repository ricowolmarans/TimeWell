package com.timewell.core

import kotlin.test.*

class AllowanceEvaluatorTest {
    private val day = 24 * HOUR_MS
    private fun iv(p: String, s: Long, e: Long) = UsageInterval(p, s, e)
    private fun eval(cfg: AllowanceConfig, ivs: List<UsageInterval>, now: Long = day) =
        AllowanceEvaluator.evaluate(cfg, ivs, 0, day, now)

    @Test fun individualLimitBlocksOnlyThatApp() {
        val cfg = AllowanceConfig(2 * HOUR_MS, mapOf("yt" to HOUR_MS, "ig" to 30 * MINUTE_MS))
        val s = eval(cfg, listOf(iv("yt", 0, HOUR_MS)))
        assertEquals(setOf("yt"), s.blocked.keys)
        assertEquals(BlockCause.APP_LIMIT, s.blocked.getValue("yt").cause)
        assertEquals(HOUR_MS, s.blocked.getValue("yt").reachedAtMs)
        assertFalse(s.allBlocked)
        assertEquals(HOUR_MS, s.sharedRemainingMs)
    }

    @Test fun sharedBudgetBlocksEverything() {
        val cfg = AllowanceConfig(HOUR_MS, mapOf("a" to 45 * MINUTE_MS, "b" to 45 * MINUTE_MS))
        val s = eval(cfg, listOf(iv("a", 0, 40 * MINUTE_MS), iv("b", 40 * MINUTE_MS, 80 * MINUTE_MS)))
        assertTrue(s.allBlocked)
        assertEquals(setOf("a", "b"), s.blocked.keys)
        assertTrue(s.blocked.values.all { it.cause == BlockCause.SHARED_BUDGET && it.reachedAtMs == HOUR_MS })
    }

    @Test fun earliestRestrictionWins() {
        val cfg = AllowanceConfig(2 * HOUR_MS, mapOf("a" to 30 * MINUTE_MS, "b" to 2 * HOUR_MS))
        val s = eval(cfg, listOf(iv("a", 0, 30 * MINUTE_MS), iv("b", 30 * MINUTE_MS, 150 * MINUTE_MS)))
        assertEquals(BlockCause.APP_LIMIT, s.blocked.getValue("a").cause)
        assertEquals(30 * MINUTE_MS, s.blocked.getValue("a").reachedAtMs)
        assertEquals(BlockCause.SHARED_BUDGET, s.blocked.getValue("b").cause)
        assertEquals(2 * HOUR_MS, s.blocked.getValue("b").reachedAtMs)
    }

    @Test fun simultaneousUsageIsNotDoubleCounted() {
        val cfg = AllowanceConfig(2 * HOUR_MS, mapOf("a" to 2 * HOUR_MS, "b" to 2 * HOUR_MS))
        val s = eval(cfg, listOf(iv("a", 0, HOUR_MS), iv("b", 30 * MINUTE_MS, 90 * MINUTE_MS)))
        assertEquals(90 * MINUTE_MS, s.sharedUsedMs)
        assertTrue(s.blocked.isEmpty())
    }

    @Test fun essentialAppsNeverCount() {
        val cfg = AllowanceConfig(HOUR_MS, mapOf("a" to HOUR_MS))
        val s = eval(cfg, listOf(iv("whatsapp", 0, 5 * HOUR_MS)))
        assertEquals(0, s.sharedUsedMs)
        assertTrue(s.blocked.isEmpty())
    }

    @Test fun usagePastMidnightSplitsAcrossDays() {
        val cfg = AllowanceConfig(HOUR_MS, mapOf("a" to HOUR_MS))
        val ivs = listOf(iv("a", 23 * HOUR_MS, 25 * HOUR_MS))
        val d1 = AllowanceEvaluator.evaluate(cfg, ivs, 0, day, 2 * day)
        val d2 = AllowanceEvaluator.evaluate(cfg, ivs, day, 2 * day, 2 * day)
        assertEquals(HOUR_MS, d1.sharedUsedMs)
        assertEquals(HOUR_MS, d2.sharedUsedMs)
    }

    @Test fun openIntervalsAreClippedToNow() {
        val cfg = AllowanceConfig(HOUR_MS, mapOf("a" to HOUR_MS))
        val s = eval(cfg, listOf(iv("a", 0, 10 * HOUR_MS)), now = 20 * MINUTE_MS)
        assertEquals(20 * MINUTE_MS, s.sharedUsedMs)
        assertTrue(s.blocked.isEmpty())
    }

    @Test fun noRollover_freshDayStartsEmpty() {
        val cfg = AllowanceConfig(HOUR_MS, mapOf("a" to HOUR_MS))
        val s = AllowanceEvaluator.evaluate(cfg, listOf(iv("a", 0, 10 * MINUTE_MS)), day, 2 * day, day + HOUR_MS)
        assertEquals(0, s.sharedUsedMs)
        assertEquals(HOUR_MS, s.sharedRemainingMs)
    }
}
