package io.github.zerchicken.lightlock.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// The logo's palette. Ice is the blue of its background (#8999FF to #D0D6FF), snow is the white of its
// padlock. Page = pale ice, "snow" blocks = white (light) or a lifted deep blue (dark), text = deep ice
// navy. Controls and text use deeper shades of the same hue so they stay readable (WCAG AA).
private val IceNavy = Color(0xFF13173D)
private val Snow = Color(0xFFFFFFFF)

private val LightColors = lightColorScheme(
    primary = Color(0xFF4655D9),
    onPrimary = Snow,
    secondary = Color(0xFF5C68B8),
    onSecondary = Snow,
    primaryContainer = Color(0xFFD0D6FF),
    onPrimaryContainer = Color(0xFF0E1560),
    secondaryContainer = Color(0xFFDDE1FF),
    onSecondaryContainer = Color(0xFF161C5C),
    background = Color(0xFFF0F2FF),
    onBackground = IceNavy,
    surface = Color(0xFFF0F2FF),
    onSurface = IceNavy,
    surfaceVariant = Color(0xFFE4E8FF),
    onSurfaceVariant = Color(0xFF4A5088),
    surfaceContainerLowest = Snow,
    surfaceContainerLow = Snow, // the snow blocks (see SnowBlock)
    surfaceContainer = Color(0xFFE9ECFF),
    surfaceContainerHigh = Color(0xFFE2E6FF),
    surfaceContainerHighest = Color(0xFFDADFFF),
    outline = Color(0xFF7A84C8),
    outlineVariant = Color(0xFFCBD1FF),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFAAB5FF),
    onPrimary = Color(0xFF0E1460),
    secondary = Color(0xFFB6BDF0),
    onSecondary = Color(0xFF161C5C),
    primaryContainer = Color(0xFF2B33A0),
    onPrimaryContainer = Color(0xFFDDE1FF),
    secondaryContainer = Color(0xFF2A3170),
    onSecondaryContainer = Color(0xFFDDE1FF),
    background = Color(0xFF0D1030),
    onBackground = Color(0xFFE8EBFF),
    surface = Color(0xFF0D1030),
    onSurface = Color(0xFFE8EBFF),
    surfaceVariant = Color(0xFF1E2453),
    onSurfaceVariant = Color(0xFFAEB5E8),
    surfaceContainerLowest = Color(0xFF090B25),
    surfaceContainerLow = Color(0xFF1A1F4C), // the snow blocks (see SnowBlock)
    surfaceContainer = Color(0xFF171C47),
    surfaceContainerHigh = Color(0xFF1E2453),
    surfaceContainerHighest = Color(0xFF262C5E),
    outline = Color(0xFF6E78C0),
    outlineVariant = Color(0xFF2E3568),
)

// Soft, a little uneven corners everywhere, like drifts; ice is the angular counterpart (IceSlab).
private val LightLockShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun LightLockTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) DarkColors else LightColors
    MaterialTheme(colorScheme = colors, shapes = LightLockShapes, content = content)
}
