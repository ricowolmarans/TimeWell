package com.timewell.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color

@Immutable
data class Palette(
    val bg: Color, val card: Color, val border: Color,
    val primary: Color, val secondary: Color, val success: Color, val warn: Color,
    val text: Color, val muted: Color, val dark: Boolean,
)

object Palettes {
    // primary / secondary accent per theme item in the shop
    private val accents = mapOf(
        "theme_cyan" to (0xFF22D3EE to 0xFFA78BFA),
        "theme_violet" to (0xFFA78BFA to 0xFF22D3EE),
        "theme_emerald" to (0xFF34D399 to 0xFF22D3EE),
        "theme_amber" to (0xFFFBBF24 to 0xFFA78BFA),
        "theme_mono" to (0xFFE5E7EB to 0xFF94A3B8),
    )

    fun swatch(themeId: String): Pair<Color, Color> =
        (accents[themeId] ?: accents.getValue("theme_cyan")).let { Color(it.first) to Color(it.second) }

    private fun Color.darken(f: Float = 0.72f) = Color(red * f, green * f, blue * f, alpha)

    fun resolve(themeId: String, dark: Boolean): Palette {
        val (p, s) = swatch(themeId)
        return if (dark) Palette(
            bg = Color(0xFF0A0F1E), card = Color(0xFF111A2E), border = Color(0xFF1E2A47),
            primary = p, secondary = s, success = Color(0xFF34D399), warn = Color(0xFFFBBF24),
            text = Color(0xFFF3F4F6), muted = Color(0xFF94A3B8), dark = true,
        ) else Palette(
            bg = Color(0xFFF3F5FA), card = Color.White, border = Color(0xFFDDE3F0),
            primary = p.darken(), secondary = s.darken(), success = Color(0xFF059669), warn = Color(0xFFD97706),
            text = Color(0xFF0F172A), muted = Color(0xFF64748B), dark = false,
        )
    }
}

val LocalPalette = staticCompositionLocalOf { Palettes.resolve("theme_cyan", true) }

@Composable
fun TimewellTheme(palette: Palette, content: @Composable () -> Unit) {
    val scheme = if (palette.dark) darkColorScheme(
        primary = palette.primary, secondary = palette.secondary, background = palette.bg, surface = palette.card,
        onPrimary = palette.bg, onSurface = palette.text, onBackground = palette.text,
    ) else lightColorScheme(
        primary = palette.primary, secondary = palette.secondary, background = palette.bg, surface = palette.card,
        onPrimary = Color.White, onSurface = palette.text, onBackground = palette.text,
    )
    CompositionLocalProvider(LocalPalette provides palette) { MaterialTheme(colorScheme = scheme, content = content) }
}
