package com.timewell.app.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.timewell.core.ClockAnchor
import com.timewell.core.TimeGap
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.store by preferencesDataStore("timewell_prefs")

/** themeMode: 0 = follow system, 1 = dark (default), 2 = light. */
data class Appearance(
    val themeMode: Int = 1,
    val theme: String = "theme_cyan",
    val avatar: String = "avatar_hex",
    val layout: String = "layout_command",
    val frame: String = "frame_thin",
    val badge: String = "badge_outline",
    val wallpaper: String = "",
    val warnMinutes: Int = 5,
    val notifyWarn: Boolean = true,
    val notifyService: Boolean = true,
    val notifyWeekly: Boolean = true,
)

@Singleton
class PrefsStore @Inject constructor(@ApplicationContext private val ctx: Context) {
    private object K {
        val cursor = longPreferencesKey("collect_cursor")
        val wall = longPreferencesKey("anchor_wall")
        val elapsed = longPreferencesKey("anchor_elapsed")
        val boot = stringPreferencesKey("anchor_boot")
        val tamper = intPreferencesKey("tamper_count")
        val lastOk = longPreferencesKey("last_ok_sync")
        val noAccessSince = longPreferencesKey("no_access_since")
        val gaps = stringPreferencesKey("gaps")
        val firstData = longPreferencesKey("first_data_ms")
        val ceremonySeen = stringPreferencesKey("ceremony_seen")
        val ceremonyNotified = stringPreferencesKey("ceremony_notified")
        val recoveryHandled = longPreferencesKey("recovery_handled")
        val mirror = stringPreferencesKey("commitment_mirror")
        val suspended = stringSetPreferencesKey("suspended_pkgs")
        val warned = stringSetPreferencesKey("warned_keys")
        val alertAt = longPreferencesKey("service_alert_at")
        val essentials = stringSetPreferencesKey("essentials_draft")
        val onboarded = booleanPreferencesKey("onboarded")
        val hardened = booleanPreferencesKey("do_hardened")
        val releaseAt = longPreferencesKey("release_requested_at")
        val themeMode = intPreferencesKey("theme_mode")
        val theme = stringPreferencesKey("theme_id")
        val avatar = stringPreferencesKey("avatar_id")
        val layout = stringPreferencesKey("layout_id")
        val frame = stringPreferencesKey("frame_id")
        val badge = stringPreferencesKey("badge_id")
        val wallpaper = stringPreferencesKey("wallpaper_id")
        val warnMin = intPreferencesKey("warn_minutes")
        val nWarn = booleanPreferencesKey("notify_warn")
        val nService = booleanPreferencesKey("notify_service")
        val nWeekly = booleanPreferencesKey("notify_weekly")
    }

    // ---- collection / clock ----
    suspend fun cursor(): Long? = ctx.store.data.first()[K.cursor]
    suspend fun setCursor(v: Long?) { ctx.store.edit { if (v == null) it.remove(K.cursor) else it[K.cursor] = v } }

    suspend fun anchor(): ClockAnchor? {
        val p = ctx.store.data.first()
        val w = p[K.wall] ?: return null
        return ClockAnchor(w, p[K.elapsed] ?: return null, p[K.boot] ?: return null)
    }
    suspend fun setAnchor(a: ClockAnchor) { ctx.store.edit { it[K.wall] = a.wallMs; it[K.elapsed] = a.elapsedMs; it[K.boot] = a.bootId } }

    suspend fun tamperCount(): Int = ctx.store.data.first()[K.tamper] ?: 0
    suspend fun bumpTamper() { ctx.store.edit { it[K.tamper] = (it[K.tamper] ?: 0) + 1 } }

    suspend fun lastOkSync(): Long? = ctx.store.data.first()[K.lastOk]
    suspend fun setLastOkSync(v: Long) { ctx.store.edit { it[K.lastOk] = v } }

    suspend fun noAccessSince(): Long? = ctx.store.data.first()[K.noAccessSince]
    suspend fun setNoAccessSince(v: Long?) { ctx.store.edit { if (v == null) it.remove(K.noAccessSince) else it[K.noAccessSince] = v } }

    /** Earliest moment we have trustworthy usage data for. Days before it show as "no data", never as zero. */
    suspend fun firstDataMs(): Long? = ctx.store.data.first()[K.firstData]
    suspend fun setFirstDataMs(v: Long) { ctx.store.edit { it[K.firstData] = v } }

    /** Closed gaps plus, if usage access is currently off, an open gap up to [nowMs]. */
    suspend fun gaps(nowMs: Long): List<TimeGap> {
        val p = ctx.store.data.first()
        val closed = (p[K.gaps] ?: "").split(';').filter { it.contains('-') }.mapNotNull {
            val (s, e) = it.split('-'); val a = s.toLongOrNull(); val b = e.toLongOrNull()
            if (a != null && b != null) TimeGap(a, b) else null
        }
        return closed + listOfNotNull(p[K.noAccessSince]?.let { TimeGap(it, nowMs) })
    }
    suspend fun addGap(startMs: Long, endMs: Long) {
        if (endMs <= startMs) return
        ctx.store.edit {
            val existing = (it[K.gaps] ?: "").split(';').filter { s -> s.isNotBlank() }
            it[K.gaps] = (existing + "$startMs-$endMs").takeLast(100).joinToString(";")
        }
    }

    // ---- recovery / mirror ----
    suspend fun recoveryHandled(): Long = ctx.store.data.first()[K.recoveryHandled] ?: 0L
    suspend fun setRecoveryHandled(v: Long) { ctx.store.edit { it[K.recoveryHandled] = v } }
    suspend fun mirror(): String? = ctx.store.data.first()[K.mirror]
    suspend fun setMirror(v: String) { ctx.store.edit { it[K.mirror] = v } }

    // ---- ceremony / alerts ----
    suspend fun ceremonySeen(): String? = ctx.store.data.first()[K.ceremonySeen]
    suspend fun setCeremonySeen(id: String) { ctx.store.edit { it[K.ceremonySeen] = id } }
    suspend fun ceremonyNotified(): String? = ctx.store.data.first()[K.ceremonyNotified]
    suspend fun setCeremonyNotified(id: String) { ctx.store.edit { it[K.ceremonyNotified] = id } }
    suspend fun alertAt(): Long = ctx.store.data.first()[K.alertAt] ?: 0L
    suspend fun setAlertAt(v: Long) { ctx.store.edit { it[K.alertAt] = v } }
    suspend fun wasWarned(key: String): Boolean = key in (ctx.store.data.first()[K.warned] ?: emptySet())
    suspend fun markWarned(key: String) { ctx.store.edit { it[K.warned] = ((it[K.warned] ?: emptySet()) + key).toList().takeLast(60).toSet() } }

    // ---- Device Owner bookkeeping ----
    suspend fun suspended(): Set<String> = ctx.store.data.first()[K.suspended] ?: emptySet()
    suspend fun setSuspended(s: Set<String>) { ctx.store.edit { it[K.suspended] = s } }
    suspend fun hardened(): Boolean = ctx.store.data.first()[K.hardened] ?: false
    suspend fun setHardened(v: Boolean) { ctx.store.edit { it[K.hardened] = v } }

    suspend fun releaseRequestedAt(): Long? = ctx.store.data.first()[K.releaseAt]
    suspend fun setReleaseRequestedAt(v: Long?) { ctx.store.edit { if (v == null) it.remove(K.releaseAt) else it[K.releaseAt] = v } }

    // ---- onboarding ----
    suspend fun onboarded(): Boolean = ctx.store.data.first()[K.onboarded] ?: false
    val onboardedFlow: Flow<Boolean> = ctx.store.data.map { it[K.onboarded] ?: false }
    suspend fun setOnboarded(v: Boolean) { ctx.store.edit { it[K.onboarded] = v } }
    suspend fun essentials(): Set<String>? = ctx.store.data.first()[K.essentials]
    suspend fun setEssentials(s: Set<String>) { ctx.store.edit { it[K.essentials] = s } }

    // ---- appearance & notification preferences ----
    val appearance: Flow<Appearance> = ctx.store.data.map { p ->
        val d = Appearance()
        Appearance(
            p[K.themeMode] ?: d.themeMode, p[K.theme] ?: d.theme, p[K.avatar] ?: d.avatar, p[K.layout] ?: d.layout,
            p[K.frame] ?: d.frame, p[K.badge] ?: d.badge, p[K.wallpaper] ?: d.wallpaper, p[K.warnMin] ?: d.warnMinutes,
            p[K.nWarn] ?: d.notifyWarn, p[K.nService] ?: d.notifyService, p[K.nWeekly] ?: d.notifyWeekly,
        )
    }
    suspend fun appearanceNow(): Appearance = appearance.first()
    suspend fun setAppearance(a: Appearance) {
        ctx.store.edit {
            it[K.themeMode] = a.themeMode; it[K.theme] = a.theme; it[K.avatar] = a.avatar; it[K.layout] = a.layout
            it[K.frame] = a.frame; it[K.badge] = a.badge; it[K.wallpaper] = a.wallpaper; it[K.warnMin] = a.warnMinutes
            it[K.nWarn] = a.notifyWarn; it[K.nService] = a.notifyService; it[K.nWeekly] = a.notifyWeekly
        }
    }
}
