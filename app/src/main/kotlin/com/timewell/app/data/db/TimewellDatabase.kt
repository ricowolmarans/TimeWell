package com.timewell.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CommitmentEntity::class, AppLimitEntity::class, UsageIntervalEntity::class,
        DayResultEntity::class, LedgerEntity::class, PurchaseEntity::class, FocusSessionEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
abstract class TimewellDatabase : RoomDatabase() {
    abstract fun commitments(): CommitmentDao
    abstract fun intervals(): UsageIntervalDao
    abstract fun gamification(): GamificationDao
    abstract fun shop(): ShopDao
    abstract fun focus(): FocusDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `day_results` (`dateIso` TEXT NOT NULL, `commitmentId` TEXT NOT NULL, `success` INTEGER NOT NULL, `verified` INTEGER NOT NULL, PRIMARY KEY(`dateIso`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `ledger` (`awardKey` TEXT NOT NULL, `kind` TEXT NOT NULL, `xp` INTEGER NOT NULL, `label` TEXT NOT NULL, `atMs` INTEGER NOT NULL, PRIMARY KEY(`awardKey`))")
            }
        }
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `day_results` ADD COLUMN `usedMs` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `day_results` ADD COLUMN `challengePassed` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `ledger` ADD COLUMN `coins` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `ledger` ADD COLUMN `sourceId` TEXT NOT NULL DEFAULT ''")
                db.execSQL("CREATE TABLE IF NOT EXISTS `purchases` (`itemId` TEXT NOT NULL, `cost` INTEGER NOT NULL, `atMs` INTEGER NOT NULL, PRIMARY KEY(`itemId`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `focus_sessions` (`id` TEXT NOT NULL, `startMs` INTEGER NOT NULL, `plannedMs` INTEGER NOT NULL, `abandoned` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            }
        }
        /** Every schema bump adds a Migration here. No destructive fallback: commitments must survive. */
        val MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3)
    }
}
