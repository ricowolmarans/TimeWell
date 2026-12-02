package com.timewell.core

import java.time.ZoneId

data class WeekReport(
    val commitmentId: String,
    val startMs: Long,
    val endMs: Long,
    val totalMs: Long,
    val avgDailyMs: Long?,
    val topApps: List<AppStat>,
    val daysWithinLimits: Int,
    val daysCounted: Int,
    val daysWithoutData: Int,
)

object Ceremony {
    fun build(c: Commitment, intervals: List<UsageInterval>, results: List<DayResult>, zone: ZoneId, gaps: List<TimeGap>, firstDataMs: Long): WeekReport {
        val dates = DayScoring.countableDates(c, zone)
        val perDay = Stats.perDay(intervals, dates, zone, gaps, firstDataMs)
        val within = results.count { it.commitmentId == c.id && it.verified && it.success }
        return WeekReport(
            c.id, c.startMs, c.endMs,
            Stats.total(intervals, c.startMs, c.endMs),
            Stats.average(perDay),
            Stats.byApp(intervals, c.startMs, c.endMs).take(5),
            within, dates.size, perDay.count { !it.available },
        )
    }
}
