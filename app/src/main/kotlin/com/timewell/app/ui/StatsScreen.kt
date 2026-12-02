package com.timewell.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(vm: StatsViewModel) {
    val ui by vm.ui.collectAsState()
    val p = LocalPalette.current
    var sel by remember { mutableStateOf<Int?>(null) }
    var picking by remember { mutableStateOf(false) }
    OnResume { vm.load() }

    ScreenColumn {
        item { Title("Statistics") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatsMode.entries.forEach { m -> Pill(m.name.lowercase().replaceFirstChar { it.uppercase() }, ui.mode == m, { sel = null; vm.setMode(m) }) }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { sel = null; vm.shift(-1) }) { Text("<") }
                TextButton(onClick = { picking = true }) { Text(ui.rangeLabel.ifBlank { "Pick a date" }, color = p.primary) }
                TextButton(onClick = { sel = null; vm.shift(1) }, enabled = ui.anchor.isBefore(ui.today)) { Text(">") }
            }
        }
        if (ui.loading) { item { Muted("Reading usage...") }; return@ScreenColumn }

        if (ui.noDataDays > 0) item {
            Panel(accent = p.warn) { Body("${ui.noDataDays} day(s) have no data (usage access was off, or before TIMEWELL could read history). They are shown as gaps, never as zero.", p.warn, 13.sp) }
        }
        item {
            Panel {
                Label("Screen time")
                Mono(fmtDur(ui.totalMs), 32.sp, p.primary)
                ui.avgMs?.let { if (ui.mode != StatsMode.DAY) Muted("Daily average ${fmtDur(it)}") }
                ui.prevTotalMs?.let { prev ->
                    if (prev > 0) { val d = ((ui.totalMs - prev) * 100f / prev).toInt(); Muted((if (d >= 0) "+$d%" else "$d%") + " vs previous period", 12.sp) }
                }
                if (ui.mode == StatsMode.DAY) {
                    val day = ui.days.firstOrNull()
                    if (day != null && !day.available) Body("No data for this day.", p.warn)
                    else {
                        BarChart(ui.hourly.map { it / 60_000f }, (0..23).map { "%02d".format(it) }, List(24) { true }, sel, { sel = it }, labelEvery = 3)
                        sel?.let { h -> ui.hourly.getOrNull(h)?.let { Muted("%02d:00  ${fmtDur(it)}".format(h)) } }
                        Muted("Foreground time by hour of day.")
                    }
                } else if (ui.mode == StatsMode.WEEK) {
                    BarChart(ui.days.map { it.totalMs / 60_000f }, ui.days.map { it.date.dayOfWeek.name.take(3) }, ui.days.map { it.available }, sel, { sel = it },
                        limit = ui.budgetMs.takeIf { it > 0 }?.let { it / 60_000f })
                    sel?.let { i -> ui.days.getOrNull(i)?.let { Muted(if (it.available) "${it.date}: ${fmtDur(it.totalMs)}" else "${it.date}: no data") } }
                } else {
                    LineChart(ui.days.map { if (it.available) it.totalMs / 60_000f else null }, sel, { sel = it }, average = ui.avgMs?.let { it / 60_000f })
                    sel?.let { i -> ui.days.getOrNull(i)?.let { Muted(if (it.available) "${it.date}: ${fmtDur(it.totalMs)}" else "${it.date}: no data") } }
                    Muted("Trend over the month. Dashed line = average of days with data.")
                }
            }
        }
        ui.split?.let { s ->
            item {
                val total = (s.recreationalMs + s.essentialMs + s.otherMs).coerceAtLeast(1)
                Panel {
                    Label("Recreational vs essential")
                    HBars(listOf(
                        Triple("Restricted (recreational)", s.recreationalMs / total.toFloat(), fmtDur(s.recreationalMs)),
                        Triple("Essential", s.essentialMs / total.toFloat(), fmtDur(s.essentialMs)),
                        Triple("Everything else", s.otherMs / total.toFloat(), fmtDur(s.otherMs)),
                    ), p.secondary)
                    Muted("Uses your current commitment's app lists.")
                }
            }
        }
        item {
            Panel {
                Label("By app")
                if (ui.apps.isEmpty()) Muted("No app usage in this range.")
                else HBars(ui.apps.map { Triple(ui.labels[it.pkg] ?: it.pkg, it.usedMs.toFloat(), "${fmtDur(it.usedMs)}  |  ~${it.launches} opens") })
                Muted("Opens are estimated from foreground sessions.")
            }
        }
    }

    if (picking) {
        val state = rememberDatePickerState(initialSelectedDateMillis = ui.anchor.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = { TextButton(onClick = {
                state.selectedDateMillis?.let { sel = null; vm.jumpTo(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                picking = false
            }) { Text("Go") } },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }
}
