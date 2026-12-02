package com.timewell.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.timewell.app.enforce.AppInfo
import com.timewell.app.enforce.EnforcementMode
import com.timewell.core.HOUR_MS
import com.timewell.core.MINUTE_MS

// ---------------------------------------------------------------- Commit

@Composable
fun CommitScreen(vm: HomeViewModel, onCancel: () -> Unit, onDone: () -> Unit) {
    val p = LocalPalette.current
    val apps = remember { vm.installedApps() }
    var budgetH by remember { mutableIntStateOf(3) }
    val restricted = remember { mutableStateMapOf<String, Long>() }
    var essentials by remember { mutableStateOf(setOf<String>()) }
    LaunchedEffect(Unit) { essentials = vm.essentialDefaults() }
    var confirm by remember { mutableStateOf(false) }
    val error by vm.createError.collectAsState()
    val budgetMs = budgetH * HOUR_MS

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Title("New weekly commitment")
        Muted("Daily recreational budget (resets 06:00)")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
            (1..5).forEach { h ->
                Pill("${h}h", budgetH == h, {
                    budgetH = h
                    restricted.keys.toList().forEach { k -> restricted[k] = minOf(restricted.getValue(k), h * HOUR_MS) }
                })
            }
        }
        Muted("Mark apps as Restrict (limited, counted toward the budget) or Essential (always usable). Anything unmarked is simply left alone. Calls, emergency and Settings are always protected.", 11.sp)
        LazyColumn(Modifier.weight(1f)) {
            items(apps, key = { it.pkg }) { a ->
                val isR = a.pkg in restricted; val isE = a.pkg in essentials
                Column(Modifier.padding(vertical = 4.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(a.label, color = p.text, modifier = Modifier.weight(1f), maxLines = 1)
                        Pill("Restrict", isR, {
                            if (isR) restricted.remove(a.pkg) else { restricted[a.pkg] = minOf(HOUR_MS, budgetMs); essentials = essentials - a.pkg }
                        })
                        Pill("Essential", isE, { if (isE) essentials = essentials - a.pkg else { essentials = essentials + a.pkg; restricted.remove(a.pkg) } })
                    }
                    if (isR) {
                        val lim = restricted.getValue(a.pkg)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Muted("Daily limit")
                            TextButton(onClick = { restricted[a.pkg] = (lim - 15 * MINUTE_MS).coerceAtLeast(15 * MINUTE_MS) }) { Text("-15") }
                            Mono("${lim / MINUTE_MS}m", 16.sp, p.primary)
                            TextButton(onClick = { restricted[a.pkg] = (lim + 15 * MINUTE_MS).coerceAtMost(budgetMs) }) { Text("+15") }
                        }
                    }
                }
            }
        }
        error?.let { Body(it, p.warn, 13.sp) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onCancel) { Text("Cancel") }
            Button(onClick = { confirm = true }, enabled = restricted.isNotEmpty()) { Text("Lock in for 7 days") }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Lock this in?") },
        text = { Text("${budgetH}h daily budget, ${restricted.size} restricted app(s). For 7 days you cannot change limits, loosen anything or get extra time. That's the whole point.") },
        confirmButton = { TextButton(onClick = { confirm = false; vm.lockIn(budgetMs, restricted.toMap(), essentials, onDone) }) { Text("Lock it") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Not yet") } },
    )
}

// ---------------------------------------------------------------- Ceremony

@Composable
fun CeremonyScreen(vm: CeremonyViewModel, commitmentId: String, onBack: () -> Unit, onContinue: () -> Unit) {
    val ui by vm.ui.collectAsState()
    val p = LocalPalette.current
    LaunchedEffect(Unit) { vm.load() }
    ScreenColumn {
        item { Title("Week complete") }
        val r = ui.report
        if (!ui.loaded) { item { Muted("Crunching your week...") }; return@ScreenColumn }
        if (!ui.available || r == null) { item { Panel { Body("Your week isn't finished yet.") } }; item { Action("Back", onClick = onBack) }; return@ScreenColumn }

        item {
            Panel(accent = p.success) {
                Label("Total screen time")
                Mono(fmtDur(r.totalMs), 36.sp, p.primary)
                Muted("Average per day: ${r.avgDailyMs?.let { fmtDur(it) } ?: "no data"}")
                Body("${r.daysWithinLimits} of ${r.daysCounted} days within limits", p.success)
                if (r.daysWithoutData > 0) Muted("${r.daysWithoutData} day(s) had no data and can't count.")
            }
        }
        if (r.topApps.isNotEmpty()) item {
            Panel { Label("Most used"); HBars(r.topApps.map { Triple(ui.labels[it.pkg] ?: it.pkg, it.usedMs.toFloat(), fmtDur(it.usedMs)) }) }
        }
        item {
            Panel(accent = p.secondary) {
                Label("Earned this week")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column { Mono("+${ui.xp}", 28.sp, p.success); Muted("XP") }
                    Column(horizontalAlignment = Alignment.End) { Mono("+${ui.coins}", 28.sp, p.secondary); Muted("coins") }
                }
                if (ui.newAchievements.isNotEmpty()) { Label("New achievements"); ui.newAchievements.forEach { Body(it, p.success) } }
                if (ui.challenges.isNotEmpty()) { Label("Completed challenges"); ui.challenges.forEach { Body(it) } }
                if (ui.newAchievements.isEmpty() && ui.challenges.isEmpty()) Muted("No new achievements or challenges this time. That's fine.")
            }
        }
        if (ui.previous.isNotEmpty()) item {
            Panel {
                Label("Versus previous weeks (average per day)")
                val all = listOf(r) + ui.previous
                HBars(all.mapIndexed { i, w -> Triple(if (i == 0) "This week" else "$i week(s) ago", (w.avgDailyMs ?: 0L).toFloat(), w.avgDailyMs?.let { fmtDur(it) } ?: "no data") }, p.secondary)
                ui.previous.firstOrNull()?.avgDailyMs?.let { prev -> r.avgDailyMs?.let { cur ->
                    if (prev > 0) { val d = ((cur - prev) * 100f / prev).toInt(); Muted((if (d <= 0) "$d%" else "+$d%") + " vs last week") }
                } }
            }
        }
        item { Action("Continue: configure next week") { vm.markSeen(commitmentId); onContinue() } }
    }
}

// ---------------------------------------------------------------- Onboarding

@Composable
fun OnboardingScreen(vm: OnboardingViewModel, onDone: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val caps by vm.caps.collectAsState()
    val essentials by vm.essentials.collectAsState()
    var step by remember { mutableIntStateOf(0) }
    OnResume { vm.refresh() }

    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Label("Setup  ${step + 1} / 5")
        when (step) {
            0 -> {
                Title("TIMEWELL")
                Body("Don't remind me to stop scrolling. Make scrolling unavailable when I've reached my limit.")
                Panel {
                    Body("Each week you pick a daily budget and limits for your distracting apps, then lock them for 7 days. No extra-time button. No loopholes in the app.", size = 13.sp)
                    Muted("Everything stays on your phone. No account, cloud or ads.")
                }
            }
            1 -> {
                Title("Permissions")
                Panel {
                    val c = caps
                    Status("Usage access (to measure time)", c?.usageAccess == true)
                    if (c?.usageAccess != true) Action("Grant usage access") { Go.usageAccess(ctx) }
                    Status("Blocker service (to block apps)", c?.accessibility == true)
                    if (c?.accessibility != true) Action("Enable blocker service") { Go.accessibility(ctx) }
                    Status("Battery unrestricted", c?.batteryUnrestricted == true)
                    if (c?.batteryUnrestricted != true) Action("Battery settings", primary = false) { Go.battery(ctx) }
                }
                Muted("Notification permission can be set later in Settings.")
            }
            2 -> {
                Title("Enforcement check")
                val c = caps
                Panel(accent = if (c?.mode == EnforcementMode.NOT_READY) p.warn else p.success) {
                    Body(when (c?.mode) {
                        EnforcementMode.DEVICE_OWNER -> "Device Owner mode: the strongest option. Blocked apps are suspended by Android itself."
                        EnforcementMode.STANDARD -> "Standard mode: strong, but not tamper-proof. You could switch the blocker off in Accessibility settings. TIMEWELL will alert you if you do."
                        else -> "Not ready: go back and grant usage access and the blocker service."
                    }, size = 13.sp)
                    Muted("No ordinary Android app can be truly tamper-proof. Device Owner mode needs a fresh or factory-reset phone (README has the steps). Until then, standard mode is the honest best.")
                }
            }
            3 -> {
                Title("Essential apps")
                Muted("These always stay usable. Suggestions are detected from your phone.")
                LazyColumn(Modifier.weight(1f)) {
                    items(vm.apps, key = { it.pkg }) { a: AppInfo ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = a.pkg in essentials, onCheckedChange = { vm.toggleEssential(a.pkg) })
                            Body(a.label)
                        }
                    }
                }
            }
            else -> {
                Title("Ready")
                Body("Next you'll choose your daily budget and which apps to restrict, then lock it in for 7 days.")
                Muted("Calls, emergency and Settings can never be restricted.")
            }
        }
        if (step != 3) Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (step > 0) OutlinedButton(onClick = { step-- }) { Text("Back") }
            Button(onClick = { if (step < 4) step++ else vm.finish(onDone) }) { Text(if (step < 4) "Next" else "Start") }
        }
    }
}
