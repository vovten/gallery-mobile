package ru.vovten.gallery.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * Two palettes. The dark one mirrors `:root` from webstyle.css one to one
 * (--bg #0c0e12 · --panel #15181f · --panel-2 #1c202a · --line #262b36
 *  --text #e8ebf1 · --muted #8d95a5 · --accent #5b8dff).
 * The light one follows the same contrast logic turned inside out: the web has no
 * light theme, so it is built by the same rules (panel lighter than the
 * background, line as the border).
 */
class Palette(
    val Bg: Color,
    val Panel: Color,
    val Panel2: Color,
    val Line: Color,
    val Text: Color,
    val Muted: Color,
    val Accent: Color,
    val AccentSoft: Color,
    val AccentText: Color,
    val AccentMuted: Color,
    val Ok: Color,
    val Bad: Color,
)

private val DARK =
    Palette(
        Bg = Color(0xFF0C0E12),
        Panel = Color(0xFF15181F),
        Panel2 = Color(0xFF1C202A),
        Line = Color(0xFF262B36),
        Text = Color(0xFFE8EBF1),
        Muted = Color(0xFF8D95A5),
        Accent = Color(0xFF5B8DFF),
        AccentSoft = Color(0x2E5B8DFF),
        AccentText = Color(0xFFBCD0FF),
        AccentMuted = Color(0xFF9DB6EE),
        Ok = Color(0xFF6BCB8B),
        Bad = Color(0xFFE06C6C),
    )

private val LIGHT =
    Palette(
        Bg = Color(0xFFF4F5F8),
        Panel = Color(0xFFFFFFFF),
        Panel2 = Color(0xFFEDEFF4),
        Line = Color(0xFFDCE0E8),
        Text = Color(0xFF14181F),
        Muted = Color(0xFF6B7383),
        Accent = Color(0xFF2F6BFF),
        AccentSoft = Color(0x1F2F6BFF),
        AccentText = Color(0xFF1B48C4),
        AccentMuted = Color(0xFF4A76D8),
        Ok = Color(0xFF2E9E62),
        Bad = Color(0xFFCF4545),
    )

object WebColors {
    /** the system theme — reported by MainActivity via isSystemInDarkTheme() */
    var systemDark by mutableStateOf(true)

    /** "dark" | "light" | "system" — the value from the settings */
    var mode by mutableStateOf("dark")

    val dark: Boolean
        get() =
            when (mode) {
                "light" -> false
                "system" -> systemDark
                else -> true
            }

    private val p: Palette
        get() = if (dark) DARK else LIGHT

    val Bg: Color get() = p.Bg
    val Panel: Color get() = p.Panel
    val Panel2: Color get() = p.Panel2
    val Line: Color get() = p.Line
    val Text: Color get() = p.Text
    val Muted: Color get() = p.Muted
    val Accent: Color get() = p.Accent
    val AccentSoft: Color get() = p.AccentSoft
    val AccentText: Color get() = p.AccentText
    val AccentMuted: Color get() = p.AccentMuted
    val Ok: Color get() = p.Ok
    val Bad: Color get() = p.Bad
}

private fun darkScheme() =
    darkColorScheme(
        primary = DARK.Accent,
        onPrimary = Color(0xFFFFFFFF),
        secondary = DARK.Accent,
        onSecondary = Color(0xFFFFFFFF),
        background = DARK.Bg,
        onBackground = DARK.Text,
        surface = DARK.Panel,
        onSurface = DARK.Text,
        surfaceVariant = DARK.Panel2,
        onSurfaceVariant = DARK.Muted,
        outline = DARK.Line,
    )

private fun lightScheme() =
    lightColorScheme(
        primary = LIGHT.Accent,
        onPrimary = Color(0xFFFFFFFF),
        secondary = LIGHT.Accent,
        onSecondary = Color(0xFFFFFFFF),
        background = LIGHT.Bg,
        onBackground = LIGHT.Text,
        surface = LIGHT.Panel,
        onSurface = LIGHT.Text,
        surfaceVariant = LIGHT.Panel2,
        onSurfaceVariant = LIGHT.Muted,
        outline = LIGHT.Line,
    )

@androidx.compose.runtime.Composable
fun GalleryMobileTheme(content: @androidx.compose.runtime.Composable () -> Unit) {
    androidx.compose.material3.MaterialTheme(
        colorScheme = if (WebColors.dark) darkScheme() else lightScheme(),
        content = content,
    )
}
