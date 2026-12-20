package ru.volk.gallerymobile.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val WolfNight = darkColorScheme(
    primary = Color(0xFF9FC6E8),
    onPrimary = Color(0xFF0B1520),
    secondary = Color(0xFF7E9DB5),
    background = Color(0xFF0B1016),
    onBackground = Color(0xFFE6EDF3),
    surface = Color(0xFF141C24),
    onSurface = Color(0xFFE6EDF3),
    surfaceVariant = Color(0xFF1E2A35),
    onSurfaceVariant = Color(0xFFA9BCCB)
)

private val WolfDay = lightColorScheme(
    primary = Color(0xFF2C5C82),
    onPrimary = Color.White,
    secondary = Color(0xFF4A6B83),
    background = Color(0xFFF6F8FA),
    onBackground = Color(0xFF101820),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF101820),
    surfaceVariant = Color(0xFFE7EDF2),
    onSurfaceVariant = Color(0xFF44586A)
)

@Composable
fun GalleryMobileTheme(content: @Composable () -> Unit) {
    val scheme = if (isSystemInDarkTheme()) WolfNight else WolfDay
    MaterialTheme(colorScheme = scheme, content = content)
}
