package com.timewell.app.di

import android.content.Context
import androidx.room.Room
import com.timewell.app.data.db.*
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    private const val NAME = "timewell.db"

    @Provides @Singleton
    fun db(@ApplicationContext ctx: Context): TimewellDatabase {
        DatabaseGuard.ensureHealthy(ctx, NAME)
        return Room.databaseBuilder(ctx, TimewellDatabase::class.java, NAME)
            .addMigrations(*TimewellDatabase.MIGRATIONS)
            .build()
    }

    @Provides fun commitmentDao(db: TimewellDatabase): CommitmentDao = db.commitments()
    @Provides fun intervalDao(db: TimewellDatabase): UsageIntervalDao = db.intervals()
    @Provides fun gamificationDao(db: TimewellDatabase): GamificationDao = db.gamification()
    @Provides fun shopDao(db: TimewellDatabase): ShopDao = db.shop()
    @Provides fun focusDao(db: TimewellDatabase): FocusDao = db.focus()
}
