package com.timewell.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.timewell.app.data.db.*
import com.timewell.core.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PersistenceTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val name = "test-timewell.db"

    private fun open() = Room.databaseBuilder(ctx, TimewellDatabase::class.java, name).build()

    @Before @After fun wipe() { ctx.deleteDatabase(name) }

    private val commitment = Commitment(
        "c1", 1000, 9999, AllowanceConfig(2 * HOUR_MS, mapOf("yt" to HOUR_MS, "ig" to 30 * MINUTE_MS)), setOf("wa", "dialer"),
    )

    @Test fun commitmentSurvivesProcessRestart() = runBlocking {
        var db = open()
        val (c, l) = commitment.toEntities()
        db.commitments().save(c, l)
        db.close() // simulates the process dying

        db = open()
        val back = db.commitments().latest()!!.toCore(db.commitments().limits("c1"))
        assertEquals(commitment, back)
        db.close()
    }

    @Test fun commitmentsAreImmutable() = runBlocking {
        val db = open()
        val (c, l) = commitment.toEntities()
        db.commitments().save(c, l)
        val loosened = c.copy(dailyBudgetMs = 5 * HOUR_MS)
        try { db.commitments().insert(loosened); fail("overwrite must be rejected") } catch (_: Exception) {}
        assertEquals(2 * HOUR_MS, db.commitments().latest()!!.dailyBudgetMs)
        db.close()
    }

    @Test fun duplicateIntervalsAreIgnored() = runBlocking {
        val db = open()
        val row = UsageInterval("yt", 10, 20).toEntity()
        db.intervals().insertAll(listOf(row, row))
        db.intervals().insertAll(listOf(row))
        assertEquals(1, db.intervals().count())
        db.close()
    }

    @Test fun intervalQueryReturnsOverlapsOnly() = runBlocking {
        val db = open()
        db.intervals().insertAll(listOf(UsageInterval("a", 0, 10), UsageInterval("a", 95, 110), UsageInterval("a", 200, 210)).map { it.toEntity() })
        assertEquals(1, db.intervals().between(100, 200).size)
        db.close()
    }

    @Test fun wipedIntervalTableDoesNotLoseCommitment() = runBlocking {
        val db = open()
        val (c, l) = commitment.toEntities()
        db.commitments().save(c, l)
        db.intervals().insertAll(listOf(UsageInterval("a", 0, 10).toEntity()))
        db.intervals().pruneBefore(Long.MAX_VALUE)
        assertEquals(0, db.intervals().count())
        assertNotNull(db.commitments().latest())
        db.close()
    }

    @Test fun duplicateAwardKeysCannotDoubleXp() = runBlocking {
        val db = open()
        val a = LedgerEntity("day:2026-03-05", "XP", 50, "Successful day", 1)
        db.gamification().insertAwards(listOf(a, a))
        db.gamification().insertAwards(listOf(a.copy(xp = 9999)))
        assertEquals(50, db.gamification().totalXp())
        db.close()
    }

    @Test fun dayResultsAreWriteOnce() = runBlocking {
        val db = open()
        db.gamification().insertDay(DayResultEntity("2026-03-05", "c1", success = false, verified = true))
        db.gamification().insertDay(DayResultEntity("2026-03-05", "c1", success = true, verified = true))
        assertFalse(db.gamification().days().single().success)
        db.close()
    }

    @Test fun coinBalanceIsEarnedMinusSpent() = runBlocking {
        val db = open()
        db.gamification().insertAwards(listOf(LedgerEntity("a", "XP", 50, "x", 1, coins = 120), LedgerEntity("b", "XP", 0, "y", 2, coins = 30)))
        db.shop().insert(PurchaseEntity("theme_violet", 100, 3))
        db.shop().insert(PurchaseEntity("theme_violet", 100, 4)) // second purchase of the same item is ignored
        assertEquals(150, db.gamification().earnedCoins())
        assertEquals(100, db.shop().spent())
        db.close()
    }

    @Test fun abandonedFocusSessionStaysAbandoned() = runBlocking {
        val db = open()
        db.focus().insert(FocusSessionEntity("f1", 0, 1800000, false))
        db.focus().abandon("f1")
        assertTrue(db.focus().all().single().abandoned)
        db.close()
    }

    @Test fun corruptDatabaseIsSetAsideAndAFreshOneOpens() = runBlocking {
        val f = ctx.getDatabasePath(name)
        f.parentFile?.mkdirs()
        f.writeBytes(ByteArray(4096) { 7 }) // garbage, not a SQLite file
        DatabaseGuard.ensureHealthy(ctx, name)
        assertTrue(DatabaseGuard.recoveredAt(ctx) > 0)
        assertTrue(f.parentFile!!.listFiles()!!.any { it.name.startsWith("$name.corrupt-") })
        val db = open()
        assertEquals(0, db.intervals().count()) // fresh and usable
        db.close()
        f.parentFile!!.listFiles()!!.filter { it.name.startsWith("$name.corrupt-") }.forEach { it.delete() }
    }
}
