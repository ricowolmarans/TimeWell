package com.timewell.app.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.timewell.app.enforce.EnforcementMode
import com.timewell.core.ReleaseState
import com.timewell.core.ReleasePolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(vm: SettingsViewModel, onRunSetup: () -> Unit) {
    val ui by vm.ui.collectAsState()
    val ctx = LocalContext.current
    val p = LocalPalette.current
    val a = ui.appearance
    OnResume { vm.refresh() }

    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.refresh() }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.export { json -> withContext(Dispatchers.IO) { ctx.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) } } }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.restore(ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: "")
    }
    val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "?" }

    ScreenColumn {
        item { Title("Settings") }
        ui.message?.let { m -> item { Panel(accent = p.primary) { Body(m, size = 13.sp) } } }

        item {
            Panel {
                Label("Appearance")
                Muted("Mode")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1 to "Dark", 2 to "Light", 0 to "System").forEach { (m, t) -> Pill(t, a.themeMode == m, { vm.update { it.copy(themeMode = m) } }) }
                }
                Muted("Colour theme (unlock more with coins)")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ui.ownedThemes.forEach { id -> Pill(com.timewell.core.ShopCatalog.byId(id)?.name ?: id, a.theme == id, { vm.update { it.copy(theme = id) } }) }
                }
                Muted("Avatar, frame, layout, badge style and wallpaper are chosen in Achievements > Shop.", 11.sp)
            }
        }

        item {
            Panel {
                Label("Notifications")
                val notif = ui.caps?.notifications == true
                Status("Notifications allowed", notif)
                if (!notif && Build.VERSION.SDK_INT >= 33) Action("Allow notifications") { askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) }
                SwitchRow("Warn before an app locks", a.notifyWarn) { v -> vm.update { it.copy(notifyWarn = v) } }
                if (a.notifyWarn) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 10, 15).forEach { m -> Pill("${m} min", a.warnMinutes == m, { vm.update { it.copy(warnMinutes = m) } }) }
                }
                SwitchRow("Alert me if enforcement stops working", a.notifyService) { v -> vm.update { it.copy(notifyService = v) } }
                SwitchRow("Tell me when my weekly report is ready", a.notifyWeekly) { v -> vm.update { it.copy(notifyWeekly = v) } }
            }
        }

        item {
            val c = ui.caps
            Panel(accent = if (c?.mode == EnforcementMode.NOT_READY) p.warn else p.success) {
                Label("Device enforcement")
                if (c != null) {
                    Body(when (c.mode) {
                        EnforcementMode.DEVICE_OWNER -> "Device Owner mode: restricted apps are suspended by Android itself. It works with TIMEWELL closed and can't be switched off in Settings."
                        EnforcementMode.STANDARD -> "Standard mode: usage access plus the blocker service. Strong, but you can still switch the service off in Accessibility settings. TIMEWELL will alert you if that happens."
                        EnforcementMode.NOT_READY -> "Not enforcing yet. Usage access and the blocker service are both needed (or Device Owner mode)."
                    }, size = 13.sp)
                    Status("Usage access (measures time)", c.usageAccess)
                    if (!c.usageAccess) Action("Grant usage access") { Go.usageAccess(ctx) }
                    Status("Blocker service (blocks apps)", c.accessibility)
                    if (!c.accessibility && !c.deviceOwner) Action("Enable blocker service") { Go.accessibility(ctx) }
                    Status("Device Owner", c.deviceOwner)
                    Status("Battery unrestricted", c.batteryUnrestricted)
                    if (!c.batteryUnrestricted) {
                        Action("Battery settings", primary = false) { Go.battery(ctx) }
                        if (c.aggressiveBatteryOem) Muted("${c.manufacturer} phones often kill background apps. Set TIMEWELL to unrestricted and allow auto-launch.", 11.sp)
                    }
                    Muted("Device Owner needs a fresh or factory-reset phone and a one-time setup from a computer. The README explains it step by step.", 11.sp)
                }
            }
        }

        if (ui.release != null) item {
            var confirm by remember { mutableStateOf(false) }
            val r = ui.release!!
            Panel(accent = p.warn) {
                Label("Release Device Owner (emergencies only)", p.warn)
                Body("This hands the phone back so TIMEWELL becomes a normal app you can uninstall. It is an emergency exit: while a commitment is locked you must request it and wait ${ReleasePolicy.COOLDOWN_MS / 3_600_000} hours, so it can't be done on impulse.", size = 13.sp)
                when (r) {
                    ReleaseState.Immediate -> Action("Release Device Owner", primary = false) { confirm = true }
                    ReleaseState.CanRequest -> Action("Request release (24 h wait)", primary = false) { vm.requestRelease() }
                    is ReleaseState.Waiting -> {
                        Body("Available in ${fmtDur(r.remainingMs)}", p.warn)
                        Action("Cancel request", primary = false) { vm.cancelRelease() }
                    }
                    ReleaseState.Ready -> {
                        Body("The wait is over. You can release now.", p.success)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Action("Release now", primary = false) { confirm = true }
                            Action("Cancel request", primary = false) { vm.cancelRelease() }
                        }
                    }
                }
                Muted("Factory reset also removes Device Owner. TIMEWELL never blocks it.", 11.sp)
            }
            if (confirm) AlertDialog(
                onDismissRequest = { confirm = false },
                title = { Text("Release Device Owner?") },
                text = { Text("Blocking falls back to standard mode (usage access + blocker service), self-protection is removed, and TIMEWELL can be uninstalled. Your commitment and progress are kept unless you uninstall.") },
                confirmButton = { TextButton(onClick = { confirm = false; vm.release() }) { Text("Release") } },
                dismissButton = { TextButton(onClick = { confirm = false }) { Text("Keep it") } },
            )
        }

        item {
            Panel {
                Label("Initial setup")
                Muted("1. Grant usage access.  2. Enable the blocker service.  3. Allow notifications and unrestrict battery.  4. Choose essential apps.  5. Lock in your weekly commitment.")
                Action("Run setup again", primary = false) { onRunSetup() }
            }
        }

        item {
            Panel {
                Label("Privacy")
                Body("Everything stays on this phone. No account, no cloud, no ads, no analytics, no network access at all.", size = 13.sp)
                Muted("Usage access is used only to measure foreground time. The blocker service reads only which app just opened, never what's on screen.")
            }
        }

        item {
            Panel {
                Label("Data and recovery")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Action("Export backup") { exportLauncher.launch("timewell-backup.json") }
                    Action("Restore", primary = false) { importLauncher.launch(arrayOf("application/json", "*/*")) }
                }
                Muted("Restore only adds history. It never edits or deletes anything, and never restores a commitment that is still locked.", 11.sp)
                Body("Survives reboots and restarts: your commitment, limits, XP, coins and usage history.", size = 13.sp)
                Muted("If the database is ever corrupted it is set aside, and your active commitment is restored from a protected copy. Usage is re-read from Android's own log (about a week).")
                if (ui.dbRecovered) Body("A damaged database was recovered earlier. Older progress may need a backup restore.", p.warn, 13.sp)
                if (ui.tamperCount > 0) Muted("Clock changes detected so far: ${ui.tamperCount}")
                Action("Re-read usage from Android", primary = false) { vm.rebuild() }
            }
        }
        item { Muted("TIMEWELL $version") }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Body(label, size = 13.sp); Switch(checked = checked, onCheckedChange = onChange)
    }
}
