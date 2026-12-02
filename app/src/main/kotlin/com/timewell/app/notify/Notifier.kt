package com.timewell.app.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.timewell.app.MainActivity
import com.timewell.app.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class Notifier @Inject constructor(@ApplicationContext private val ctx: Context) {
    private companion object {
        const val WARN = "warnings"
        const val STATUS = "status"
    }

    init {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(WARN, "Limit warnings", NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(STATUS, "Status and reports", NotificationManager.IMPORTANCE_DEFAULT))
    }

    fun canPost(): Boolean = Build.VERSION.SDK_INT < 33 ||
        ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun open(): PendingIntent =
        PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun post(id: Int, channel: String, title: String, text: String, tap: PendingIntent = open()) {
        if (!canPost()) return
        val n = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_stat_timewell).setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(tap).setAutoCancel(true).build()
        ctx.getSystemService(NotificationManager::class.java).notify(id, n)
    }

    fun warn(appLabel: String, minutes: Long) =
        post(1001, WARN, "$appLabel is about to lock", "About ${minutes.coerceAtLeast(1)} min of allowance left. Then it's unavailable until the 06:00 reset.")

    fun enforcementOff(detail: String) = post(
        1002, STATUS, "TIMEWELL can't enforce right now", detail,
        PendingIntent.getActivity(ctx, 1, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), PendingIntent.FLAG_IMMUTABLE),
    )

    fun weeklyReady() = post(1003, STATUS, "Your week is complete", "Your weekly report is ready. Review it, then lock in your next commitment.")
}
