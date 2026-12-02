package com.timewell.core

/**
 * Pure two-layer allowance maths. No Android, no clocks: callers pass the day window and "now".
 * Intervals still open (app in foreground) must be closed at [nowMs] by the caller.
 */
object AllowanceEvaluator {
    fun evaluate(
        config: AllowanceConfig,
        intervals: List<UsageInterval>,
        dayStartMs: Long,
        dayEndMs: Long,
        nowMs: Long,
    ): AllowanceState {
        require(config.dailyBudgetMs > 0) { "budget must be positive" }
        val windowEnd = minOf(dayEndMs, nowMs)
        val restricted = intervals.filter { it.packageName in config.restricted }

        val perAppMerged: Map<String, List<Span>> = config.restricted.associateWith { pkg ->
            Spans.merge(Spans.clip(restricted.filter { it.packageName == pkg }, dayStartMs, windowEnd))
        }
        val union = Spans.merge(perAppMerged.values.flatten())

        val sharedUsed = Spans.total(union)
        val sharedReachedAt = Spans.timeReaching(union, config.dailyBudgetMs)

        val perApp = config.appLimitsMs.mapValues { (pkg, limit) ->
            AppAllowance(Spans.total(perAppMerged.getValue(pkg)), limit)
        }

        val blocked = HashMap<String, BlockDecision>()
        for ((pkg, limit) in config.appLimitsMs) {
            val appReachedAt = Spans.timeReaching(perAppMerged.getValue(pkg), limit)
            val decision = when {
                appReachedAt == null && sharedReachedAt == null -> null
                appReachedAt == null -> BlockDecision(pkg, BlockCause.SHARED_BUDGET, sharedReachedAt!!)
                sharedReachedAt == null -> BlockDecision(pkg, BlockCause.APP_LIMIT, appReachedAt)
                // Earliest wins; on a tie the broader shared budget is the reported cause.
                appReachedAt < sharedReachedAt -> BlockDecision(pkg, BlockCause.APP_LIMIT, appReachedAt)
                else -> BlockDecision(pkg, BlockCause.SHARED_BUDGET, sharedReachedAt)
            }
            if (decision != null) blocked[pkg] = decision
        }
        return AllowanceState(sharedUsed, config.dailyBudgetMs, perApp, blocked)
    }
}
