package ru.volk.gallerymobile.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Палитра один-в-один как `:root` в webstyle.css — тёмная, как на сайте.
 * --bg #0c0e12 · --panel #15181f · --panel-2 #1c202a · --line #262b36
 * --text #e8ebf1 · --muted #8d95a5 · --accent #5b8dff
 */
object WebColors {
    val Bg = Color(0xFF0C0E12)
    val Panel = Color(0xFF15181F)
    val Panel2 = Color(0xFF1C202A)
    val Line = Color(0xFF262B36)
    val Text = Color(0xFFE8EBF1)
    val Muted = Color(0xFF8D95A5)
    val Accent = Color(0xFF5B8DFF)

    /** активная карточка: `background: rgba(91,141,255,.18)` + `color: #bcd0ff` */
    val AccentSoft = Color(0x2E5B8DFF)
    val AccentText = Color(0xFFBCD0FF)
    val AccentMuted = Color(0xFF9DB6EE)
}

private val WebScheme = darkColorScheme(
    primary = WebColors.Accent,
    onPrimary = Color(0xFFFFFFFF),
    secondary = WebColors.Accent,
    onSecondary = Color(0xFFFFFFFF),
    background = WebColors.Bg,
    onBackground = WebColors.Text,
    surface = WebColors.Panel,
    onSurface = WebColors.Text,
    surfaceVariant = WebColors.Panel2,
    onSurfaceVariant = WebColors.Muted,
    outline = WebColors.Line
)

@Composable
fun GalleryMobileTheme(content: @Composable () -> Unit) {
    // у сайта нет светлой темы — не выдумываем свою
    MaterialTheme(colorScheme = WebScheme, content = content)
}
