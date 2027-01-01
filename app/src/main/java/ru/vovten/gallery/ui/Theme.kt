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

/**
 * Colours the web palette does not have: the red "delete", the heart, the chips in
 * the viewer, the sheet under the notes.
 *
 * Kept apart from [Palette] on purpose: the palette stays a one-to-one copy of
 * `webstyle.css`, and a one-off colour must not quietly join it. Both are theme
 * aware — a literal at the call site was the light theme's bug (a near-black sheet
 * on a white screen).
 */
class Accents(
    val danger: Color,
    val warn: Color,
    val heart: Color,
    val sheet: Color,
    val link: Color,
    val chipWho: Color,
    val chipWhen: Color,
    val chipWhere: Color,
)

private val DARK_ACCENTS =
    Accents(
        danger = Color(0xFFFF6B6B),
        warn = Color(0xFFFFB74D),
        heart = Color(0xFFFF4D6D),
        sheet = Color(0xFF1C1C1E),
        link = Color(0xFF8FB6FF),
        chipWho = Color(0xFF9FC0FF),
        chipWhen = Color(0xFFFFD479),
        chipWhere = Color(0xFF8FD7B0),
    )

private val LIGHT_ACCENTS =
    Accents(
        danger = Color(0xFFC62828),
        warn = Color(0xFFB26500),
        heart = Color(0xFFD81B45),
        sheet = Color(0xFFFFFFFF),
        link = Color(0xFF2F6BFF),
        chipWho = Color(0xFF2F5BC4),
        chipWhen = Color(0xFF8A6100),
        chipWhere = Color(0xFF1F7A4D),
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

    private val a: Accents
        get() = if (dark) DARK_ACCENTS else LIGHT_ACCENTS

    /** Red that shouts: delete, error text. */
    val Danger: Color get() = a.danger

    /** Amber warning: "careful, but not a failure". */
    val Warn: Color get() = a.warn

    /** The filled heart. */
    val Heart: Color get() = a.heart

    /** The sheet under the notes and menus in the viewer. */
    val Sheet: Color get() = a.sheet

    /** A blue link inside text. */
    val Link: Color get() = a.link

    /** The "who" chip in the viewer. */
    val ChipWho: Color get() = a.chipWho

    /** The "when" chip in the viewer. */
    val ChipWhen: Color get() = a.chipWhen

    /** The "where" chip in the viewer. */
    val ChipWhere: Color get() = a.chipWhere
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
