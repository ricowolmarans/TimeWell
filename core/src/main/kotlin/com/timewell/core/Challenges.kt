package com.timewell.core

import java.time.LocalDate
import java.time.ZoneId

enum class ChallengeScope { DAILY, WEEKLY }
data class ChallengeDef(val id: String, val scope: ChallengeScope, val title: String, val description: String, val xp: Int, val coins: Int)

/** Challenges are judged only from verified usage data, never from taps inside the app. */
object Challenges {
    const val UNDER_PCT = 80
    const val SLOW_START_HOUR = 9
    const val MAX_BURST_MS = 20 * MINUTE_MS
    const val WEEKLY_MIN_DAYS = 5

    val DAILY = listOf(
        ChallengeDef("d_under80", ChallengeScope.DAILY, "Under 80%", "Use no more than 80% of today's budget.", 0, 10),
        ChallengeDef("d_slow_start", ChallengeScope.DAILY, "Slow start", "No restricted app before 09:00.", 0, 10),
        ChallengeDef("d_short_bursts", ChallengeScope.DAILY, "Short bursts", "No restricted session longer than 20 minutes.", 0, 10),
    )
    val WEEKLY = ChallengeDef("w_steady", ChallengeScope.WEEKLY, "Steady week",
        "Stay at or under 80% of your budget on at least 5 counted days.", 150, 50)

    /** Deterministic rotation: the same date always has the same challenge. */
    fun dailyFor(date: LocalDate): ChallengeDef = DAILY[Math.floorMod(date.toEpochDay(), DAILY.size.toLong()).toInt()]

    fun underFraction(usedMs: Long, budgetMs: Long) = budgetMs > 0 && usedMs * 100 <= budgetMs * UNDER_PCT

    /** [untilMs] lets the UI ask "am I still on track?" for a day in progress. */
    fun dailyPassed(def: ChallengeDef, c: Commitment, date: LocalDate, intervals: List<UsageInterval>, zone: ZoneId, untilMs: Long = Long.MAX_VALUE): Boolean {
        val w = DayWindow.of(date, zone)
        val spans = Spans.merge(Spans.clip(intervals.filter { it.packageName in c.allowance.restricted }, w.startMs, minOf(w.endMs, untilMs)))
        return when (def.id) {
            "d_under80" -> underFraction(Spans.total(spans), c.allowance.dailyBudgetMs)
            "d_slow_start" -> {
                val nine = date.atTime(SLOW_START_HOUR, 0).atZone(zone).toInstant().toEpochMilli()
                spans.none { it.start < nine }
            }
            "d_short_bursts" -> spans.none { it.length > MAX_BURST_MS }
            else -> false
        }
    }
}
