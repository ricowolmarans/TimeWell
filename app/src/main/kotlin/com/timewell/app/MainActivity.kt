package com.timewell.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.timewell.app.data.prefs.Appearance
import com.timewell.app.data.prefs.PrefsStore
import com.timewell.app.ui.*
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var prefs: PrefsStore
    private val home: HomeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val a by prefs.appearance.collectAsState(initial = Appearance())
            val onboarded by prefs.onboardedFlow.collectAsState(initial = null)
            val dark = when (a.themeMode) { 0 -> isSystemInDarkTheme(); 2 -> false; else -> true }
            val palette = Palettes.resolve(a.theme, dark)

            TimewellTheme(palette) {
                Box(Modifier.fillMaxSize().background(palette.bg)) {
                    // Optional wallpaper you added to res/drawable-nodpi (see README), shown under a scrim so text stays readable.
                    val wp = if (a.wallpaper.isBlank()) 0 else resources.getIdentifier(a.wallpaper, "drawable", packageName)
                    if (wp != 0) {
                        Image(painterResource(wp), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        Box(Modifier.fillMaxSize().background(palette.bg.copy(alpha = if (palette.dark) 0.8f else 0.85f)))
                    }
                    onboarded?.let { done -> Box(Modifier.fillMaxSize().safeDrawingPadding()) { AppRoot(home, a, done) } }
                }
            }
        }
    }
}
