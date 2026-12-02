package com.timewell.core

import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.*

class TrustedClockAndDayTest {
    private val anchor = ClockAnchor(wallMs = 1_000_000_000L, elapsedMs = 5_000L, bootId = "b1")

    @Test fun sameBootRewindIsIgnored() {
        val r = TrustedClock.read(anchor, wallNowMs = anchor.wallMs - 24 * HOUR_MS, elapsedNowMs = 5_000L + 10 * MINUTE_MS, bootId = "b1")
        assertEquals(anchor.wallMs + 10 * MINUTE_MS, r.nowMs)
        assertTrue(r.tamperSuspected)
    }

    @Test fun sameBootSmallDriftAccepted() {
        val wall = anchor.wallMs + 10 * MINUTE_MS + 30_000
        val r = TrustedClock.read(anchor, wall, 5_000L + 10 * MINUTE_MS, "b1")
        assertEquals(wall, r.nowMs)
        assertFalse(r.tamperSuspected)
    }

    @Test fun rebootNeverGoesBackwards() {
        val r = TrustedClock.read(anchor, anchor.wallMs - 3 * HOUR_MS, 1_000L, "b2")
        assertEquals(anchor.wallMs, r.nowMs)
        assertTrue(r.tamperSuspected)
    }

    @Test fun rebootForwardAccepted() {
        val r = TrustedClock.read(anchor, anchor.wallMs + HOUR_MS, 1_000L, "b2")
        assertEquals(anchor.wallMs + HOUR_MS, r.nowMs)
        assertFalse(r.tamperSuspected)
    }

    @Test fun firstReadTrustsWallClock() {
        assertEquals(42L, TrustedClock.read(null, 42L, 1L, "b1").nowMs)
    }

    @Test fun dstDayIs23Hours() {
        val ny = ZoneId.of("America/New_York")
        val w = DayWindow.of(LocalDate.of(2026, 3, 7), ny) // 06:00 Sat to 06:00 Sun spans the spring-forward
        assertEquals(23 * HOUR_MS, w.endMs - w.startMs)
    }

    @Test fun dayResetsAtSixAm() {
        val z = ZoneId.of("Africa/Johannesburg")
        fun at(h: Int, m: Int, d: Int = 5) = java.time.ZonedDateTime.of(2026, 3, d, h, m, 0, 0, z).toInstant().toEpochMilli()
        assertEquals(LocalDate.of(2026, 3, 4), DayWindow.containing(at(5, 59), z).date)  // still yesterday's allowance
        assertEquals(LocalDate.of(2026, 3, 5), DayWindow.containing(at(6, 0), z).date)   // fresh day
        assertEquals(LocalDate.of(2026, 3, 5), DayWindow.containing(at(23, 59), z).date)
        assertEquals(LocalDate.of(2026, 3, 5), DayWindow.containing(at(3, 0, 6), z).date) // 03:00 next morning
        assertEquals(24 * HOUR_MS, DayWindow.of(LocalDate.of(2026, 3, 5), z).let { it.endMs - it.startMs })
    }

    @Test fun lateNightUsageCountsAgainstTheSameDayBudget() {
        val z = ZoneId.of("Africa/Johannesburg")
        val w = DayWindow.of(LocalDate.of(2026, 3, 5), z)
        val twoAm = w.endMs - 4 * HOUR_MS // 02:00 the next calendar morning, still the same allowance day
        val cfg = AllowanceConfig(HOUR_MS, mapOf("a" to HOUR_MS))
        val ivs = listOf(UsageInterval("a", w.startMs, w.startMs + 30 * MINUTE_MS), UsageInterval("a", twoAm, twoAm + 30 * MINUTE_MS))
        val s = AllowanceEvaluator.evaluate(cfg, ivs, w.startMs, w.endMs, w.endMs)
        assertEquals(HOUR_MS, s.sharedUsedMs)
        assertTrue(s.allBlocked)
    }

    @Test fun timezoneChangeMovesTheWindow() {
        val t = 1_780_000_000_000L
        val a = DayWindow.containing(t, ZoneId.of("Africa/Johannesburg"))
        val b = DayWindow.containing(t, ZoneId.of("Pacific/Auckland"))
        assertNotEquals(a.startMs, b.startMs)
    }
}
