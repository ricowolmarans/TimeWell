package com.timewell.app.notify

import android.content.Context
import com.timewell.app.data.prefs.PrefsStore
import com.timewell.app.data.repo.RestrictionSnapshot
import com.timewell.app.enforce.DeviceOwnerEnforcer
import com.timewell.app.enforce.EnforcementStatus
import com.timewell.core.CommitmentPhase
import com.timewell.core.HOUR_MS
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Loud, rate-limited alerts for the things that silently weaken enforcement. */
@Singleton
class AlertsChecker @Inject constructor(
    @ApplicationContext private val ctx: Context,
    private val prefs: PrefsStore,
    private val notifier: Notifier,
    private val owner: DeviceOwnerEnforcer,
) {
    suspend fun run(snap: RestrictionSnapshot) {
        val a = prefs.appearanceNow()
        val now = System.currentTimeMillis()

        if (a.notifyService && now - prefs.alertAt() > 6 * HOUR_MS) {
            val problem = when {
                snap is RestrictionSnapshot.NoUsageAccess -> "Usage access was switched off, so nothing can be measured or blocked."
                snap is RestrictionSnapshot.Active && snap.phase is CommitmentPhase.Locked &&
                    !owner.isActive() && !EnforcementStatus.accessibilityEnabled(ctx) ->
                    "The TIMEWELL blocker is switched off, so apps aren't being blocked. Tap to turn it back on."
                else -> null
            }
            if (problem != null) { notifier.enforcementOff(problem); prefs.setAlertAt(now) }
        }

        if (a.notifyWeekly && snap is RestrictionSnapshot.Active && snap.phase is CommitmentPhase.ConfigWindowOpen &&
            prefs.ceremonyNotified() != snap.commitment.id
        ) {
            notifier.weeklyReady(); prefs.setCeremonyNotified(snap.commitment.id)
        }
    }
}
