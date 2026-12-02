package com.timewell.app.data.usage

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import com.timewell.core.RawEvent
import com.timewell.core.RawEventType
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** The only class that touches UsageStatsManager. Everything past here is pure Kotlin. */
@Singleton
class UsageStatsSource @Inject constructor(@ApplicationContext private val ctx: Context) {

    fun hasAccess(): Boolean {
        val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        @Suppress("DEPRECATION")
        val mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun rawEvents(fromMs: Long, toMs: Long): List<RawEvent> {
        val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val events = usm.queryEvents(fromMs, toMs)
        val e = UsageEvents.Event()
        val out = ArrayList<RawEvent>()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            val type = when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> RawEventType.RESUMED
                UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> RawEventType.PAUSED
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> RawEventType.SCREEN_OFF
                UsageEvents.Event.DEVICE_SHUTDOWN -> RawEventType.SHUTDOWN
                else -> null
            } ?: continue
            out += RawEvent(e.packageName.orEmpty(), e.className.orEmpty(), type, e.timeStamp)
        }
        return out
    }
}
