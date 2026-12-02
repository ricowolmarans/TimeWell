package com.timewell.core

/** Compact text form of a commitment. Package names never contain ';', ',' or '='. */
object CommitmentCodec {
    fun encode(c: Commitment): String = listOf(
        "v1", c.id, c.startMs, c.endMs, c.allowance.dailyBudgetMs,
        c.essentials.sorted().joinToString(","),
        c.allowance.appLimitsMs.entries.sortedBy { it.key }.joinToString(",") { "${it.key}=${it.value}" },
    ).joinToString(";")

    fun decode(s: String): Commitment? = try {
        val p = s.split(";")
        if (p.size != 7 || p[0] != "v1") null else Commitment(
            p[1], p[2].toLong(), p[3].toLong(),
            AllowanceConfig(p[4].toLong(), p[6].split(",").filter { it.isNotEmpty() }.associate {
                val (k, v) = it.split("="); k to v.toLong()
            }),
            p[5].split(",").filter { it.isNotEmpty() }.toSet(),
        )
    } catch (e: Exception) { null }
}

object WarningPolicy {
    /** Warn once the app is within [thresholdMs] of being blocked (0 disables warnings). */
    fun shouldWarn(msUntilBlock: Long, thresholdMs: Long) = thresholdMs > 0 && msUntilBlock > 0 && msUntilBlock <= thresholdMs
}
