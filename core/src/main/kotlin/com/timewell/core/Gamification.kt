package com.timewell.core

import java.time.LocalDate
import java.time.ZoneId

/** A stretch of time during which usage data may be incomplete (permission off, long sync outage, clock change). */
data class TimeGap(val startMs: Long, val endMs: Long)

data class DayResult(
    val date: LocalDate, val commitmentId: String, val success: Boolean, val verified: Boolean,
    val sharedUsedMs: Long = 0, val challengePassed: Boolean = false,
)

enum class AwardKind { XP, ACHIEVEMENT }
data class Award(val key: String, val kind: AwardKind, val xp: Int, val label: String, val coins: Int = 0, val commitmentId: String = "")

data class LevelInfo(val index: Int, val name: String, val xpIntoLevel: Int, val xpToNext: Int?)

object Levels {
    val NAMES = listOf("Beginner", "Explorer", "Disciplined", "Apprentice", "Guardian", "Master", "Elite", "Legend")
    val THRESHOLDS = listOf(0, 150, 450, 900, 1600, 2600, 4000, 6000)

    fun levelFor(xp: Int): LevelInfo {
        val i = THRESHOLDS.indexOfLast { xp >= it }.coerceAtLeast(0)
        val next = THRESHOLDS.getOrNull(i + 1)
        return LevelInfo(i, NAMES[i], xp - THRESHOLDS[i], next?.let { it - xp })
    }
}

object XpRules {
    const val DAY = 50
    const val WEEK = 300
    const val MILESTONE = 100
    const val DAY_COINS = 20
    const val WEEK_COINS = 100
    const val MILESTONE_COINS = 50
    const val WEEK_MIN_SUCCESS_DAYS = 5
    val STREAK_MILESTONES = listOf(3, 7, 14, 30)
}

data class AchievementDef(val key: String, val title: String, val description: String)

object Achievements {
    val FIRST_FLAME = AchievementDef("ach:first_flame", "First Flame", "Finish a verified day inside your limits.")
    val IRON_WILL = AchievementDef("ach:iron_will", "Iron Will", "Reach a 7-day streak.")
    val PERFECT_WEEK = AchievementDef("ach:perfect_week", "Perfect Week", "Every counted day of a commitment inside your limits.")
    val UNSTOPPABLE = AchievementDef("ach:unstoppable", "Unstoppable", "Reach a 30-day streak.")
    val FOCUS_MASTER = AchievementDef("ach:focus_master", "Focus Master", "Complete 10 verified focus sessions.")
    val ALL = listOf(FIRST_FLAME, IRON_WILL, PERFECT_WEEK, UNSTOPPABLE, FOCUS_MASTER)
}

/** Which calendar days of a commitment may earn XP. */
data class CommitmentDays(val id: String, val dates: List<LocalDate>, val budgetMs: Long = 0)

object DayScoring {
    /** Enforcement isn't instant (sync + service latency), so a couple of minutes of overshoot is forgiven. */
    const val TOLERANCE_MS = 2 * MINUTE_MS

    /**
     * Days that can earn XP: from the day AFTER the commitment is sealed until the lock ends.
     * The sealing day is excluded so confirming at 23:59 can't farm a free day.
     */
    fun countableDates(c: Commitment, zone: ZoneId): List<LocalDate> {
        val first = DayWindow.containing(c.startMs, zone).date.plusDays(1)
        val last = DayWindow.containing(c.endMs - 1, zone).date
        return generateSequence(first) { it.plusDays(1) }.takeWhile { !it.isAfter(last) }.toList()
    }

    fun score(c: Commitment, date: LocalDate, intervals: List<UsageInterval>, zone: ZoneId, gaps: List<TimeGap>): DayResult {
        val w = DayWindow.of(date, zone)
        val s = AllowanceEvaluator.evaluate(c.allowance, intervals, w.startMs, w.endMs, w.endMs)
        val ok = s.sharedUsedMs <= s.sharedBudgetMs + TOLERANCE_MS &&
            s.perApp.values.all { it.usedMs <= it.limitMs + TOLERANCE_MS }
        val verified = gaps.none { it.startMs < w.endMs && it.endMs > w.startMs }
        val passed = Challenges.dailyPassed(Challenges.dailyFor(date), c, date, intervals, zone)
        return DayResult(date, c.id, ok, verified, s.sharedUsedMs, passed)
    }
}

/**
 * Pure and idempotent: awards are keyed, and keys already in [existing] are never produced again.
 * A missed day costs nothing (no XP removed, no penalty) except that the streak restarts.
 * Unverified days (data gaps) are neutral: they neither earn nor break anything.
 */
object GamificationEngine {
    fun currentStreak(days: List<DayResult>): Int {
        var n = 0
        for (d in days.filter { it.verified }.sortedByDescending { it.date }) {
            if (d.success) n++ else break
        }
        return n
    }

    fun newAwards(days: List<DayResult>, commitments: List<CommitmentDays>, existing: Set<String>): List<Award> {
        val out = LinkedHashMap<String, Award>()
        fun add(a: Award) { if (a.key !in existing) out.putIfAbsent(a.key, a) }
        fun ach(d: AchievementDef, cid: String) = add(Award(d.key, AwardKind.ACHIEVEMENT, 0, d.title, 0, cid))

        val sorted = days.sortedBy { it.date }
        var run = 0
        for (d in sorted) {
            if (!d.verified) continue
            if (d.challengePassed) {
                val def = Challenges.dailyFor(d.date)
                add(Award("chal:daily:${d.date}", AwardKind.XP, def.xp, "Challenge: ${def.title}", def.coins, d.commitmentId))
            }
            if (!d.success) { run = 0; continue }
            add(Award("day:${d.date}", AwardKind.XP, XpRules.DAY, "Successful day ${d.date}", XpRules.DAY_COINS, d.commitmentId))
            ach(Achievements.FIRST_FLAME, d.commitmentId)
            run++
            if (run in XpRules.STREAK_MILESTONES)
                add(Award("milestone:streak:$run", AwardKind.XP, XpRules.MILESTONE, "$run-day streak", XpRules.MILESTONE_COINS, d.commitmentId))
            if (run >= 7) ach(Achievements.IRON_WILL, d.commitmentId)
            if (run >= 30) ach(Achievements.UNSTOPPABLE, d.commitmentId)
        }
        for (c in commitments) {
            val byDate = sorted.filter { it.commitmentId == c.id }.associateBy { it.date }
            if (c.dates.isEmpty() || !c.dates.all { it in byDate }) continue // week not finished yet
            val wins = c.dates.count { byDate.getValue(it).let { r -> r.verified && r.success } }
            if (wins >= XpRules.WEEK_MIN_SUCCESS_DAYS) add(Award("week:${c.id}", AwardKind.XP, XpRules.WEEK, "Successful week", XpRules.WEEK_COINS, c.id))
            if (wins == c.dates.size) ach(Achievements.PERFECT_WEEK, c.id)
            if (c.budgetMs > 0) {
                val steady = c.dates.count { byDate.getValue(it).let { r -> r.verified && Challenges.underFraction(r.sharedUsedMs, c.budgetMs) } }
                if (steady >= Challenges.WEEKLY_MIN_DAYS)
                    add(Award("chal:weekly:${c.id}", AwardKind.XP, Challenges.WEEKLY.xp, "Challenge: ${Challenges.WEEKLY.title}", Challenges.WEEKLY.coins, c.id))
            }
        }
        return out.values.toList()
    }

    /** At most [FocusRules.MAX_PAID_PER_DAY] paid sessions per allowance day, so sessions can't be spammed for XP. */
    fun focusAwards(valid: List<FocusValid>, zone: ZoneId, existing: Set<String>): List<Award> {
        val out = ArrayList<Award>()
        valid.groupBy { DayWindow.containing(it.startMs, zone).date }.values.forEach { sameDay ->
            sameDay.sortedBy { it.startMs }.take(FocusRules.MAX_PAID_PER_DAY).forEach { f ->
                val key = "focus:${f.id}"
                if (key !in existing) out += Award(key, AwardKind.XP, FocusRules.XP, "Focus session", FocusRules.COINS)
            }
        }
        if (valid.size >= FocusRules.MASTER_COUNT && Achievements.FOCUS_MASTER.key !in existing)
            out += Award(Achievements.FOCUS_MASTER.key, AwardKind.ACHIEVEMENT, 0, Achievements.FOCUS_MASTER.title)
        return out
    }
}
