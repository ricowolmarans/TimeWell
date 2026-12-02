package com.timewell.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.timewell.app.data.prefs.Appearance

private data class TabDef(val route: String, val label: String, val glyph: NavGlyph)

private val TABS = listOf(
    TabDef("home", "Home", NavGlyph.HOME),
    TabDef("stats", "Stats", NavGlyph.STATS),
    TabDef("progress", "Awards", NavGlyph.BADGE),
    TabDef("restrictions", "Limits", NavGlyph.LOCK),
    TabDef("settings", "Settings", NavGlyph.SLIDERS),
)

@Composable
fun AppRoot(home: HomeViewModel, a: Appearance, onboarded: Boolean) {
    val nav = rememberNavController()
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    val homeUi by home.ui.collectAsState()

    fun goTab(r: String) = nav.navigate(r) { popUpTo("home") { saveState = true }; launchSingleTop = true; restoreState = true }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            NavHost(nav, startDestination = if (onboarded) "home" else "onboarding") {
                composable("home") { HomeScreen(home, a, { nav.navigate("commit") }, { nav.navigate("ceremony") }, { goTab("settings") }) }
                composable("stats") { StatsScreen(hiltViewModel()) }
                composable("progress") { ProgressScreen(hiltViewModel()) }
                composable("restrictions") { RestrictionsScreen(home) { nav.navigate("commit") } }
                composable("settings") { SettingsScreen(hiltViewModel()) { nav.navigate("onboarding") } }
                composable("commit") { CommitScreen(home, { nav.popBackStack() }, { nav.popBackStack("home", false) }) }
                composable("ceremony") {
                    CeremonyScreen(hiltViewModel(), homeUi.commitmentId, { nav.popBackStack() }) {
                        nav.navigate("commit") { popUpTo("home") }
                    }
                }
                composable("onboarding") {
                    OnboardingScreen(hiltViewModel()) { nav.navigate("home") { popUpTo("onboarding") { inclusive = true } } }
                }
            }
        }
        if (route in TABS.map { it.route }) BottomBar(route) { goTab(it) }
    }
}

@Composable
private fun BottomBar(current: String?, onSelect: (String) -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().background(p.card).border(1.dp, p.border).padding(top = 6.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceAround,
    ) {
        TABS.forEach { t ->
            val sel = t.route == current
            val c = if (sel) p.primary else p.muted
            Column(
                Modifier.weight(1f).clickable { onSelect(t.route) }.padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Box(Modifier.width(26.dp).height(3.dp).background(if (sel) p.primary else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(2.dp)))
                NavIcon(t.glyph, c)
                Text(t.label, color = c, fontSize = 10.sp, letterSpacing = 0.6.sp)
            }
        }
    }
}
