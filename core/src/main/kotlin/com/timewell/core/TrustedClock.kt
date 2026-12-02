package com.timewell.core

import kotlin.math.abs

/** Persisted between reads. [bootId] must change on every device boot (e.g. Settings.Global.BOOT_COUNT). */
data class ClockAnchor(val wallMs: Long, val elapsedMs: Long, val bootId: String)

data class ClockReading(val nowMs: Long, val anchor: ClockAnchor, val tamperSuspected: Boolean)

/**
 * Wall-clock time the user can't trivially rewind to dodge a lock.
 *  - Same boot: trust SystemClock.elapsedRealtime() deltas, ignore big wall-clock jumps.
 *  - After a reboot elapsed time restarts, so we only ratchet: time never goes backwards.
 * Honest limit: setting the clock FORWARD across a reboot is indistinguishable from real elapsed time.
 */
object TrustedClock {
    const val TOLERANCE_MS = 2 * MINUTE_MS

    fun read(anchor: ClockAnchor?, wallNowMs: Long, elapsedNowMs: Long, bootId: String): ClockReading {
        if (anchor == null) return fresh(wallNowMs, elapsedNowMs, bootId, false)
        return if (anchor.bootId == bootId && elapsedNowMs >= anchor.elapsedMs) {
            val derived = anchor.wallMs + (elapsedNowMs - anchor.elapsedMs)
            val drift = abs(wallNowMs - derived)
            if (drift <= TOLERANCE_MS) fresh(wallNowMs, elapsedNowMs, bootId, false)  // normal NTP nudges
            else fresh(derived, elapsedNowMs, bootId, true)                            // clock was changed
        } else {
            val rewound = wallNowMs < anchor.wallMs - TOLERANCE_MS
            fresh(maxOf(wallNowMs, anchor.wallMs), elapsedNowMs, bootId, rewound)
        }
    }

    private fun fresh(now: Long, elapsed: Long, boot: String, tamper: Boolean) =
        ClockReading(now, ClockAnchor(now, elapsed, boot), tamper)
}
