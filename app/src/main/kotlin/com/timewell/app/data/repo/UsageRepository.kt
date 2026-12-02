package com.timewell.app.data.repo

import android.content.Context
import com.timewell.app.data.db.DatabaseGuard
import com.timewell.app.data.db.UsageIntervalDao
import com.timewell.app.data.db.toCore
import com.timewell.app.data.db.toEntity
import com.timewell.app.data.prefs.PrefsStore
import com.timewell.app.data.usage.ClockProvider
import com.timewell.app.data.usage.UsageStatsSource
import com.timewell.core.*
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SyncResult {
    /** Permission missing: usage is UNKNOWN, which is not the same as zero. */
    data object NoPermission : SyncResult
    data class Ok(val nowMs: Long, val newIntervals: Int, val stillOpen: Map<String, Long>) : SyncResult
}

@Singleton
class UsageRepository @Inject constructor(
    @ApplicationContext private val ctx: Context,
    private val source: UsageStatsSource,
    private val dao: UsageIntervalDao,
    private val prefs: PrefsStore,
    private val clock: ClockProvider,
) {
    companion object {
        /** First run / wiped database: Android keeps roughly a week of events, so rebuild from there. */
        const val LOOKBACK_MS = 7 * 24 * HOUR_MS
        const val RETENTION_MS = 400L * 24 * HOUR_MS
        const val STALE_MS = 6 * 24 * HOUR_MS
    }

    suspend fun sync(): SyncResult {
        val now = clock.read().nowMs
        if (!source.hasAccess()) {
            if (prefs.noAccessSince() == null) prefs.setNoAccessSince(prefs.lastOkSync() ?: now)
            return SyncResult.NoPermission
        }
        prefs.noAccessSince()?.let { prefs.addGap(it, now); prefs.setNoAccessSince(null) }

        // The database was corrupt and replaced: rebuild what Android still remembers, and forget older "history".
        val recovered = DatabaseGuard.recoveredAt(ctx)
        if (recovered > prefs.recoveryHandled()) {
            prefs.setCursor(null)
            prefs.setFirstDataMs(now - LOOKBACK_MS)
            prefs.setRecoveryHandled(recovered)
        }

        val cursor = prefs.cursor()
        if (cursor != null && now - cursor > STALE_MS) prefs.addGap(cursor, now)

        val from = (cursor ?: (now - LOOKBACK_MS)).coerceAtMost(now)
        if (prefs.firstDataMs() == null) prefs.setFirstDataMs(from)
        val fold = EventFolder.fold(source.rawEvents(from, now), now)
        dao.insertAll(fold.closed.map { it.toEntity() })
        prefs.setCursor(fold.resumeFromMs)
        prefs.setLastOkSync(now)
        dao.pruneBefore(now - RETENTION_MS)
        return SyncResult.Ok(now, fold.closed.size, fold.stillOpen)
    }

    /** Settings > Recovery: re-read everything Android still has. Safe: duplicates are ignored. */
    suspend fun rebuildFromSystem(): SyncResult {
        prefs.setCursor(null)
        return sync()
    }

    suspend fun intervals(fromMs: Long, toMs: Long): List<UsageInterval> = dao.between(fromMs, toMs).map { it.toCore() }
}
