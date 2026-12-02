package com.timewell.app.data.usage

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import com.timewell.app.data.prefs.PrefsStore
import com.timewell.core.ClockReading
import com.timewell.core.DayWindow
import com.timewell.core.TrustedClock
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Every rule decision uses this, never System.currentTimeMillis() directly. */
@Singleton
class ClockProvider @Inject constructor(
    @ApplicationContext private val ctx: Context,
    private val prefs: PrefsStore,
) {
    suspend fun read(): ClockReading {
        // BOOT_COUNT can be unavailable (-1) on some ROMs; TrustedClock still copes because elapsed time then goes backwards.
        val boot = Settings.Global.getInt(ctx.contentResolver, Settings.Global.BOOT_COUNT, -1).toString()
        val r = TrustedClock.read(prefs.anchor(), System.currentTimeMillis(), SystemClock.elapsedRealtime(), boot)
        prefs.setAnchor(r.anchor)
        if (r.tamperSuspected) {
            prefs.bumpTamper()
            // A tampered clock makes that day's data untrustworthy: it can't earn XP.
            val day = DayWindow.containing(r.nowMs, ZoneId.systemDefault())
            prefs.addGap(day.startMs, day.endMs)
        }
        return r
    }
}
