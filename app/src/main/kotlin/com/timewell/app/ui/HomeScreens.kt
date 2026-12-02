package com.timewell.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.timewell.app.data.prefs.Appearance
import com.timewell.app.enforce.EnforcementMode
import com.timewell.core.Levels
import java.text.DateFormat
import java.util.Date

private fun statusText(ui: HomeUi): String {
    val caps = ui.caps
    return when {
        ui.phase == Phase.NONE -> "No commitment yet"
        caps == null || !caps.usageAccess -> "Usage access off: not measuring"
        caps.mode == EnforcementMode.NOT_READY -> "Blocker off: not blocking"
        ui.focus != null -> "Focus session: restricted apps locked"
        ui.blockedCount > 0 -> "Enforcing: ${ui.blockedCount} app(s) locked"
        else -> "Enforcing (${if (caps.mode == EnforcementMode.DEVICE_OWNER) "Device Owner" else "standard"} mode)"
    }
}

@Composable
fun HomeScreen(vm: HomeViewModel, a: Appearance, onConfigure: () -> Unit, onCeremony: () -> Unit, onSettings: () -> Unit) {
    val ui by vm.ui.collectAsState()
    val p = LocalPalette.current
    OnResume { vm.refresh() }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(30_000); vm.refresh() } }

    ScreenColumn {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Avatar(a.avatar, a.frame, 48.dp)
                Column {
                    Text("TIMEWELL", color = p.primary, fontSize = 20.sp, letterSpacing = 3.sp)
                    ui.game?.let { Muted("Level ${it.level.index + 1}  ${it.level.name}  |  ${it.totalXp} XP") }
                }
            }
        }
        if (!ui.loaded) { item { Muted("Loading...") }; return@ScreenColumn }
        ui.error?.let { e -> item { Panel(accent = p.warn) { Body("Something went wrong: $e", p.warn) } } }

        if (ui.ceremonyPending) item {
            Panel(accent = p.success) {
                Label("Week complete", p.success)
                Body("Your weekly report is ready.")
                Action("View report") { onCeremony() }
            }
        }
        if (ui.caps?.mode == EnforcementMode.NOT_READY) item {
            Panel(accent = p.warn) {
                Label("Not enforcing", p.warn)
                Body("Grant usage access and enable the blocker service so limits can actually work.")
                Action("Open setup") { onSettings() }
            }
        }
        if (ui.tamper) item { Panel(accent = p.warn) { Body("A clock change was detected. Today can't earn XP.", p.warn) } }

        item {
            Panel(accent = p.primary) {
                Label("Remaining recreational allowance")
                if (ui.phase == Phase.NONE) Body("Set up a weekly commitment to start.")
                else if (a.layout == "layout_focus") Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    Ring(if (ui.budgetMs == 0L) 0f else ui.remainingMs.toFloat() / ui.budgetMs, p.primary, Modifier.size(190.dp)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) { Mono(fmtDur(ui.remainingMs), 30.sp); Muted("of ${fmtDur(ui.budgetMs)}") }
                    }
                } else {
                    Mono(fmtDur(ui.remainingMs), 36.sp, p.primary)
                    GlowBar(if (ui.budgetMs == 0L) 0f else (ui.usedMs.toFloat() / ui.budgetMs), if (ui.remainingMs == 0L) p.warn else p.primary)
                    Muted("${fmtDur(ui.usedMs)} used of ${fmtDur(ui.budgetMs)}. Resets at 06:00.")
                }
                Body(statusText(ui), if (ui.caps?.mode == EnforcementMode.NOT_READY) p.warn else p.success)
            }
        }
        item {
            Panel {
                Label("Weekly commitment")
                when (ui.phase) {
                    Phase.NONE -> { Body("Nothing locked in yet."); Action("Set up commitment", onClick = onConfigure) }
                    Phase.LOCKED -> {
                        val left = ui.lockedUntilMs - System.currentTimeMillis()
                        Mono("${left / 86_400_000}d ${(left / 3_600_000) % 24}h", 26.sp, p.warn)
                        Muted("Locked until ${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(ui.lockedUntilMs))}. No edits, no extra time.")
                    }
                    Phase.WINDOW -> {
                        Body("Week finished. The last commitment keeps applying until you lock in the next one.")
                        Action("Configure next week", onClick = onConfigure)
                    }
                }
            }
        }
        ui.game?.let { g ->
            item {
                Panel {
                    Label("Progress")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column { Mono("${g.streak}", 28.sp, p.secondary); Muted("day streak") }
                        Column(horizontalAlignment = Alignment.End) { Mono("${g.totalXp}", 28.sp, p.success); Muted("XP") }
                    }
                    val span = g.level.xpIntoLevel + (g.level.xpToNext ?: 0)
                    GlowBar(if (g.level.xpToNext == null) 1f else g.level.xpIntoLevel.toFloat() / span, p.success)
                    Muted(g.level.xpToNext?.let { "$it XP to ${Levels.NAMES.getOrElse(g.level.index + 1) { "max" }}" } ?: "Max level")
                }
            }
        }
        if (a.layout != "layout_compact") {
            if (ui.topToday.isNotEmpty()) item {
                Panel { Label("Most used today"); HBars(ui.topToday.map { Triple(it.first, it.second.toFloat(), fmtDur(it.second)) }) }
            }
            if (ui.week.isNotEmpty()) item {
                var sel by remember { mutableStateOf<Int?>(null) }
                Panel {
                    Label("Last 7 days")
                    BarChart(ui.week.map { it.totalMs / 60_000f }, ui.week.map { it.date.dayOfWeek.name.take(1) }, ui.week.map { it.available }, sel, { sel = it },
                        limit = if (ui.budgetMs > 0) ui.budgetMs / 60_000f else null)
                    sel?.let { i -> ui.week.getOrNull(i)?.let { Muted(if (it.available) "${it.date}: ${fmtDur(it.totalMs)} on screen" else "${it.date}: no data") } }
                    Muted("Dashed line = your daily budget. Dim stubs = no data (not zero).")
                }
            }
        }
    }
}

@Composable
fun RestrictionsScreen(vm: HomeViewModel, onConfigure: () -> Unit) {
    val ui by vm.ui.collectAsState()
    val p = LocalPalette.current
    OnResume { vm.refresh() }
    ScreenColumn {
        item { Title("Restrictions") }
        item {
            Panel(accent = if (ui.phase == Phase.LOCKED) p.warn else p.border) {
                Label("Lockdown status")
                when (ui.phase) {
                    Phase.NONE -> Body("No commitment. Nothing is restricted.")
                    Phase.LOCKED -> { Body("LOCKED until ${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(ui.lockedUntilMs))}", p.warn); Muted("You can look, but not edit. That's the deal.") }
                    Phase.WINDOW -> { Body("Configuration window open."); Action("Configure next week", onClick = onConfigure) }
                }
            }
        }
        if (ui.phase != Phase.NONE) {
            item {
                Panel {
                    Label("Shared daily budget")
                    Mono("${fmtDur(ui.usedMs)} / ${fmtDur(ui.budgetMs)}", 24.sp)
                    GlowBar(if (ui.budgetMs == 0L) 0f else ui.usedMs.toFloat() / ui.budgetMs, p.secondary)
                    Muted("${fmtDur(ui.remainingMs)} left. When this hits zero, every restricted app locks.")
                }
            }
            items(ui.apps.size) { i ->
                val r = ui.apps[i]
                Panel(accent = if (r.blocked) p.warn else null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Body(r.label); Text(if (r.blocked) "LOCKED" else "OK", color = if (r.blocked) p.warn else p.success, fontSize = 12.sp)
                    }
                    GlowBar(if (r.limitMs == 0L) 0f else r.usedMs.toFloat() / r.limitMs, if (r.blocked) p.warn else p.primary, height = 6.dp)
                    Muted("${fmtDur(r.usedMs)} used  |  limit ${fmtDur(r.limitMs)}  |  ${fmtDur((r.limitMs - r.usedMs).coerceAtLeast(0))} left")
                }
            }
            if (ui.essentialLabels.isNotEmpty()) item {
                Panel { Label("Essential (never blocked)"); Muted(ui.essentialLabels.joinToString(", ")); Muted("Calls, emergency and Settings are always protected too.") }
            }
        }
    }
}
