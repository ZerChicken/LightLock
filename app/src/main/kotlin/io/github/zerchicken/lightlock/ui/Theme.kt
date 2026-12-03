package io.github.zerchicken.lightlock.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Ink = Color(0xFF111111)
private val Paper = Color(0xFFFFFFFF)

// Black and white with grey surfaces and no accent color: the content is the only thing with weight.
private val LightColors = lightColorScheme(
    primary = Ink,
    onPrimary = Paper,
    secondary = Color(0xFF555555),
    onSecondary = Paper,
    primaryContainer = Color(0xFFE9E9E9),
    onPrimaryContainer = Ink,
    secondaryContainer = Color(0xFFE9E9E9),
    onSecondaryContainer = Ink,
    background = Paper,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = Color(0xFFF2F2F2),
    onSurfaceVariant = Color(0xFF666666),
    surfaceContainerLowest = Paper,
    surfaceContainerLow = Color(0xFFF8F8F8),
    surfaceContainer = Color(0xFFF4F4F4),
    surfaceContainerHigh = Color(0xFFF0F0F0),
    surfaceContainerHighest = Color(0xFFEEEEEE),
    outline = Color(0xFFB5B5B5),
    outlineVariant = Color(0xFFE2E2E2),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFF2F2F2),
    onPrimary = Ink,
    secondary = Color(0xFFB5B5B5),
    onSecondary = Ink,
    primaryContainer = Color(0xFF2C2C2C),
    onPrimaryContainer = Color(0xFFF2F2F2),
    secondaryContainer = Color(0xFF2C2C2C),
    onSecondaryContainer = Color(0xFFF2F2F2),
    background = Color(0xFF111111),
    onBackground = Color(0xFFF2F2F2),
    surface = Color(0xFF111111),
    onSurface = Color(0xFFF2F2F2),
    surfaceVariant = Color(0xFF1E1E1E),
    onSurfaceVariant = Color(0xFFA8A8A8),
    surfaceContainerLowest = Color(0xFF0C0C0C),
    surfaceContainerLow = Color(0xFF161616),
    surfaceContainer = Color(0xFF1A1A1A),
    surfaceContainerHigh = Color(0xFF212121),
    surfaceContainerHighest = Color(0xFF282828),
    outline = Color(0xFF666666),
    outlineVariant = Color(0xFF303030),
)

@Composable
fun LightLockTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) DarkColors else LightColors
    MaterialTheme(colorScheme = colors, content = content)
}
