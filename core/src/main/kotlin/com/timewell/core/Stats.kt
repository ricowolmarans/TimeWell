package com.timewell.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

data class AppStat(val pkg: String, val usedMs: Long, val launches: Int)

/** [available] = false means "we have no trustworthy data", which is NOT the same as zero usage. */
data class DayStat(val date: LocalDate, val totalMs: Long, val available: Boolean)

data class UsageSplit(val recreationalMs: Long, val essentialMs: Long, val otherMs: Long)

object Stats {
    /** A new foreground session more than this long after the previous one counts as a new launch (approximate). */
    const val LAUNCH_GAP_MS = 5_000L

    fun total(intervals: List<UsageInterval>, from: Long, to: Long): Long =
        Spans.total(Spans.merge(Spans.clip(intervals, from, to)))

    fun launches(merged: List<Span>): Int =
        if (merged.isEmpty()) 0 else 1 + merged.zipWithNext().count { (a, b) -> b.start - a.end > LAUNCH_GAP_MS }

    fun byApp(intervals: List<UsageInterval>, from: Long, to: Long): List<AppStat> =
        intervals.groupBy { it.packageName }.map { (p, l) ->
            val m = Spans.merge(Spans.clip(l, from, to))
            AppStat(p, Spans.total(m), launches(m))
        }.filter { it.usedMs > 0 }.sortedByDescending { it.usedMs }

    /** Foreground time per local hour-of-day (index 0..23) inside [window]. Splits spans at hour boundaries. */
    fun byHour(intervals: List<UsageInterval>, window: DayWindow, zone: ZoneId): LongArray {
        val out = LongArray(24)
        for (s in Spans.merge(Spans.clip(intervals, window.startMs, window.endMs))) {
            var t = s.start
            while (t < s.end) {
                val z = Instant.ofEpochMilli(t).atZone(zone)
                val nextHour = z.truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant().toEpochMilli()
                val seg = minOf(nextHour, s.end)
                out[z.hour] += seg - t
                t = seg
            }
        }
        return out
    }

    fun perDay(intervals: List<UsageInterval>, dates: List<LocalDate>, zone: ZoneId, gaps: List<TimeGap>, firstDataMs: Long): List<DayStat> =
        dates.map { d ->
            val w = DayWindow.of(d, zone)
            val ok = w.startMs >= firstDataMs && gaps.none { it.startMs < w.endMs && it.endMs > w.startMs }
            DayStat(d, if (ok) total(intervals, w.startMs, w.endMs) else 0L, ok)
        }

    /** Average over days that have data only; null when no day does. */
    fun average(days: List<DayStat>): Long? =
        days.filter { it.available }.let { a -> if (a.isEmpty()) null else a.sumOf { it.totalMs } / a.size }

    fun split(intervals: List<UsageInterval>, from: Long, to: Long, restricted: Set<String>, essentials: Set<String>): UsageSplit {
        fun sum(f: (String) -> Boolean) = total(intervals.filter { f(it.packageName) }, from, to)
        return UsageSplit(
            sum { it in restricted },
            sum { it in essentials && it !in restricted },
            sum { it !in restricted && it !in essentials },
        )
    }
}
