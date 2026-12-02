package com.timewell.app.data.repo

import com.timewell.app.data.db.*
import com.timewell.app.data.prefs.PrefsStore
import com.timewell.app.data.usage.ClockProvider
import com.timewell.core.*
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

data class GameSummary(
    val totalXp: Int,
    val level: LevelInfo,
    val streak: Int,
    val unlocked: Set<String>,
    val coins: Int,
    val todayChallengeDone: Boolean,
    val weeklyChallengeDone: Boolean,
    val completedFocus: Int,
)

@Singleton
class GamificationRepository @Inject constructor(
    private val commitments: CommitmentRepository,
    private val dao: GamificationDao,
    private val shop: ShopRepository,
    private val focus: FocusRepository,
    private val usage: UsageRepository,
    private val prefs: PrefsStore,
    private val clock: ClockProvider,
) {
    /**
     * Scores finished countable days, judges finished focus sessions, then awards whatever is new.
     * Day results are write-once and award keys are unique, so running this any number of times is safe.
     */
    suspend fun process(): GameSummary {
        usage.sync() // catch up first so nothing is judged on stale data
        val now = clock.read().nowMs
        val zone = ZoneId.systemDefault()
        val gaps = prefs.gaps(now)
        val all = commitments.all()

        for (c in all) for (date in DayScoring.countableDates(c, zone)) {
            val window = DayWindow.of(date, zone)
            if (window.endMs > now || dao.hasDay(date.toString()) > 0) continue
            val r = DayScoring.score(c, date, usage.intervals(window.startMs, window.endMs), zone, gaps)
            dao.insertDay(DayResultEntity(date.toString(), c.id, r.success, r.verified, r.sharedUsedMs, r.challengePassed))
        }

        val results = dao.days().map { DayResult(LocalDate.parse(it.dateIso), it.commitmentId, it.success, it.verified, it.usedMs, it.challengePassed) }
        val existing = dao.keys().toSet()
        val awards = GamificationEngine.newAwards(
            results, all.map { CommitmentDays(it.id, DayScoring.countableDates(it, zone), it.allowance.dailyBudgetMs) }, existing,
        ).toMutableList()

        val validFocus = focus.sessions().filter { s ->
            val c = all.firstOrNull { s.startMs >= it.startMs && s.startMs < it.endMs } ?: return@filter false
            FocusRules.isValid(s, now, usage.intervals(s.startMs, s.endMs).filter { it.packageName in c.allowance.restricted }, gaps)
        }
        val focusAwards = GamificationEngine.focusAwards(validFocus.map { FocusValid(it.id, it.startMs) }, zone, existing)
        awards += focusAwards.map { a -> a.copy(commitmentId = all.firstOrNull { c -> validFocus.any { "focus:${it.id}" == a.key && it.startMs in c.startMs until c.endMs } }?.id ?: "") }

        dao.insertAwards(awards.map { LedgerEntity(it.key, it.kind.name, it.xp, it.label, now, it.coins, it.commitmentId) })

        val xp = dao.totalXp()
        val keys = dao.keys().toSet()
        val today = DayWindow.containing(now, zone).date
        val latest = all.firstOrNull()
        return GameSummary(
            xp, Levels.levelFor(xp), GamificationEngine.currentStreak(results),
            dao.ledger().filter { it.kind == AwardKind.ACHIEVEMENT.name }.map { it.awardKey }.toSet(),
            shop.balance(),
            "chal:daily:$today" in keys,
            latest != null && "chal:weekly:${latest.id}" in keys,
            validFocus.size,
        )
    }

    suspend fun ledgerFor(commitmentId: String): List<LedgerEntity> = dao.ledgerFor(commitmentId)
    suspend fun dayResults(): List<DayResult> =
        dao.days().map { DayResult(LocalDate.parse(it.dateIso), it.commitmentId, it.success, it.verified, it.usedMs, it.challengePassed) }
}
