package com.timewell.app.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.hilt.work.HiltWorker
import androidx.work.*
import com.timewell.app.data.repo.GamificationRepository
import com.timewell.app.data.repo.RestrictionRepository
import com.timewell.app.notify.AlertsChecker
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

@HiltWorker
class UsageSyncWorker @AssistedInject constructor(
    @Assisted ctx: Context,
    @Assisted params: WorkerParameters,
    private val restrictions: RestrictionRepository,
    private val game: GamificationRepository,
    private val alerts: AlertsChecker,
) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result =
        try {
            val snap = restrictions.snapshot()
            game.process()
            alerts.run(snap)
            Result.success()
        } catch (e: Exception) { Result.retry() }
}

object SyncScheduler {
    private const val PERIODIC = "usage-sync"
    private const val ONCE = "usage-sync-now"

    /** 15 min is WorkManager's floor. It keeps data fresh and re-arms things; the precise triggers are NextCheck alarms. */
    fun schedule(ctx: Context) {
        val req = PeriodicWorkRequestBuilder<UsageSyncWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun syncNow(ctx: Context) {
        WorkManager.getInstance(ctx).enqueueUniqueWork(ONCE, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<UsageSyncWorker>().build())
    }
}

/** Reboot, clock change, time-zone change and app update all re-arm work and force a fresh sync. */
class SystemEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        SyncScheduler.schedule(context)
        SyncScheduler.syncNow(context)
    }
}
