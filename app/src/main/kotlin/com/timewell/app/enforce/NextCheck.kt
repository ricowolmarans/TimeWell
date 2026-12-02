package com.timewell.app.enforce

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.timewell.app.data.repo.RestrictionRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Wakes the app at the moment a limit will be hit (and at the 06:00 reset), so enforcement
 * doesn't depend on a foreground service or on polling. Uses an inexact-while-idle alarm: no special permission.
 */
object NextCheck {
    fun schedule(ctx: Context, atTrustedMs: Long, nowTrustedMs: Long) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(ctx, 7, Intent(ctx, NextCheckReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val wall = System.currentTimeMillis() + (atTrustedMs - nowTrustedMs).coerceAtLeast(1_000L)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, wall, pi)
    }
}

@EntryPoint @InstallIn(SingletonComponent::class)
interface NextCheckEntry { fun restrictions(): RestrictionRepository }

class NextCheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val repo = EntryPointAccessors.fromApplication(context.applicationContext, NextCheckEntry::class.java).restrictions()
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try { repo.snapshot() } catch (_: Exception) { } finally { pending.finish() }
        }
    }
}
