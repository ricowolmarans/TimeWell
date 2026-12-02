package com.timewell.app.data.db

import androidx.room.*

@Dao
interface CommitmentDao {
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(c: CommitmentEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertLimits(l: List<AppLimitEntity>)
    @Query("SELECT * FROM commitments ORDER BY startMs DESC LIMIT 1") suspend fun latest(): CommitmentEntity?
    @Query("SELECT * FROM commitments ORDER BY startMs DESC") suspend fun all(): List<CommitmentEntity>
    @Query("SELECT * FROM app_limits WHERE commitmentId = :id") suspend fun limits(id: String): List<AppLimitEntity>

    @Transaction
    suspend fun save(c: CommitmentEntity, limits: List<AppLimitEntity>) { insert(c); insertLimits(limits) }
}

@Dao
interface UsageIntervalDao {
    /** Same (package,start,end) twice is silently ignored, so re-reading events is idempotent. */
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertAll(rows: List<UsageIntervalEntity>)
    @Query("SELECT * FROM usage_intervals WHERE endMs > :from AND startMs < :to") suspend fun between(from: Long, to: Long): List<UsageIntervalEntity>
    @Query("DELETE FROM usage_intervals WHERE endMs < :before") suspend fun pruneBefore(before: Long): Int
    @Query("SELECT COUNT(*) FROM usage_intervals") suspend fun count(): Int
}

@Dao
interface GamificationDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertDay(d: DayResultEntity)
    @Query("SELECT * FROM day_results") suspend fun days(): List<DayResultEntity>
    @Query("SELECT COUNT(*) FROM day_results WHERE dateIso = :iso") suspend fun hasDay(iso: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertAwards(a: List<LedgerEntity>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertDays(d: List<DayResultEntity>)
    @Query("SELECT * FROM ledger ORDER BY atMs DESC") suspend fun ledger(): List<LedgerEntity>
    @Query("SELECT awardKey FROM ledger") suspend fun keys(): List<String>
    @Query("SELECT COALESCE(SUM(xp), 0) FROM ledger") suspend fun totalXp(): Int
    @Query("SELECT COALESCE(SUM(coins), 0) FROM ledger") suspend fun earnedCoins(): Int
    @Query("SELECT * FROM ledger WHERE sourceId = :id") suspend fun ledgerFor(id: String): List<LedgerEntity>
}

@Dao
interface ShopDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(p: PurchaseEntity): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertAll(p: List<PurchaseEntity>)
    @Query("SELECT * FROM purchases") suspend fun all(): List<PurchaseEntity>
    @Query("SELECT COALESCE(SUM(cost), 0) FROM purchases") suspend fun spent(): Int
}

@Dao
interface FocusDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(s: FocusSessionEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertAll(s: List<FocusSessionEntity>)
    @Query("SELECT * FROM focus_sessions ORDER BY startMs DESC") suspend fun all(): List<FocusSessionEntity>
    @Query("UPDATE focus_sessions SET abandoned = 1 WHERE id = :id") suspend fun abandon(id: String)
}
