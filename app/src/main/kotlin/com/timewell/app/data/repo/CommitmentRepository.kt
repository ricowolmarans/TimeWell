package com.timewell.app.data.repo

import com.timewell.app.data.db.CommitmentDao
import com.timewell.app.data.db.toCore
import com.timewell.app.data.db.toEntities
import com.timewell.app.data.prefs.PrefsStore
import com.timewell.app.data.usage.ClockProvider
import com.timewell.core.*
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CommitmentRepository @Inject constructor(
    private val dao: CommitmentDao,
    private val clock: ClockProvider,
    private val prefs: PrefsStore,
) {
    /**
     * If the database lost the commitment (corruption recovery), it is restored from its DataStore mirror,
     * so a broken database can never be used to escape a lock.
     */
    suspend fun latest(): Commitment? {
        dao.latest()?.let { return it.toCore(dao.limits(it.id)) }
        val mirrored = prefs.mirror()?.let { CommitmentCodec.decode(it) } ?: return null
        val (c, l) = mirrored.toEntities()
        try { dao.save(c, l) } catch (_: Exception) { /* already there */ }
        return mirrored
    }

    suspend fun all(): List<Commitment> = dao.all().map { it.toCore(dao.limits(it.id)) }

    /** Validation and the 7-day lock live in core; this only persists an accepted result. */
    suspend fun create(allowance: AllowanceConfig, essentials: Set<String>, neverBlock: Set<String>): CommitResult {
        val now = clock.read().nowMs
        val result = CommitmentPolicy.create(UUID.randomUUID().toString(), now, ZoneId.systemDefault(), latest(), allowance, essentials, neverBlock)
        if (result is CommitResult.Ok) {
            val (c, l) = result.commitment.toEntities()
            dao.save(c, l)
            prefs.setMirror(CommitmentCodec.encode(result.commitment))
        }
        return result
    }
}
