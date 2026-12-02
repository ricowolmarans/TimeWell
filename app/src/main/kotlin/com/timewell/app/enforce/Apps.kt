package com.timewell.app.enforce

import android.content.Context
import android.content.Intent
import android.telecom.TelecomManager

data class AppInfo(val pkg: String, val label: String)

/** Packages that can never be restricted or blocked, resolved on-device (names differ per manufacturer). */
object ProtectedApps {
    private val KNOWN = setOf(
        "com.android.phone", "com.android.server.telecom", "com.android.emergency", "com.android.systemui",
        "com.android.settings", "com.google.android.dialer", "com.android.dialer", "com.android.contacts",
        "com.coloros.safecenter", "com.oplus.battery",
    )

    fun resolve(ctx: Context): Set<String> {
        val out = HashSet(KNOWN)
        out += ctx.packageName
        (ctx.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager)?.defaultDialerPackage?.let { out += it }
        val pm = ctx.packageManager
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            .forEach { out += it.activityInfo.packageName }
        pm.queryIntentActivities(Intent(Intent.ACTION_DIAL), 0).forEach { out += it.activityInfo.packageName }
        return out
    }
}

object InstalledApps {
    fun launchable(ctx: Context): List<AppInfo> {
        val pm = ctx.packageManager
        val protectedSet = ProtectedApps.resolve(ctx)
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { AppInfo(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
            .filter { it.pkg !in protectedSet }
            .distinctBy { it.pkg }
            .sortedBy { it.label.lowercase() }
    }

    fun label(ctx: Context, pkg: String): String = try {
        val pm = ctx.packageManager; pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) { pkg }
}

/** Suggested essentials, detected from what is installed (package names differ per manufacturer, so we resolve intents too). */
object EssentialSuggestions {
    private val NAMED = setOf(
        "com.whatsapp", "com.whatsapp.w4b", "com.google.android.gm", "com.google.android.apps.maps",
        "com.google.android.apps.walletnfcrel", "com.samsung.android.spay", "com.google.android.deskclock",
        "com.android.deskclock", "com.android.contacts", "com.google.android.contacts",
    )

    fun resolve(ctx: Context): Set<String> {
        val pm = ctx.packageManager
        val out = HashSet<String>()
        fun fromIntent(i: Intent) = pm.queryIntentActivities(i, 0).forEach { out += it.activityInfo.packageName }
        fromIntent(Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE))
        fromIntent(Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS))
        fromIntent(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("geo:0,0?q=x")))
        val installed = InstalledApps.launchable(ctx).map { it.pkg }.toSet()
        return (out + NAMED).filter { it in installed }.toSet()
    }
}
