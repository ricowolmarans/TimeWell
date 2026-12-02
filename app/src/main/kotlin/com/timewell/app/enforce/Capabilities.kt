package com.timewell.app.enforce

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import com.timewell.app.data.usage.UsageStatsSource
import com.timewell.app.notify.Notifier
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

enum class EnforcementMode { DEVICE_OWNER, STANDARD, NOT_READY }

data class Capabilities(
    val usageAccess: Boolean,
    val accessibility: Boolean,
    val deviceOwner: Boolean,
    val notifications: Boolean,
    val batteryUnrestricted: Boolean,
    val manufacturer: String,
) {
    val mode: EnforcementMode = when {
        usageAccess && deviceOwner -> EnforcementMode.DEVICE_OWNER
        usageAccess && accessibility -> EnforcementMode.STANDARD
        else -> EnforcementMode.NOT_READY
    }
    val aggressiveBatteryOem: Boolean = manufacturer.lowercase() in setOf("oppo", "oneplus", "realme", "xiaomi", "vivo", "huawei", "honor", "samsung")
}

@Singleton
class CapabilityChecker @Inject constructor(
    @ApplicationContext private val ctx: Context,
    private val source: UsageStatsSource,
    private val owner: DeviceOwnerEnforcer,
    private val notifier: Notifier,
) {
    fun detect(): Capabilities = Capabilities(
        usageAccess = source.hasAccess(),
        accessibility = EnforcementStatus.accessibilityEnabled(ctx),
        deviceOwner = owner.isActive(),
        notifications = notifier.canPost(),
        batteryUnrestricted = (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(ctx.packageName),
        manufacturer = Build.MANUFACTURER,
    )
}
