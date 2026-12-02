package com.timewell.core

/** Half-open time span helpers. Merging spans is how simultaneous usage is never double counted. */
data class Span(val start: Long, val end: Long) { val length: Long get() = end - start }

object Spans {
    fun clip(intervals: List<UsageInterval>, from: Long, to: Long): List<Span> =
        intervals.mapNotNull {
            val s = maxOf(it.startMs, from); val e = minOf(it.endMs, to)
            if (e > s) Span(s, e) else null
        }

    /** Sorted union of overlapping or touching spans. */
    fun merge(spans: List<Span>): List<Span> {
        if (spans.isEmpty()) return emptyList()
        val out = ArrayList<Span>()
        val cur = spans.sortedBy { it.start }.let { sorted ->
            var c = sorted.first()
            for (s in sorted.drop(1)) {
                if (s.start <= c.end) c = Span(c.start, maxOf(c.end, s.end))
                else { out += c; c = s }
            }
            c
        }
        out += cur
        return out
    }

    fun total(merged: List<Span>): Long = merged.sumOf { it.length }

    /** Instant at which cumulative time in [merged] reaches [thresholdMs], or null if never. */
    fun timeReaching(merged: List<Span>, thresholdMs: Long): Long? {
        require(thresholdMs > 0) { "threshold must be positive" }
        var acc = 0L
        for (s in merged) {
            if (acc + s.length >= thresholdMs) return s.start + (thresholdMs - acc)
            acc += s.length
        }
        return null
    }
}
