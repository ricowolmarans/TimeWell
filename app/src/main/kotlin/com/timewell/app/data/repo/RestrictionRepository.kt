package com.timewell.app.data.repo

import android.content.Context
import com.timewell.app.data.usage.ClockProvider
import com.timewell.app.enforce.DeviceOwnerEnforcer
import com.timewell.app.enforce.NextCheck
import com.timewell.core.*
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

sealed interface RestrictionSnapshot {
    data object NoCommitment : RestrictionSnapshot
    data class NoUsageAccess(val commitment: Commitment) : RestrictionSnapshot

    /**
     * The newest commitment keeps being enforced after its lock ends, until a new one is confirmed:
     * there is no unrestricted gap between weeks.
     * [effectiveBlocked] = allowance blocks plus, during a focus session, every restricted app.
     */
    data class Active(
        val commitment: Commitment,
        val phase: CommitmentPhase,
        val state: AllowanceState,
        val day: DayWindow,
        val tamperSuspected: Boolean,
        val focus: FocusSession?,
        val effectiveBlocked: Map<String, BlockCause>,
        val nowMs: Long,
    ) : RestrictionSnapshot
}

@Singleton
class RestrictionRepository @Inject constructor(
    @ApplicationContext private val ctx: Context,
    private val commitments: CommitmentRepository,
    private val usage: UsageRepository,
    private val focus: FocusRepository,
    private val owner: DeviceOwnerEnforcer,
    private val clock: ClockProvider,
) {
    /** Recovers everything from persisted data, so it is safe after restart, reboot or a wiped interval table. */
    suspend fun snapshot(): RestrictionSnapshot {
        val reading = clock.read()
        val now = reading.nowMs
        val c = commitments.latest()
        if (c == null) { owner.apply(emptySet()); return RestrictionSnapshot.NoCommitment }
        val sync = usage.sync()
        if (sync is SyncResult.NoPermission) { owner.apply(emptySet()); return RestrictionSnapshot.NoUsageAccess(c) }
        sync as SyncResult.Ok

        val day = DayWindow.containing(now, ZoneId.systemDefault())
        val live = sync.stillOpen.map { (pkg, start) -> UsageInterval(pkg, start, now) }
        val state = AllowanceEvaluator.evaluate(c.allowance, usage.intervals(day.startMs, day.endMs) + live, day.startMs, day.endMs, now)

        val session = focus.active(now)
        val effective = HashMap<String, BlockCause>()
        state.blocked.forEach { (p, d) -> effective[p] = d.cause }
        if (session != null) c.allowance.restricted.forEach { effective[it] = BlockCause.FOCUS_SESSION }

        // Next moment anything can change: the 06:00 reset, a focus session ending, or an open app hitting its limit.
        var next = day.endMs + 1_000
        session?.let { next = minOf(next, it.endMs + 500) }
        live.map { it.packageName }.distinct().filter { it in c.allowance.restricted && it !in effective }.forEach { p ->
            next = minOf(next, now + minOf(state.perApp.getValue(p).remainingMs, state.sharedRemainingMs) + 500)
        }
        NextCheck.schedule(ctx, next, now)
        owner.apply(effective.keys)

        return RestrictionSnapshot.Active(c, CommitmentPolicy.phase(c, now), state, day, reading.tamperSuspected, session, effective, now)
    }
}
