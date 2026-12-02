package com.timewell.app.enforce

import android.content.Context
import com.timewell.app.data.repo.RestrictionRepository
import com.timewell.app.data.repo.RestrictionSnapshot
import com.timewell.core.BlockCause
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class Decision(
    val restricted: Boolean,
    val blocked: Boolean,
    val cause: BlockCause? = null,
    /** How long until this app hits a limit if it stays in the foreground. */
    val msUntilBlock: Long = Long.MAX_VALUE,
    val dayEndMs: Long = 0,
)

@Singleton
class EnforcementEngine @Inject constructor(
    @ApplicationContext private val ctx: Context,
    private val restrictions: RestrictionRepository,
) {
    private val notRestricted = Decision(restricted = false, blocked = false)

    /** Fails OPEN: if anything is uncertain (no commitment, no usage access, an error), nothing is blocked. */
    suspend fun check(pkg: String): Decision {
        if (pkg in ProtectedApps.resolve(ctx)) return notRestricted
        val snap = try { restrictions.snapshot() } catch (e: Exception) { return notRestricted }
        if (snap !is RestrictionSnapshot.Active) return notRestricted
        if (pkg !in snap.commitment.allowance.restricted) return notRestricted

        snap.effectiveBlocked[pkg]?.let { return Decision(true, true, it, 0, snap.day.endMs) }
        val until = minOf(snap.state.perApp.getValue(pkg).remainingMs, snap.state.sharedRemainingMs)
        return Decision(true, false, null, until, snap.day.endMs)
    }
}
