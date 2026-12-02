package com.timewell.app.enforce

import android.content.ComponentName
import android.content.Context
import android.provider.Settings

object EnforcementStatus {
    fun accessibilityEnabled(ctx: Context): Boolean {
        val raw = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val me = ComponentName(ctx, BlockerService::class.java)
        return raw.split(':').any { ComponentName.unflattenFromString(it) == me }
    }
}
