package com.timewell.app.data.db

import com.timewell.core.*

fun Commitment.toEntities(): Pair<CommitmentEntity, List<AppLimitEntity>> =
    CommitmentEntity(id, startMs, endMs, allowance.dailyBudgetMs, essentials.sorted().joinToString("\n")) to
        allowance.appLimitsMs.map { (p, l) -> AppLimitEntity(id, p, l) }

fun CommitmentEntity.toCore(limits: List<AppLimitEntity>) = Commitment(
    id, startMs, endMs,
    AllowanceConfig(dailyBudgetMs, limits.associate { it.packageName to it.limitMs }),
    if (essentials.isEmpty()) emptySet() else essentials.split("\n").toSet(),
)

fun UsageInterval.toEntity() = UsageIntervalEntity(packageName = packageName, startMs = startMs, endMs = endMs)
fun UsageIntervalEntity.toCore() = UsageInterval(packageName, startMs, endMs)
