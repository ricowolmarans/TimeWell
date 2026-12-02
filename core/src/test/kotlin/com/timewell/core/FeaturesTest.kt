package com.timewell.core

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.*

class FeaturesTest {
    private val zone = ZoneId.of("Africa/Johannesburg")
    private val start = ZonedDateTime.of(2026, 3, 4, 10, 0, 0, 0, zone).toInstant().toEpochMilli()
    private val c = (CommitmentPolicy.create("c1", start, zone, null,
        AllowanceConfig(2 * HOUR_MS, mapOf("yt" to HOUR_MS)), setOf("wa"), emptySet()) as CommitResult.Ok).commitment
    private val date = LocalDate.of(2026, 3, 5)
    private val w = DayWindow.of(date, zone)
    private fun yt(from: Long, len: Long) = UsageInterval("yt", w.startMs + from, w.startMs + from + len)

    // ---- challenges ----
    @Test fun dailyChallengeRotatesDeterministically() {
        assertEquals(Challenges.dailyFor(date), Challenges.dailyFor(date))
        assertEquals(3, (0..2).map { Challenges.dailyFor(date.plusDays(it.toLong())).id }.toSet().size)
    }
    @Test fun under80() {
        val def = Challenges.DAILY[0]
        assertTrue(Challenges.dailyPassed(def, c, date, listOf(yt(0, 90 * MINUTE_MS)), zone))
        assertFalse(Challenges.dailyPassed(def, c, date, listOf(yt(0, 100 * MINUTE_MS)), zone))
    }
    @Test fun slowStartNeedsNothingBeforeNine() {
        val def = Challenges.DAILY[1]
        assertFalse(Challenges.dailyPassed(def, c, date, listOf(yt(HOUR_MS, 5 * MINUTE_MS)), zone))     // 07:00
        assertTrue(Challenges.dailyPassed(def, c, date, listOf(yt(4 * HOUR_MS, 5 * MINUTE_MS)), zone))  // 10:00
    }
    @Test fun shortBursts() {
        val def = Challenges.DAILY[2]
        assertTrue(Challenges.dailyPassed(def, c, date, listOf(yt(0, 19 * MINUTE_MS), yt(HOUR_MS, 19 * MINUTE_MS)), zone))
        assertFalse(Challenges.dailyPassed(def, c, date, listOf(yt(0, 25 * MINUTE_MS)), zone))
    }
    @Test fun dailyAndWeeklyChallengeAwards() {
        val dates = (0..5).map { date.plusDays(it.toLong()) }
        val days = dates.map { DayResult(it, "c1", true, true, 60 * MINUTE_MS, challengePassed = true) }
        val a = GamificationEngine.newAwards(days, listOf(CommitmentDays("c1", dates, 2 * HOUR_MS)), emptySet())
        assertEquals(6, a.count { it.key.startsWith("chal:daily:") })
        val weekly = a.single { it.key == "chal:weekly:c1" }
        assertEquals(150, weekly.xp); assertEquals(50, weekly.coins)
    }
    @Test fun unverifiedDayCannotWinChallenge() {
        val d = DayResult(date, "c1", true, verified = false, challengePassed = true)
        assertTrue(GamificationEngine.newAwards(listOf(d), emptyList(), emptySet()).isEmpty())
    }
    @Test fun awardsCarryCommitmentAndCoins() {
        val a = GamificationEngine.newAwards(listOf(DayResult(date, "c1", true, true)), emptyList(), emptySet())
        val day = a.single { it.key.startsWith("day:") }
        assertEquals("c1", day.commitmentId); assertEquals(XpRules.DAY_COINS, day.coins)
    }

    // ---- focus ----
    private val session = FocusSession("f1", w.startMs + HOUR_MS, 30 * MINUTE_MS)
    @Test fun focusPlanBounds() { assertFalse(FocusRules.validPlan(10 * MINUTE_MS)); assertTrue(FocusRules.validPlan(25 * MINUTE_MS)); assertFalse(FocusRules.validPlan(3 * HOUR_MS)) }
    @Test fun focusValidWhenQuietAndFinished() {
        val after = session.endMs + 1
        assertTrue(FocusRules.isValid(session, after, emptyList(), emptyList()))
        assertFalse(FocusRules.isValid(session, session.startMs + MINUTE_MS, emptyList(), emptyList()))            // not finished
        assertFalse(FocusRules.isValid(session, after, listOf(yt(HOUR_MS + 5 * MINUTE_MS, MINUTE_MS)), emptyList())) // used a restricted app
        assertFalse(FocusRules.isValid(session.copy(abandoned = true), after, emptyList(), emptyList()))
        assertFalse(FocusRules.isValid(session, after, emptyList(), listOf(TimeGap(session.startMs, session.startMs + 1))))
    }
    @Test fun focusPayoutIsCappedPerDayAndMasterNeedsTen() {
        val five = (0..4).map { FocusValid("f$it", w.startMs + it * HOUR_MS) }
        val a = GamificationEngine.focusAwards(five, zone, emptySet())
        assertEquals(3, a.count { it.key.startsWith("focus:") })
        val ten = (0..9).map { FocusValid("g$it", w.startMs + it * 25 * HOUR_MS) }
        assertTrue(GamificationEngine.focusAwards(ten, zone, emptySet()).any { it.key == "ach:focus_master" })
        assertTrue(GamificationEngine.focusAwards(five, zone, a.map { it.key }.toSet()).isEmpty())
    }

    // ---- shop ----
    @Test fun purchaseRules() {
        assertEquals(BuyResult.Ok, Wallet.canBuy("theme_violet", 300, emptySet()))
        assertEquals(BuyResult.NotEnough(100), Wallet.canBuy("theme_violet", 200, emptySet()))
        assertEquals(BuyResult.AlreadyOwned, Wallet.canBuy("theme_violet", 999, setOf("theme_violet")))
        assertEquals(BuyResult.AlreadyOwned, Wallet.canBuy("theme_cyan", 0, emptySet()))   // free items are always owned
        assertEquals(BuyResult.Unknown, Wallet.canBuy("extra_time_60", 9999, emptySet()))   // no such thing exists
        assertEquals(120, Wallet.balance(200, 80))
    }
    @Test fun catalogIsCosmeticOnlyAndComplete() {
        ShopCategory.entries.filter { it != ShopCategory.WALLPAPER }.forEach { cat -> assertNotNull(ShopCatalog.defaultFor(cat), "free default for $cat") }
        assertEquals(ShopCatalog.ITEMS.size, ShopCatalog.ITEMS.map { it.id }.toSet().size)
        assertTrue(ShopCatalog.ITEMS.none { it.id.contains("time") || it.id.contains("limit") || it.id.contains("unlock") })
    }

    // ---- stats ----
    @Test fun statsByAppDedupesAndCountsLaunches() {
        val ivs = listOf(yt(0, 10 * MINUTE_MS), yt(5 * MINUTE_MS, 10 * MINUTE_MS), yt(HOUR_MS, MINUTE_MS))
        val s = Stats.byApp(ivs, w.startMs, w.endMs).single()
        assertEquals(16 * MINUTE_MS, s.usedMs)
        assertEquals(2, s.launches)
    }
    @Test fun hourlySplitsAtHourBoundaries() {
        val h = Stats.byHour(listOf(yt(0, 90 * MINUTE_MS)), w, zone)   // 06:00 to 07:30
        assertEquals(HOUR_MS, h[6]); assertEquals(30 * MINUTE_MS, h[7]); assertEquals(90 * MINUTE_MS, h.sum())
    }
    @Test fun unavailableIsNotZero() {
        val gap = TimeGap(w.startMs, w.endMs)
        val days = Stats.perDay(emptyList(), listOf(date, date.plusDays(1)), zone, listOf(gap), 0)
        assertFalse(days[0].available)
        assertTrue(days[1].available); assertEquals(0, days[1].totalMs)
        assertNull(Stats.average(listOf(days[0])))
        assertEquals(0L, Stats.average(days))   // only the available day counts
        val beforeData = Stats.perDay(emptyList(), listOf(date), zone, emptyList(), w.endMs)
        assertFalse(beforeData[0].available)
    }
    @Test fun splitSeparatesRecreationalEssentialOther() {
        val ivs = listOf(yt(0, HOUR_MS), UsageInterval("wa", w.startMs, w.startMs + 30 * MINUTE_MS), UsageInterval("x", w.startMs, w.startMs + 10 * MINUTE_MS))
        val sp = Stats.split(ivs, w.startMs, w.endMs, setOf("yt"), setOf("wa"))
        assertEquals(HOUR_MS, sp.recreationalMs); assertEquals(30 * MINUTE_MS, sp.essentialMs); assertEquals(10 * MINUTE_MS, sp.otherMs)
    }
    @Test fun timeZoneChangeDoesNotDoubleCount() {
        val ivs = listOf(yt(0, HOUR_MS))
        val a = Stats.total(ivs, DayWindow.of(date, zone).startMs, DayWindow.of(date, zone).endMs)
        val auckland = ZoneId.of("Pacific/Auckland")
        val sum = (-1..1).sumOf { d -> DayWindow.of(date.plusDays(d.toLong()), auckland).let { Stats.total(ivs, it.startMs, it.endMs) } }
        assertEquals(a, sum)  // across any zone the hour lands in exactly one day
    }

    // ---- ceremony ----
    @Test fun weekReport() {
        val dates = DayScoring.countableDates(c, zone)
        val ivs = dates.map { d -> DayWindow.of(d, zone).let { UsageInterval("yt", it.startMs, it.startMs + HOUR_MS) } }
        val results = dates.map { DayResult(it, "c1", true, true) }
        val r = Ceremony.build(c, ivs, results, zone, emptyList(), 0)
        assertEquals(6 * HOUR_MS, r.totalMs); assertEquals(HOUR_MS, r.avgDailyMs)
        assertEquals(6, r.daysWithinLimits); assertEquals("yt", r.topApps.first().pkg); assertEquals(0, r.daysWithoutData)
    }

    // ---- codec / warnings ----
    @Test fun codecRoundTripsAndRejectsGarbage() {
        assertEquals(c, CommitmentCodec.decode(CommitmentCodec.encode(c)))
        val noEss = c.copy(essentials = emptySet())
        assertEquals(noEss, CommitmentCodec.decode(CommitmentCodec.encode(noEss)))
        assertNull(CommitmentCodec.decode("garbage")); assertNull(CommitmentCodec.decode("v1;a;b"))
    }
    @Test fun warningPolicy() {
        assertTrue(WarningPolicy.shouldWarn(4 * MINUTE_MS, 5 * MINUTE_MS))
        assertFalse(WarningPolicy.shouldWarn(6 * MINUTE_MS, 5 * MINUTE_MS))
        assertFalse(WarningPolicy.shouldWarn(0, 5 * MINUTE_MS)); assertFalse(WarningPolicy.shouldWarn(1, 0))
    }
}
