package com.timewell.core

enum class RawEventType { RESUMED, PAUSED, SCREEN_OFF, SHUTDOWN }

/** Platform-neutral view of a UsageEvents.Event. */
data class RawEvent(val packageName: String, val className: String, val type: RawEventType, val timeMs: Long)

/**
 * @property closed finished foreground intervals
 * @property stillOpen package -> earliest start of an activity that has not been paused yet
 * @property resumeFromMs where the next sync must start so open intervals are re-read and finished later
 */
data class FoldResult(val closed: List<UsageInterval>, val stillOpen: Map<String, Long>, val resumeFromMs: Long)

/** Turns a raw event stream into foreground intervals. Pure, so it's fully unit-testable. */
object EventFolder {
    fun fold(events: List<RawEvent>, windowEndMs: Long): FoldResult {
        val open = LinkedHashMap<String, Pair<String, Long>>() // "pkg/class" -> (pkg, start)
        val closed = ArrayList<UsageInterval>()
        fun close(pkg: String, start: Long, end: Long) { if (end > start) closed += UsageInterval(pkg, start, end) }

        for (e in events.sortedBy { it.timeMs }) {
            val key = e.packageName + "/" + e.className
            when (e.type) {
                RawEventType.RESUMED -> open.putIfAbsent(key, e.packageName to e.timeMs)
                RawEventType.PAUSED -> open.remove(key)?.let { (p, s) -> close(p, s, e.timeMs) }
                RawEventType.SCREEN_OFF, RawEventType.SHUTDOWN -> {
                    open.values.forEach { (p, s) -> close(p, s, e.timeMs) }
                    open.clear()
                }
            }
        }
        val stillOpen = open.values.groupBy({ it.first }, { it.second }).mapValues { it.value.min() }
        val resumeFrom = open.values.minOfOrNull { it.second } ?: windowEndMs
        return FoldResult(closed, stillOpen, resumeFrom)
    }
}
