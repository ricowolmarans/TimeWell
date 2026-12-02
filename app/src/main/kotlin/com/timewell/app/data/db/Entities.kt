package com.timewell.app.data.db

import androidx.room.*

/** Commitments are immutable history rows: inserted once (ABORT on conflict), never updated. */
@Entity(tableName = "commitments")
data class CommitmentEntity(
    @PrimaryKey val id: String,
    val startMs: Long,
    val endMs: Long,
    val dailyBudgetMs: Long,
    val essentials: String, // newline-separated package names (package names never contain newlines)
)

@Entity(
    tableName = "app_limits",
    primaryKeys = ["commitmentId", "packageName"],
    foreignKeys = [ForeignKey(CommitmentEntity::class, ["id"], ["commitmentId"], onDelete = ForeignKey.CASCADE)],
)
data class AppLimitEntity(val commitmentId: String, val packageName: String, val limitMs: Long)

@Entity(
    tableName = "usage_intervals",
    indices = [Index(value = ["packageName", "startMs", "endMs"], unique = true), Index("startMs")],
)
data class UsageIntervalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val startMs: Long,
    val endMs: Long,
)

/** One row per completed, countable day. Written once and never changed. */
@Entity(tableName = "day_results")
data class DayResultEntity(
    @PrimaryKey val dateIso: String,
    val commitmentId: String,
    val success: Boolean,
    val verified: Boolean,
    @ColumnInfo(defaultValue = "0") val usedMs: Long = 0,
    @ColumnInfo(defaultValue = "0") val challengePassed: Boolean = false,
)

/** XP / coin awards and achievements. The primary key is the idempotency key, so a duplicate award is impossible. */
@Entity(tableName = "ledger")
data class LedgerEntity(
    @PrimaryKey val awardKey: String,
    val kind: String,
    val xp: Int,
    val label: String,
    val atMs: Long,
    @ColumnInfo(defaultValue = "0") val coins: Int = 0,
    @ColumnInfo(defaultValue = "''") val sourceId: String = "",
)

@Entity(tableName = "purchases")
data class PurchaseEntity(@PrimaryKey val itemId: String, val cost: Int, val atMs: Long)

@Entity(tableName = "focus_sessions")
data class FocusSessionEntity(
    @PrimaryKey val id: String,
    val startMs: Long,
    val plannedMs: Long,
    val abandoned: Boolean,
)
