package com.timewell.core

const val MINUTE_MS = 60_000L
const val HOUR_MS = 3_600_000L

/** A span during which [packageName] was in the foreground. Half-open: [startMs, endMs). */
data class UsageInterval(val packageName: String, val startMs: Long, val endMs: Long) {
    init { require(endMs >= startMs) { "interval ends before it starts" } }
}

/**
 * Daily allowances. Every package in [appLimitsMs] is "restricted": it draws on the shared
 * [dailyBudgetMs] AND has its own limit.
 */
data class AllowanceConfig(val dailyBudgetMs: Long, val appLimitsMs: Map<String, Long>) {
    val restricted: Set<String> get() = appLimitsMs.keys
}

enum class BlockCause { APP_LIMIT, SHARED_BUDGET, FOCUS_SESSION }

data class BlockDecision(val packageName: String, val cause: BlockCause, val reachedAtMs: Long)

data class AppAllowance(val usedMs: Long, val limitMs: Long) {
    val remainingMs: Long get() = (limitMs - usedMs).coerceAtLeast(0)
}

data class AllowanceState(
    val sharedUsedMs: Long,
    val sharedBudgetMs: Long,
    val perApp: Map<String, AppAllowance>,
    val blocked: Map<String, BlockDecision>,
) {
    val sharedRemainingMs: Long get() = (sharedBudgetMs - sharedUsedMs).coerceAtLeast(0)
    val allBlocked: Boolean get() = sharedUsedMs >= sharedBudgetMs
}
