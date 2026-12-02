package com.timewell.app.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File

/**
 * Runs before Room opens the file. A corrupt database is set aside (never deleted) and a fresh one starts.
 * The active commitment survives via its mirror in DataStore, and usage is rebuilt from Android's own event log.
 */
object DatabaseGuard {
    private const val FLAGS = "tw_flags"
    private const val KEY = "db_recovered_at"

    fun ensureHealthy(ctx: Context, name: String) {
        val f = ctx.getDatabasePath(name)
        if (!f.exists()) return
        val ok = try {
            SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery("PRAGMA integrity_check", null).use { it.moveToFirst() && it.getString(0) == "ok" }
            }
        } catch (e: Exception) { false }
        if (!ok) {
            f.renameTo(File(f.path + ".corrupt-" + System.currentTimeMillis()))
            File(f.path + "-wal").delete(); File(f.path + "-shm").delete()
            ctx.getSharedPreferences(FLAGS, Context.MODE_PRIVATE).edit().putLong(KEY, System.currentTimeMillis()).apply()
        }
    }

    fun recoveredAt(ctx: Context): Long = ctx.getSharedPreferences(FLAGS, Context.MODE_PRIVATE).getLong(KEY, 0L)
}
