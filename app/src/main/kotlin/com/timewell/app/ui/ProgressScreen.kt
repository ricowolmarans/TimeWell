package com.timewell.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.timewell.core.*
import kotlinx.coroutines.delay

private enum class ProgressTab { PROGRESS, CHALLENGES, FOCUS, SHOP }

@Composable
fun ProgressScreen(vm: ProgressViewModel) {
    val ui by vm.ui.collectAsState()
    var tab by remember { mutableStateOf(ProgressTab.PROGRESS) }
    OnResume { vm.refresh() }
    ScreenColumn {
        item { Title("Achievements") }
        item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { ProgressTab.entries.forEach { t -> Pill(t.name.lowercase().replaceFirstChar { it.uppercase() }, tab == t, { tab = t }) } } }
        if (!ui.loaded) { item { Muted("Loading...") }; return@ScreenColumn }
        ui.message?.let { m -> item { Panel(accent = LocalPalette.current.primary) { Body(m, size = 13.sp) } } }
        when (tab) {
            ProgressTab.PROGRESS -> progress(ui)
            ProgressTab.CHALLENGES -> challenges(ui)
            ProgressTab.FOCUS -> focus(ui, vm)
            ProgressTab.SHOP -> shop(ui, vm)
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.progress(ui: ProgressUi) {
    val g = ui.game ?: return
    item {
        val p = LocalPalette.current
        Panel(accent = p.success) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Avatar(ui.appearance.avatar, ui.appearance.frame, 64.dp)
                Column {
                    Label("Level ${g.level.index + 1} of 8")
                    Text(g.level.name, color = p.success, fontSize = 24.sp)
                    Muted("${g.totalXp} XP  |  streak ${g.streak}  |  ${g.coins} coins")
                }
            }
            val span = g.level.xpIntoLevel + (g.level.xpToNext ?: 0)
            GlowBar(if (g.level.xpToNext == null) 1f else g.level.xpIntoLevel.toFloat() / span, p.success)
            Muted(g.level.xpToNext?.let { "$it XP to next level" } ?: "Max level")
            Muted("XP: 50 per verified day inside limits, 100 per streak milestone, 300 per successful week, 150 weekly challenge, 20 per focus session. Missed days never remove XP.", 11.sp)
        }
    }
    item {
        Panel {
            Label("Badges")
            Achievements.ALL.forEach { a ->
                val unlocked = a.key in g.unlocked
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BadgeIcon(ui.appearance.badge, unlocked, 48.dp)
                    Column { Body(a.title, if (unlocked) LocalPalette.current.success else LocalPalette.current.muted); Muted(a.description) }
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.challenges(ui: ProgressUi) {
    item {
        val p = LocalPalette.current
        Panel {
            Label("Today's challenge")
            ui.dailyChallenge?.let { c ->
                Body(c.title, p.primary, 18.sp); Muted(c.description)
                Body(when (ui.dailyOnTrack) { null -> "Lock in a commitment to take part."; true -> "On track so far."; false -> "Not today. A new one comes at 06:00." },
                    if (ui.dailyOnTrack == true) p.success else p.muted)
                Muted("Reward: ${c.coins} coins, paid when the day ends and the data checks out.")
            }
        }
    }
    item {
        val p = LocalPalette.current
        Panel {
            Label("Weekly challenge")
            Body(Challenges.WEEKLY.title, p.secondary, 18.sp); Muted(Challenges.WEEKLY.description)
            GlowBar(ui.weeklySteadyDays / Challenges.WEEKLY_MIN_DAYS.toFloat(), p.secondary)
            Muted("${ui.weeklySteadyDays.coerceAtMost(Challenges.WEEKLY_MIN_DAYS)} of ${Challenges.WEEKLY_MIN_DAYS} qualifying days")
            Muted("Reward: ${Challenges.WEEKLY.xp} XP + ${Challenges.WEEKLY.coins} coins when the week ends.")
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.focus(ui: ProgressUi, vm: ProgressViewModel) {
    item {
        val p = LocalPalette.current
        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
        var minutes by remember { mutableIntStateOf(30) }
        Panel(accent = if (ui.focus != null) p.primary else null) {
            Label("Focus session")
            val s = ui.focus
            if (s != null) {
                val left = (s.endMs - now).coerceAtLeast(0)
                Mono("%02d:%02d".format(left / 60_000, (left / 1000) % 60), 40.sp, p.primary)
                Muted("Restricted apps are locked until it ends. Finish it with no restricted use to earn ${FocusRules.XP} XP.")
                Action("End early (earns nothing)", primary = false) { vm.abandon(s.id) }
            } else {
                Muted("Pick a length. Restricted apps lock for the duration.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(20, 30, 45, 60, 90).forEach { m -> Pill("${m}m", minutes == m, { minutes = m }) } }
                Action("Start focus") { vm.startFocus(minutes) }
            }
            Muted("Verified sessions: ${ui.game?.completedFocus ?: 0}. Pays ${FocusRules.XP} XP + ${FocusRules.COINS} coins, up to ${FocusRules.MAX_PAID_PER_DAY} a day. Needs a locked-in commitment.", 11.sp)
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.shop(ui: ProgressUi, vm: ProgressViewModel) {
    item {
        val p = LocalPalette.current
        Panel { Label("Balance Coins"); Mono("${ui.game?.coins ?: 0}", 30.sp, p.secondary); Muted("Cosmetics only. Nothing here can ever add time or loosen a limit.") }
    }
    item {
        var cat by remember { mutableStateOf(ShopCategory.THEME) }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(ShopCategory.THEME, ShopCategory.AVATAR, ShopCategory.FRAME).forEach { c -> Pill(label(c), cat == c, { cat = c }) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(ShopCategory.LAYOUT, ShopCategory.BADGE_STYLE, ShopCategory.WALLPAPER).forEach { c -> Pill(label(c), cat == c, { cat = c }) }
            }
            val rows = ui.shop.filter { it.item.category == cat }
            if (rows.isEmpty()) Muted(if (cat == ShopCategory.WALLPAPER) "No wallpapers added yet. Drop wallpaper_01.jpg and so on into res/drawable-nodpi (see README)." else "Nothing here.")
            rows.forEach { r -> ShopRowView(r, ui, vm) }
        }
    }
}

private fun label(c: ShopCategory) = when (c) {
    ShopCategory.THEME -> "Themes"; ShopCategory.AVATAR -> "Avatars"; ShopCategory.LAYOUT -> "Layouts"
    ShopCategory.FRAME -> "Frames"; ShopCategory.BADGE_STYLE -> "Badges"; ShopCategory.WALLPAPER -> "Wallpapers"
}

@Composable
private fun ShopRowView(r: ShopRow, ui: ProgressUi, vm: ProgressViewModel) {
    val p = LocalPalette.current
    Panel(accent = if (r.equipped) p.success else null) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            when (r.item.category) {
                ShopCategory.THEME -> Palettes.swatch(r.item.id).let { (a, b) ->
                    Row { Box(Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).background(a)); Spacer(Modifier.width(4.dp)); Box(Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).background(b)) }
                }
                ShopCategory.AVATAR -> Avatar(r.item.id, ui.appearance.frame, 44.dp)
                ShopCategory.FRAME -> Avatar(ui.appearance.avatar, r.item.id, 44.dp)
                ShopCategory.BADGE_STYLE -> BadgeIcon(r.item.id, true, 44.dp)
                ShopCategory.WALLPAPER -> if (r.resId != 0) Image(painterResource(r.resId), null, Modifier.size(36.dp, 56.dp).clip(RoundedCornerShape(6.dp)), contentScale = ContentScale.Crop)
                ShopCategory.LAYOUT -> Box(Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).background(p.border))
            }
            Column(Modifier.weight(1f)) { Body(r.item.name); Muted(if (r.owned) "Owned" else "${r.item.cost} coins") }
            when {
                r.equipped && r.item.category != ShopCategory.WALLPAPER -> Muted("Equipped")
                r.owned -> OutlinedButton(onClick = { vm.equip(r.item) }) { Text(if (r.equipped) "Remove" else "Equip") }
                else -> Button(onClick = { vm.buy(r.item.id) }) { Text("Unlock") }
            }
        }
    }
}
