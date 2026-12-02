package com.timewell.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.timewell.app.backup.DataPorter
import com.timewell.app.backup.ImportReport
import com.timewell.app.data.db.DatabaseGuard
import com.timewell.app.data.prefs.Appearance
import com.timewell.app.data.prefs.PrefsStore
import com.timewell.app.data.repo.*
import com.timewell.app.data.usage.ClockProvider
import com.timewell.app.enforce.*
import com.timewell.core.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

enum class Phase { NONE, LOCKED, WINDOW }

data class AppRow(val pkg: String, val label: String, val usedMs: Long, val limitMs: Long, val blocked: Boolean, val cause: BlockCause?)

data class HomeUi(
    val loaded: Boolean = false,
    val caps: Capabilities? = null,
    val phase: Phase = Phase.NONE,
    val commitmentId: String = "",
    val lockedUntilMs: Long = 0,
    val nowMs: Long = 0,
    val budgetMs: Long = 0,
    val usedMs: Long = 0,
    val apps: List<AppRow> = emptyList(),
    val essentialLabels: List<String> = emptyList(),
    val focus: FocusSession? = null,
    val tamper: Boolean = false,
    val game: GameSummary? = null,
    val topToday: List<Pair<String, Long>> = emptyList(),
    val week: List<DayStat> = emptyList(),
    val ceremonyPending: Boolean = false,
    val error: String? = null,
) {
    val remainingMs get() = (budgetMs - usedMs).coerceAtLeast(0)
    val blockedCount get() = apps.count { it.blocked }
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val app: Application,
    private val capabilities: CapabilityChecker,
    private val restrictions: RestrictionRepository,
    private val commitments: CommitmentRepository,
    private val gamification: GamificationRepository,
    private val usage: UsageRepository,
    private val prefs: PrefsStore,
    private val clock: ClockProvider,
) : AndroidViewModel(app) {
    private val _ui = MutableStateFlow(HomeUi())
    val ui: StateFlow<HomeUi> = _ui.asStateFlow()
    val createError = MutableStateFlow<String?>(null)

    fun refresh() = viewModelScope.launch {
        val caps = capabilities.detect()
        _ui.value = try {
            withContext(Dispatchers.IO) { build(caps) }
        } catch (e: Exception) { HomeUi(true, caps, error = e.message ?: e.javaClass.simpleName) }
    }

    private suspend fun build(caps: Capabilities): HomeUi {
        val snap = restrictions.snapshot()
        val game = if (caps.usageAccess) gamification.process() else null
        val zone = ZoneId.systemDefault()
        val now = clock.read().nowMs
        val today = DayWindow.containing(now, zone)
        val weekDates = (-6..0).map { today.date.plusDays(it.toLong()) }
        val weekIv = usage.intervals(DayWindow.of(weekDates.first(), zone).startMs, today.endMs)
        val week = Stats.perDay(weekIv, weekDates, zone, prefs.gaps(now), prefs.firstDataMs() ?: 0L)
        val top = Stats.byApp(weekIv, today.startMs, today.endMs).take(5).map { InstalledApps.label(app, it.pkg) to it.usedMs }
        val base = HomeUi(true, caps, nowMs = now, game = game, topToday = top, week = week)
        val seen = prefs.ceremonySeen()
        return when (snap) {
            RestrictionSnapshot.NoCommitment -> base
            is RestrictionSnapshot.NoUsageAccess -> base.copy(
                phase = if (now < snap.commitment.endMs) Phase.LOCKED else Phase.WINDOW,
                commitmentId = snap.commitment.id, lockedUntilMs = snap.commitment.endMs, budgetMs = snap.commitment.allowance.dailyBudgetMs,
            )
            is RestrictionSnapshot.Active -> {
                val locked = snap.phase is CommitmentPhase.Locked
                val protectedSet = ProtectedApps.resolve(app)
                base.copy(
                    phase = if (locked) Phase.LOCKED else Phase.WINDOW,
                    commitmentId = snap.commitment.id,
                    lockedUntilMs = snap.commitment.endMs,
                    budgetMs = snap.state.sharedBudgetMs, usedMs = snap.state.sharedUsedMs,
                    focus = snap.focus, tamper = snap.tamperSuspected,
                    apps = snap.state.perApp.map { (pkg, a) ->
                        AppRow(pkg, InstalledApps.label(app, pkg), a.usedMs, a.limitMs, pkg in snap.effectiveBlocked, snap.effectiveBlocked[pkg])
                    }.sortedByDescending { it.usedMs },
                    essentialLabels = snap.commitment.essentials.filter { it !in protectedSet }.map { InstalledApps.label(app, it) }.sorted(),
                    ceremonyPending = !locked && seen != snap.commitment.id,
                )
            }
        }
    }

    fun installedApps(): List<AppInfo> = InstalledApps.launchable(app)
    suspend fun essentialDefaults(): Set<String> = prefs.essentials() ?: EssentialSuggestions.resolve(app)

    /** Seals a 7-day commitment. Core decides whether it's allowed; there is no edit path afterwards. */
    fun lockIn(budgetMs: Long, limits: Map<String, Long>, essentials: Set<String>, onDone: () -> Unit) = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) {
            commitments.create(AllowanceConfig(budgetMs, limits), essentials, ProtectedApps.resolve(app))
        }
        when (result) {
            is CommitResult.Ok -> { createError.value = null; refresh(); onDone() }
            is CommitResult.Rejected -> createError.value = result.errors.joinToString(" ") { describe(it) }
        }
    }

    private fun describe(e: ConfigError) = when (e) {
        ConfigError.BudgetOutOfRange -> "Budget must be 1 to 5 hours."
        ConfigError.NoRestrictedApps -> "Pick at least one app to restrict."
        is ConfigError.NonPositiveLimit -> "Limits must be above zero."
        is ConfigError.LimitExceedsBudget -> "An app limit is higher than the daily budget."
        is ConfigError.RestrictedIsEssential, is ConfigError.ProtectedApp -> "A protected or essential app can't be restricted."
        is ConfigError.Locked -> "A commitment is already locked."
    }
}

// ---------------------------------------------------------------- Stats

enum class StatsMode { DAY, WEEK, MONTH }

data class StatsUi(
    val loading: Boolean = true,
    val mode: StatsMode = StatsMode.DAY,
    val anchor: LocalDate = LocalDate.now(),
    val today: LocalDate = LocalDate.now(),
    val days: List<DayStat> = emptyList(),
    val hourly: List<Long> = emptyList(),
    val totalMs: Long = 0,
    val avgMs: Long? = null,
    val prevTotalMs: Long? = null,
    val apps: List<AppStat> = emptyList(),
    val labels: Map<String, String> = emptyMap(),
    val split: UsageSplit? = null,
    val noDataDays: Int = 0,
    val rangeLabel: String = "",
    val budgetMs: Long = 0,
)

@HiltViewModel
class StatsViewModel @Inject constructor(
    private val app: Application,
    private val usage: UsageRepository,
    private val commitments: CommitmentRepository,
    private val prefs: PrefsStore,
    private val clock: ClockProvider,
) : AndroidViewModel(app) {
    private val _ui = MutableStateFlow(StatsUi())
    val ui: StateFlow<StatsUi> = _ui.asStateFlow()
    private val zone = ZoneId.systemDefault()

    fun setMode(m: StatsMode) { _ui.update { it.copy(mode = m) }; load() }
    fun shift(dir: Int) {
        val u = _ui.value
        val next = when (u.mode) { StatsMode.DAY -> u.anchor.plusDays(dir.toLong()); StatsMode.WEEK -> u.anchor.plusDays(7L * dir); StatsMode.MONTH -> u.anchor.plusMonths(dir.toLong()) }
        jumpTo(next)
    }
    fun jumpTo(d: LocalDate) { _ui.update { it.copy(anchor = if (d.isAfter(it.today)) it.today else d) }; load() }

    private fun datesFor(mode: StatsMode, anchor: LocalDate, today: LocalDate): List<LocalDate> = when (mode) {
        StatsMode.DAY -> listOf(anchor)
        StatsMode.WEEK -> (-6..0).map { anchor.plusDays(it.toLong()) }
        StatsMode.MONTH -> YearMonth.from(anchor).let { ym -> (1..ym.lengthOfMonth()).map { ym.atDay(it) } }
    }.filter { !it.isAfter(today) }

    fun load() = viewModelScope.launch {
        _ui.update { it.copy(loading = true) }
        val result = withContext(Dispatchers.IO) { compute(_ui.value) }
        _ui.value = result
    }

    private suspend fun compute(u: StatsUi): StatsUi {
        val now = clock.read().nowMs
        val today = DayWindow.containing(now, zone).date
        val anchor = if (u.anchor.isAfter(today)) today else u.anchor
        val dates = datesFor(u.mode, anchor, today)
        if (dates.isEmpty()) return u.copy(loading = false, today = today, anchor = anchor)
        val from = DayWindow.of(dates.first(), zone).startMs
        val to = minOf(DayWindow.of(dates.last(), zone).endMs, now)
        val gaps = prefs.gaps(now); val first = prefs.firstDataMs() ?: 0L

        val iv = usage.intervals(from, to)
        val days = Stats.perDay(iv, dates, zone, gaps, first)
        val total = days.sumOf { it.totalMs }

        // previous period of the same length, for the trend delta
        val prevDates = dates.map { when (u.mode) { StatsMode.DAY -> it.minusDays(1); StatsMode.WEEK -> it.minusDays(7); StatsMode.MONTH -> it.minusMonths(1) } }
        val prevIv = usage.intervals(DayWindow.of(prevDates.first(), zone).startMs, DayWindow.of(prevDates.last(), zone).endMs)
        val prev = Stats.perDay(prevIv, prevDates, zone, gaps, first)
        val prevTotal = if (prev.all { it.available }) prev.sumOf { it.totalMs } else null

        val c = commitments.latest()
        val apps = Stats.byApp(iv, from, to)
        val label = when (u.mode) {
            StatsMode.DAY -> dates.first().toString()
            StatsMode.WEEK -> "${dates.first()}  to  ${dates.last()}"
            StatsMode.MONTH -> YearMonth.from(anchor).toString()
        }
        return u.copy(
            loading = false, today = today, anchor = anchor, days = days, totalMs = total, avgMs = Stats.average(days), prevTotalMs = prevTotal,
            hourly = if (u.mode == StatsMode.DAY) Stats.byHour(iv, DayWindow.of(dates.first(), zone), zone).toList() else emptyList(),
            apps = apps.take(10), labels = apps.take(10).associate { it.pkg to InstalledApps.label(app, it.pkg) },
            split = c?.let { Stats.split(iv, from, to, it.allowance.restricted, it.essentials) },
            noDataDays = days.count { !it.available }, rangeLabel = label, budgetMs = c?.allowance?.dailyBudgetMs ?: 0,
        )
    }
}

// ---------------------------------------------------------------- Progress (achievements, challenges, focus, shop)

data class ShopRow(val item: ShopItem, val owned: Boolean, val equipped: Boolean, val resId: Int)

data class ProgressUi(
    val loaded: Boolean = false,
    val game: GameSummary? = null,
    val hasCommitment: Boolean = false,
    val dailyChallenge: ChallengeDef? = null,
    val dailyOnTrack: Boolean? = null,
    val weeklySteadyDays: Int = 0,
    val focus: FocusSession? = null,
    val nowMs: Long = 0,
    val shop: List<ShopRow> = emptyList(),
    val appearance: Appearance = Appearance(),
    val message: String? = null,
)

@HiltViewModel
class ProgressViewModel @Inject constructor(
    private val app: Application,
    private val gamification: GamificationRepository,
    private val commitments: CommitmentRepository,
    private val focus: FocusRepository,
    private val shopRepo: ShopRepository,
    private val usage: UsageRepository,
    private val prefs: PrefsStore,
    private val clock: ClockProvider,
) : AndroidViewModel(app) {
    private val _ui = MutableStateFlow(ProgressUi())
    val ui: StateFlow<ProgressUi> = _ui.asStateFlow()
    private val zone = ZoneId.systemDefault()

    fun refresh() = viewModelScope.launch {
        _ui.value = withContext(Dispatchers.IO) {
            val game = gamification.process()
            val now = clock.read().nowMs
            val c = commitments.latest()
            val date = DayWindow.containing(now, zone).date
            val def = Challenges.dailyFor(date)
            val dayIv = DayWindow.of(date, zone).let { usage.intervals(it.startMs, it.endMs) }
            val onTrack = c?.let { Challenges.dailyPassed(def, it, date, dayIv, zone, now) }
            val steady = c?.let { cm -> gamification.dayResults().count { it.commitmentId == cm.id && it.verified && Challenges.underFraction(it.sharedUsedMs, cm.allowance.dailyBudgetMs) } } ?: 0
            val owned = shopRepo.owned(); val ap = prefs.appearanceNow()
            val rows = ShopCatalog.ITEMS.mapNotNull { item ->
                val res = if (item.category == ShopCategory.WALLPAPER) app.resources.getIdentifier(item.id, "drawable", app.packageName) else 0
                if (item.category == ShopCategory.WALLPAPER && res == 0) null  // only show wallpapers you've actually added
                else ShopRow(item, item.id in owned, isEquipped(item, ap), res)
            }
            ProgressUi(true, game, c != null, def, onTrack, steady, focus.active(now), now, rows, ap)
        }
    }

    private fun isEquipped(i: ShopItem, a: Appearance) = when (i.category) {
        ShopCategory.THEME -> a.theme == i.id; ShopCategory.AVATAR -> a.avatar == i.id; ShopCategory.LAYOUT -> a.layout == i.id
        ShopCategory.FRAME -> a.frame == i.id; ShopCategory.BADGE_STYLE -> a.badge == i.id; ShopCategory.WALLPAPER -> a.wallpaper == i.id
    }

    fun startFocus(minutes: Int) = viewModelScope.launch {
        val msg = when (withContext(Dispatchers.IO) { focus.start(minutes * MINUTE_MS) }) {
            is StartResult.Ok -> "Focus started. Restricted apps are locked until it ends."
            StartResult.BadLength -> "Pick 20 to 120 minutes."
            StartResult.NoCommitment -> "Lock in a weekly commitment first. Focus time is only verified against restricted apps."
            StartResult.AlreadyActive -> "A session is already running."
        }
        refresh(); _ui.update { it.copy(message = msg) }
    }

    fun abandon(id: String) = viewModelScope.launch {
        withContext(Dispatchers.IO) { focus.abandon(id) }
        refresh(); _ui.update { it.copy(message = "Session ended early. It pays nothing, and your weekly commitment is unaffected.") }
    }

    fun buy(id: String) = viewModelScope.launch {
        val r = withContext(Dispatchers.IO) { shopRepo.buy(id) }
        refresh()
        _ui.update { it.copy(message = when (r) {
            BuyResult.Ok -> "Unlocked."
            is BuyResult.NotEnough -> "Need ${r.missing} more coins."
            BuyResult.AlreadyOwned -> "You already own that."
            BuyResult.Unknown -> "Unknown item."
        }) }
    }

    fun equip(item: ShopItem) = viewModelScope.launch {
        val a = prefs.appearanceNow()
        prefs.setAppearance(when (item.category) {
            ShopCategory.THEME -> a.copy(theme = item.id); ShopCategory.AVATAR -> a.copy(avatar = item.id); ShopCategory.LAYOUT -> a.copy(layout = item.id)
            ShopCategory.FRAME -> a.copy(frame = item.id); ShopCategory.BADGE_STYLE -> a.copy(badge = item.id)
            ShopCategory.WALLPAPER -> a.copy(wallpaper = if (a.wallpaper == item.id) "" else item.id)
        })
        refresh()
    }
}

// ---------------------------------------------------------------- Settings

data class SettingsUi(
    val appearance: Appearance = Appearance(),
    val caps: Capabilities? = null,
    val ownedThemes: List<String> = listOf("theme_cyan"),
    val dbRecovered: Boolean = false,
    val tamperCount: Int = 0,
    val release: ReleaseState? = null,
    val message: String? = null,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val app: Application,
    private val prefs: PrefsStore,
    private val capabilities: CapabilityChecker,
    private val shop: ShopRepository,
    private val porter: DataPorter,
    private val usage: UsageRepository,
    private val releases: ReleaseRepository,
) : AndroidViewModel(app) {
    private val _ui = MutableStateFlow(SettingsUi())
    val ui: StateFlow<SettingsUi> = _ui.asStateFlow()

    init { viewModelScope.launch { prefs.appearance.collect { a -> _ui.update { it.copy(appearance = a) } } } }

    fun refresh() = viewModelScope.launch {
        val owned = withContext(Dispatchers.IO) { shop.owned() }
        _ui.update { it.copy(
            caps = capabilities.detect(), ownedThemes = ShopCatalog.ITEMS.filter { i -> i.category == ShopCategory.THEME && i.id in owned }.map { i -> i.id },
            dbRecovered = DatabaseGuard.recoveredAt(app) > 0, tamperCount = withContext(Dispatchers.IO) { prefs.tamperCount() },
            release = if (capabilities.detect().deviceOwner) withContext(Dispatchers.IO) { releases.state() } else null,
        ) }
    }

    fun requestRelease() = viewModelScope.launch { withContext(Dispatchers.IO) { releases.request() }; refresh() }
    fun cancelRelease() = viewModelScope.launch { withContext(Dispatchers.IO) { releases.cancel() }; refresh() }

    fun release() = viewModelScope.launch {
        val r = withContext(Dispatchers.IO) { releases.release() }
        _ui.update { it.copy(message = when (r) {
            ReleaseOutcome.Released -> "Device Owner released. TIMEWELL is now a normal app: standard-mode blocking, and you can uninstall it."
            ReleaseOutcome.NotDeviceOwner -> "This phone isn't in Device Owner mode."
            is ReleaseOutcome.Failed -> "Android didn't allow the release (${r.reason}). A factory reset always removes Device Owner."
        }) }
        refresh()
    }

    fun update(f: (Appearance) -> Appearance) = viewModelScope.launch { prefs.setAppearance(f(prefs.appearanceNow())) }

    fun export(write: suspend (String) -> Unit) = viewModelScope.launch {
        val json = withContext(Dispatchers.IO) { porter.export() }
        write(json); _ui.update { it.copy(message = "Backup written.") }
    }

    fun restore(json: String) = viewModelScope.launch {
        val r: ImportReport = withContext(Dispatchers.IO) { try { porter.restore(json) } catch (e: Exception) { ImportReport(false, "Restore failed: ${e.message}") } }
        _ui.update { it.copy(message = r.message) }
    }

    fun rebuild() = viewModelScope.launch {
        withContext(Dispatchers.IO) { usage.rebuildFromSystem() }
        _ui.update { it.copy(message = "Re-read everything Android still remembers.") }
    }
}

// ---------------------------------------------------------------- Ceremony

data class CeremonyUi(
    val loaded: Boolean = false,
    val available: Boolean = false,
    val report: WeekReport? = null,
    val previous: List<WeekReport> = emptyList(),
    val xp: Int = 0,
    val coins: Int = 0,
    val newAchievements: List<String> = emptyList(),
    val challenges: List<String> = emptyList(),
    val labels: Map<String, String> = emptyMap(),
)

@HiltViewModel
class CeremonyViewModel @Inject constructor(
    private val app: Application,
    private val commitments: CommitmentRepository,
    private val gamification: GamificationRepository,
    private val usage: UsageRepository,
    private val prefs: PrefsStore,
    private val clock: ClockProvider,
) : AndroidViewModel(app) {
    private val _ui = MutableStateFlow(CeremonyUi())
    val ui: StateFlow<CeremonyUi> = _ui.asStateFlow()

    fun load() = viewModelScope.launch {
        _ui.value = withContext(Dispatchers.IO) {
            gamification.process()
            val now = clock.read().nowMs; val zone = ZoneId.systemDefault()
            val all = commitments.all()
            val latest = all.firstOrNull()
            if (latest == null || now < latest.endMs) return@withContext CeremonyUi(loaded = true, available = false)
            val gaps = prefs.gaps(now); val first = prefs.firstDataMs() ?: 0L; val results = gamification.dayResults()
            suspend fun report(c: Commitment) = Ceremony.build(c, usage.intervals(c.startMs, c.endMs), results, zone, gaps, first)
            val r = report(latest)
            val ledger = gamification.ledgerFor(latest.id)
            CeremonyUi(
                true, true, r, all.drop(1).take(3).map { report(it) },
                ledger.sumOf { it.xp }, ledger.sumOf { it.coins },
                ledger.filter { it.kind == AwardKind.ACHIEVEMENT.name }.map { it.label },
                ledger.filter { it.awardKey.startsWith("chal:") || it.awardKey.startsWith("focus:") }.map { it.label },
                r.topApps.associate { it.pkg to InstalledApps.label(app, it.pkg) },
            )
        }
    }

    fun markSeen(id: String) = viewModelScope.launch { prefs.setCeremonySeen(id) }
}

// ---------------------------------------------------------------- Onboarding

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val app: Application,
    private val capabilities: CapabilityChecker,
    private val prefs: PrefsStore,
) : AndroidViewModel(app) {
    val caps = MutableStateFlow<Capabilities?>(null)
    val essentials = MutableStateFlow<Set<String>>(emptySet())
    val apps: List<AppInfo> = InstalledApps.launchable(app)

    init { viewModelScope.launch { essentials.value = prefs.essentials() ?: EssentialSuggestions.resolve(app) } }

    fun refresh() { caps.value = capabilities.detect() }
    fun toggleEssential(pkg: String) { essentials.update { if (pkg in it) it - pkg else it + pkg } }
    fun finish(onDone: () -> Unit) = viewModelScope.launch { prefs.setEssentials(essentials.value); prefs.setOnboarded(true); onDone() }
}
