package com.timewell.core

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.*

class DayScoringTest {
    private val zone = ZoneId.of("America/New_York")
    private val start = ZonedDateTime.of(2026, 3, 4, 10, 0, 0, 0, zone).toInstant().toEpochMilli()
    private val c = (CommitmentPolicy.create("c1", start, zone, null,
        AllowanceConfig(2 * HOUR_MS, mapOf("yt" to HOUR_MS)), emptySet(), emptySet()) as CommitResult.Ok).commitment
    private val date = LocalDate.of(2026, 3, 5)
    private val w = DayWindow.of(date, zone)

    private fun use(ms: Long) = listOf(UsageInterval("yt", w.startMs, w.startMs + ms))

    @Test fun sealingDayIsExcludedAndSixDaysCountAcrossDst() {
        val dates = DayScoring.countableDates(c, zone)
        assertEquals(6, dates.size)
        assertEquals(LocalDate.of(2026, 3, 5), dates.first())
        assertEquals(LocalDate.of(2026, 3, 10), dates.last())
    }

    @Test fun withinLimitsSucceeds() = assertTrue(DayScoring.score(c, date, use(59 * MINUTE_MS), zone, emptyList()).success)

    @Test fun smallOvershootIsForgiven() = assertTrue(DayScoring.score(c, date, use(HOUR_MS + MINUTE_MS), zone, emptyList()).success)

    @Test fun realOvershootFails() = assertFalse(DayScoring.score(c, date, use(70 * MINUTE_MS), zone, emptyList()).success)

    @Test fun dataGapMakesDayUnverified() {
        val gap = TimeGap(w.startMs + HOUR_MS, w.startMs + 2 * HOUR_MS)
        assertFalse(DayScoring.score(c, date, emptyList(), zone, listOf(gap)).verified)
        assertTrue(DayScoring.score(c, date, emptyList(), zone, listOf(TimeGap(w.endMs, w.endMs + HOUR_MS))).verified)
    }
}
