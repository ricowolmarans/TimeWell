package com.timewell.app.enforce

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.UserManager
import com.timewell.app.data.prefs.PrefsStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

class TimewellAdminReceiver : DeviceAdminReceiver()

sealed interface ReleaseOutcome {
    data object Released : ReleaseOutcome
    data object NotDeviceOwner : ReleaseOutcome
    data class Failed(val reason: String) : ReleaseOutcome
}

/**
 * Strongest mode. Only active when TIMEWELL was provisioned as Device Owner (see README: needs a fresh/reset device).
 * Blocked apps are SUSPENDED by the OS itself, so it works without any accessibility service and survives
 * the app being closed. Emergency and dialer packages are never passed in here.
 */
@Singleton
class DeviceOwnerEnforcer @Inject constructor(
    @ApplicationContext private val ctx: Context,
    private val prefs: PrefsStore,
) {
    private val dpm get() = ctx.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
    private val admin = ComponentName(ctx, TimewellAdminReceiver::class.java)

    fun isActive(): Boolean = dpm.isDeviceOwnerApp(ctx.packageName)

    suspend fun apply(blocked: Set<String>) {
        if (!isActive()) return
        hardenOnce()
        val previous = prefs.suspended()
        val failed = HashSet<String>()
        (blocked - previous).takeIf { it.isNotEmpty() }?.let { failed += dpm.setPackagesSuspended(admin, it.toTypedArray(), true) }
        (previous - blocked).takeIf { it.isNotEmpty() }?.let { dpm.setPackagesSuspended(admin, it.toTypedArray(), false) }
        prefs.setSuspended(blocked - failed)
    }

    /** Makes TIMEWELL itself hard to remove or kill. Done once. */
    private suspend fun hardenOnce() {
        if (prefs.hardened()) return
        try {
            dpm.setUninstallBlocked(admin, ctx.packageName, true)
            if (Build.VERSION.SDK_INT >= 30) dpm.setUserControlDisabledPackages(admin, listOf(ctx.packageName))
            dpm.addUserRestriction(admin, UserManager.DISALLOW_SAFE_BOOT)
            prefs.setHardened(true)
        } catch (_: Exception) { /* retried next time */ }
    }

    /**
     * Hands the phone back: un-suspends everything, removes the self-protection, then gives up Device Owner.
     * After this TIMEWELL is an ordinary app (standard mode) and can be uninstalled normally.
     * Android marks clearDeviceOwnerApp as deprecated and "best effort"; if it refuses, a factory reset always works.
     */
    suspend fun release(): ReleaseOutcome {
        if (!isActive()) return ReleaseOutcome.NotDeviceOwner
        return try {
            apply(emptySet())
            runCatching { dpm.setUninstallBlocked(admin, ctx.packageName, false) }
            if (Build.VERSION.SDK_INT >= 30) runCatching { dpm.setUserControlDisabledPackages(admin, emptyList()) }
            runCatching { dpm.clearUserRestriction(admin, UserManager.DISALLOW_SAFE_BOOT) }
            @Suppress("DEPRECATION") dpm.clearDeviceOwnerApp(ctx.packageName)
            prefs.setHardened(false); prefs.setSuspended(emptySet())
            ReleaseOutcome.Released
        } catch (e: Exception) {
            ReleaseOutcome.Failed(e.message ?: e.javaClass.simpleName)
        }
    }
}
