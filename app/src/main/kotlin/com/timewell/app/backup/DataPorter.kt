package com.timewell.app.backup

import com.timewell.app.data.db.*
import com.timewell.app.data.prefs.PrefsStore
import com.timewell.app.data.repo.UsageRepository
import com.timewell.app.data.usage.ClockProvider
import com.timewell.core.HOUR_MS
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

data class ImportReport(val ok: Boolean, val message: String)

/**
 * Local export and backup in one file format (JSON, written wherever the user picks).
 * Restore is deliberately ADDITIVE: it never deletes or edits anything, never restores a commitment that is
 * still locked, and carries a checksum so casual edits (adding XP by hand) are rejected.
 * The checksum deters casual tampering. It is not cryptographic security: this is a single-user local app.
 */
@Singleton
class DataPorter @Inject constructor(
    private val db: TimewellDatabase,
    private val prefs: PrefsStore,
    private val usage: UsageRepository,
    private val clock: ClockProvider,
) {
    private companion object {
        const val FORMAT = "timewell-backup"
        const val SALT = "timewell.local.backup.v1"
        const val INTERVAL_DAYS = 90
    }

    private fun checksum(payload: String): String =
        MessageDigest.getInstance("SHA-256").digest((payload + SALT).toByteArray()).joinToString("") { "%02x".format(it) }

    suspend fun export(): String {
        val now = clock.read().nowMs
        val p = JSONObject()
        p.put("exportedAt", now)
        p.put("commitments", JSONArray().apply {
            db.commitments().all().forEach { c ->
                put(JSONObject().put("id", c.id).put("startMs", c.startMs).put("endMs", c.endMs)
                    .put("budgetMs", c.dailyBudgetMs).put("essentials", c.essentials)
                    .put("limits", JSONArray().apply { db.commitments().limits(c.id).forEach { l -> put(JSONObject().put("p", l.packageName).put("l", l.limitMs)) } }))
            }
        })
        p.put("days", JSONArray().apply {
            db.gamification().days().forEach { d ->
                put(JSONObject().put("d", d.dateIso).put("c", d.commitmentId).put("s", d.success).put("v", d.verified).put("u", d.usedMs).put("p", d.challengePassed))
            }
        })
        p.put("ledger", JSONArray().apply {
            db.gamification().ledger().forEach { l ->
                put(JSONObject().put("k", l.awardKey).put("kind", l.kind).put("xp", l.xp).put("label", l.label).put("at", l.atMs).put("coins", l.coins).put("src", l.sourceId))
            }
        })
        p.put("purchases", JSONArray().apply { db.shop().all().forEach { put(JSONObject().put("id", it.itemId).put("cost", it.cost).put("at", it.atMs)) } })
        p.put("focus", JSONArray().apply {
            db.focus().all().forEach { put(JSONObject().put("id", it.id).put("s", it.startMs).put("m", it.plannedMs).put("a", it.abandoned)) }
        })
        p.put("usage90d", JSONArray().apply {
            usage.intervals(now - INTERVAL_DAYS * 24 * HOUR_MS, now).forEach { put(JSONObject().put("p", it.packageName).put("s", it.startMs).put("e", it.endMs)) }
        })
        val a = prefs.appearanceNow()
        p.put("appearance", JSONObject().put("themeMode", a.themeMode).put("theme", a.theme).put("avatar", a.avatar)
            .put("layout", a.layout).put("frame", a.frame).put("badge", a.badge).put("wallpaper", a.wallpaper))
        val payload = p.toString()
        return JSONObject().put("format", FORMAT).put("version", 1).put("checksum", checksum(payload)).put("payload", payload).toString(2)
    }

    suspend fun restore(json: String): ImportReport {
        val root = try { JSONObject(json) } catch (e: Exception) { return ImportReport(false, "That isn't a TIMEWELL backup.") }
        if (root.optString("format") != FORMAT || root.optInt("version") != 1) return ImportReport(false, "Unsupported backup format.")
        val payload = root.optString("payload")
        if (checksum(payload) != root.optString("checksum")) return ImportReport(false, "Backup failed its integrity check, so it was not restored.")

        val p = JSONObject(payload)
        val now = clock.read().nowMs
        var commitments = 0; var skippedLocked = 0

        p.getJSONArray("commitments").let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                if (o.getLong("endMs") > now) { skippedLocked++; continue }  // never import a live lock
                val limits = o.getJSONArray("limits")
                try {
                    db.commitments().save(
                        CommitmentEntity(o.getString("id"), o.getLong("startMs"), o.getLong("endMs"), o.getLong("budgetMs"), o.getString("essentials")),
                        (0 until limits.length()).map { AppLimitEntity(o.getString("id"), limits.getJSONObject(it).getString("p"), limits.getJSONObject(it).getLong("l")) },
                    )
                    commitments++
                } catch (_: Exception) { /* already present: commitments are immutable */ }
            }
        }
        db.gamification().insertDays(p.getJSONArray("days").let { a -> (0 until a.length()).map { a.getJSONObject(it).let { o ->
            DayResultEntity(o.getString("d"), o.getString("c"), o.getBoolean("s"), o.getBoolean("v"), o.optLong("u"), o.optBoolean("p")) } } })
        db.gamification().insertAwards(p.getJSONArray("ledger").let { a -> (0 until a.length()).map { a.getJSONObject(it).let { o ->
            LedgerEntity(o.getString("k"), o.getString("kind"), o.getInt("xp"), o.getString("label"), o.getLong("at"), o.optInt("coins"), o.optString("src")) } } })
        db.shop().insertAll(p.getJSONArray("purchases").let { a -> (0 until a.length()).map { a.getJSONObject(it).let { o -> PurchaseEntity(o.getString("id"), o.getInt("cost"), o.getLong("at")) } } })
        db.focus().insertAll(p.getJSONArray("focus").let { a -> (0 until a.length()).map { a.getJSONObject(it).let { o -> FocusSessionEntity(o.getString("id"), o.getLong("s"), o.getLong("m"), o.getBoolean("a")) } } })
        db.intervals().insertAll(p.getJSONArray("usage90d").let { a -> (0 until a.length()).map { a.getJSONObject(it).let { o -> UsageIntervalEntity(packageName = o.getString("p"), startMs = o.getLong("s"), endMs = o.getLong("e")) } } })

        val ap = p.getJSONObject("appearance"); val cur = prefs.appearanceNow()
        prefs.setAppearance(cur.copy(themeMode = ap.optInt("themeMode", cur.themeMode), theme = ap.optString("theme", cur.theme), avatar = ap.optString("avatar", cur.avatar),
            layout = ap.optString("layout", cur.layout), frame = ap.optString("frame", cur.frame), badge = ap.optString("badge", cur.badge), wallpaper = ap.optString("wallpaper", cur.wallpaper)))
        return ImportReport(true, "Restored. $commitments past commitment(s) added" + if (skippedLocked > 0) ", $skippedLocked still-locked one skipped on purpose." else ".")
    }
}
