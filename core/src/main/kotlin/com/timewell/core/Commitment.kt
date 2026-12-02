package com.timewell.core

import java.time.ZoneId

data class Commitment(
    val id: String,
    val startMs: Long,
    val endMs: Long,
    val allowance: AllowanceConfig,
    val essentials: Set<String>,
)

sealed interface ConfigError {
    data object BudgetOutOfRange : ConfigError
    data object NoRestrictedApps : ConfigError
    data class NonPositiveLimit(val pkg: String) : ConfigError
    data class LimitExceedsBudget(val pkg: String) : ConfigError
    data class RestrictedIsEssential(val pkg: String) : ConfigError
    data class ProtectedApp(val pkg: String) : ConfigError
    data class Locked(val untilMs: Long) : ConfigError
}

sealed interface CommitmentPhase {
    data object NoneYet : CommitmentPhase
    data class Locked(val untilMs: Long) : CommitmentPhase
    data class ConfigWindowOpen(val previous: Commitment) : CommitmentPhase
}

sealed interface CommitResult {
    data class Ok(val commitment: Commitment) : CommitResult
    data class Rejected(val errors: List<ConfigError>) : CommitResult
}

object CommitmentPolicy {
    const val LOCK_DAYS = 7L
    val ALLOWED_BUDGETS_MS = (1..5).map { it * HOUR_MS }.toSet()

    fun phase(current: Commitment?, nowMs: Long): CommitmentPhase = when {
        current == null -> CommitmentPhase.NoneYet
        nowMs < current.endMs -> CommitmentPhase.Locked(current.endMs)
        else -> CommitmentPhase.ConfigWindowOpen(current)
    }

    /**
     * Seals a new 7-calendar-day commitment (today + 6 more days, ending at the 06:00 reset).
     * [neverBlock] = dialer / emergency / system packages resolved on-device; they can't be restricted.
     * Refuses while an earlier commitment is still locked: no edits, no loosening, no exceptions.
     */
    fun create(
        id: String,
        nowMs: Long,
        zone: ZoneId,
        current: Commitment?,
        allowance: AllowanceConfig,
        essentials: Set<String>,
        neverBlock: Set<String>,
    ): CommitResult {
        val errors = ArrayList<ConfigError>()
        (phase(current, nowMs) as? CommitmentPhase.Locked)?.let { errors += ConfigError.Locked(it.untilMs) }
        if (allowance.dailyBudgetMs !in ALLOWED_BUDGETS_MS) errors += ConfigError.BudgetOutOfRange
        if (allowance.appLimitsMs.isEmpty()) errors += ConfigError.NoRestrictedApps
        for ((pkg, limit) in allowance.appLimitsMs) {
            if (limit <= 0) errors += ConfigError.NonPositiveLimit(pkg)
            else if (limit > allowance.dailyBudgetMs) errors += ConfigError.LimitExceedsBudget(pkg)
            if (pkg in essentials) errors += ConfigError.RestrictedIsEssential(pkg)
            if (pkg in neverBlock) errors += ConfigError.ProtectedApp(pkg)
        }
        if (errors.isNotEmpty()) return CommitResult.Rejected(errors)

        val startDate = DayWindow.containing(nowMs, zone).date
        val end = DayWindow.of(startDate.plusDays(LOCK_DAYS), zone).startMs
        return CommitResult.Ok(Commitment(id, nowMs, end, allowance, essentials + neverBlock))
    }
}
