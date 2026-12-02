package com.timewell.core

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.*

class GamificationTest {
    private val d0 = LocalDate.of(2026, 3, 5)
    private fun day(i: Int, ok: Boolean = true, verified: Boolean = true, c: String = "c1") = DayResult(d0.plusDays(i.toLong()), c, ok, verified)
    private fun keys(a: List<Award>) = a.map { it.key }.toSet()

    @Test fun threeDayStreakAwardsDaysFlameAndMilestoneOnce() {
        val days = (0..2).map { day(it) }
        val first = GamificationEngine.newAwards(days, emptyList(), emptySet())
        assertEquals(setOf("day:$d0", "day:${d0.plusDays(1)}", "day:${d0.plusDays(2)}", "ach:first_flame", "milestone:streak:3"), keys(first))
        assertEquals(3 * XpRules.DAY + XpRules.MILESTONE, first.sumOf { it.xp })
        assertTrue(GamificationEngine.newAwards(days, emptyList(), keys(first)).isEmpty()) // no duplicates, ever
    }

    @Test fun missedDayResetsStreakButNeverRemovesOrRefarmsMilestones() {
        val awarded = keys(GamificationEngine.newAwards((0..2).map { day(it) }, emptyList(), emptySet()))
        val later = (0..2).map { day(it) } + day(3, ok = false) + (4..6).map { day(it) }
        val again = GamificationEngine.newAwards(later, emptyList(), awarded)
        assertFalse("milestone:streak:3" in keys(again)) // already earned once; rebuilding the streak can't farm it
        assertEquals(3, again.count { it.key.startsWith("day:") })
        assertEquals(3, GamificationEngine.currentStreak(later))
    }

    @Test fun unverifiedDaysAreNeutral() {
        val days = listOf(day(0), day(1, ok = false, verified = false), day(2))
        assertEquals(2, GamificationEngine.currentStreak(days))
        assertEquals(2, GamificationEngine.newAwards(days, emptyList(), emptySet()).count { it.key.startsWith("day:") })
    }

    @Test fun weekBonusNeedsFiveOfSixAndPerfectNeedsAll() {
        val dates = (0..5).map { d0.plusDays(it.toLong()) }
        val c = CommitmentDays("c1", dates)
        val five = (0..5).map { day(it, ok = it != 2) }
        val a = GamificationEngine.newAwards(five, listOf(c), emptySet())
        assertTrue("week:c1" in keys(a)); assertFalse("ach:perfect_week" in keys(a))
        val six = (0..5).map { day(it) }
        assertTrue("ach:perfect_week" in keys(GamificationEngine.newAwards(six, listOf(c), emptySet())))
    }

    @Test fun unfinishedWeekGivesNoWeekAward() {
        val c = CommitmentDays("c1", (0..5).map { d0.plusDays(it.toLong()) })
        val a = GamificationEngine.newAwards((0..3).map { day(it) }, listOf(c), emptySet())
        assertTrue(a.none { it.key.startsWith("week:") })
    }

    @Test fun ironWillAtSevenAndUnstoppableAtThirty() {
        val seven = GamificationEngine.newAwards((0..6).map { day(it) }, emptyList(), emptySet())
        assertTrue("ach:iron_will" in keys(seven)); assertFalse("ach:unstoppable" in keys(seven))
        assertTrue("ach:unstoppable" in keys(GamificationEngine.newAwards((0..29).map { day(it) }, emptyList(), emptySet())))
    }

    @Test fun levels() {
        assertEquals("Beginner", Levels.levelFor(0).name)
        assertEquals("Explorer", Levels.levelFor(150).name)
        assertEquals("Elite", Levels.levelFor(5999).name)
        assertEquals(1, Levels.levelFor(5999).xpToNext)
        val legend = Levels.levelFor(6000)
        assertEquals("Legend", legend.name); assertNull(legend.xpToNext)
        assertEquals(8, Levels.NAMES.size)
    }
}
