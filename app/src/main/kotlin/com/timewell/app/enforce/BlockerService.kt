package com.timewell.app.enforce

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import com.timewell.app.data.prefs.PrefsStore
import com.timewell.app.notify.Notifier
import com.timewell.core.HOUR_MS
import com.timewell.core.MINUTE_MS
import com.timewell.core.WarningPolicy
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.*
import javax.inject.Inject

/**
 * Standard-mode enforcement. It only reads which app's window just came to the front (package name).
 * It never reads screen content. Limits: the user can switch this service off in Settings, or force-stop it.
 * (Device Owner mode doesn't rely on it at all.)
 */
@AndroidEntryPoint
class BlockerService : AccessibilityService() {
    @Inject lateinit var engine: EnforcementEngine
    @Inject lateinit var prefs: PrefsStore
    @Inject lateinit var notifier: Notifier

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var watchJob: Job? = null
    private var watching: String? = null

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName || pkg == "com.android.systemui" || pkg == watching) return
        watching = pkg
        watchJob?.cancel()
        watchJob = scope.launch { watch(pkg) }
    }

    /** Re-checks exactly when a warning or the limit is due, instead of polling blindly. */
    private suspend fun watch(pkg: String) {
        while (currentCoroutineContext().isActive) {
            val d = engine.check(pkg)
            if (!d.restricted) return
            if (d.blocked) { block(pkg, d); return }

            val a = prefs.appearanceNow()
            val warnMs = if (a.notifyWarn) a.warnMinutes * MINUTE_MS else 0L
            var wait = d.msUntilBlock
            if (warnMs > 0) {
                if (WarningPolicy.shouldWarn(d.msUntilBlock, warnMs)) {
                    val key = "$pkg|${d.dayEndMs}|$warnMs"
                    if (!prefs.wasWarned(key)) {
                        prefs.markWarned(key)
                        notifier.warn(InstalledApps.label(this, pkg), d.msUntilBlock / MINUTE_MS)
                    }
                } else wait = d.msUntilBlock - warnMs
            }
            delay(minOf(wait + 300, 30_000L).coerceAtLeast(500L))
        }
    }

    private fun block(pkg: String, d: Decision) {
        startActivity(
            Intent(this, BlockActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                .putExtra(BlockActivity.EXTRA_PKG, pkg)
                .putExtra(BlockActivity.EXTRA_CAUSE, d.cause?.name)
                .putExtra(BlockActivity.EXTRA_RESET_AT, d.dayEndMs),
        )
        watching = null // so returning to the app triggers a fresh check
    }

    override fun onInterrupt() { watchJob?.cancel(); watching = null }
    override fun onDestroy() { scope.cancel(); super.onDestroy() }
}
