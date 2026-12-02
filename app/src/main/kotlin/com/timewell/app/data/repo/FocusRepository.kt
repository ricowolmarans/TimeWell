package com.timewell.app.data.repo

import com.timewell.app.data.db.FocusDao
import com.timewell.app.data.db.FocusSessionEntity
import com.timewell.app.data.usage.ClockProvider
import com.timewell.core.FocusRules
import com.timewell.core.FocusSession
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

sealed interface StartResult {
    data class Ok(val session: FocusSession) : StartResult
    data object BadLength : StartResult
    data object NoCommitment : StartResult
    data object AlreadyActive : StartResult
}

@Singleton
class FocusRepository @Inject constructor(
    private val dao: FocusDao,
    private val clock: ClockProvider,
    private val commitments: CommitmentRepository,
) {
    private fun FocusSessionEntity.toCore() = FocusSession(id, startMs, plannedMs, abandoned)

    suspend fun sessions(): List<FocusSession> = dao.all().map { it.toCore() }
    suspend fun active(nowMs: Long): FocusSession? = sessions().firstOrNull { FocusRules.isActive(it, nowMs) }

    /** Needs a sealed commitment: focus time only means something when restricted apps are actually enforced. */
    suspend fun start(plannedMs: Long): StartResult {
        if (!FocusRules.validPlan(plannedMs)) return StartResult.BadLength
        if (commitments.latest() == null) return StartResult.NoCommitment
        val now = clock.read().nowMs
        if (active(now) != null) return StartResult.AlreadyActive
        val s = FocusSession(UUID.randomUUID().toString(), now, plannedMs)
        dao.insert(FocusSessionEntity(s.id, s.startMs, s.plannedMs, false))
        return StartResult.Ok(s)
    }

    /** Leaving early is always allowed. It just pays nothing. Your weekly commitment is not affected. */
    suspend fun abandon(id: String) = dao.abandon(id)
}
