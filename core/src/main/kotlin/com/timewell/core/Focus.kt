package com.timewell.core

data class FocusSession(val id: String, val startMs: Long, val plannedMs: Long, val abandoned: Boolean = false) {
    val endMs: Long get() = startMs + plannedMs
}

data class FocusValid(val id: String, val startMs: Long)

object FocusRules {
    const val MIN_MS = 20 * MINUTE_MS
    const val MAX_MS = 120 * MINUTE_MS
    const val MAX_PAID_PER_DAY = 3
    const val XP = 20
    const val COINS = 5
    const val MASTER_COUNT = 10

    fun validPlan(plannedMs: Long) = plannedMs in MIN_MS..MAX_MS
    fun isActive(s: FocusSession, nowMs: Long) = !s.abandoned && nowMs >= s.startMs && nowMs < s.endMs
    fun completed(s: FocusSession, nowMs: Long) = !s.abandoned && nowMs >= s.endMs

    /**
     * A session pays out only when it finished, no restricted app was used during it,
     * and usage data was complete for its whole window.
     */
    fun isValid(s: FocusSession, nowMs: Long, restrictedUsage: List<UsageInterval>, gaps: List<TimeGap>): Boolean {
        if (!completed(s, nowMs)) return false
        if (gaps.any { it.startMs < s.endMs && it.endMs > s.startMs }) return false
        return Spans.clip(restrictedUsage, s.startMs, s.endMs).isEmpty()
    }
}
