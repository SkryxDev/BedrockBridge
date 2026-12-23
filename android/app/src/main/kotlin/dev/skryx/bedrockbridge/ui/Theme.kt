package dev.skryx.bedrockbridge.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Gli stessi colori del banner: notte, pietra, legno al tramonto, erba.
private val Light = lightColorScheme(
    primary = Color(0xFF23405A),
    onPrimary = Color.White,
    secondary = Color(0xFF9A5A1E),
    onSecondary = Color.White,
    tertiary = Color(0xFF1F7A57),
    onTertiary = Color.White,
    background = Color(0xFFF4F6F9),
    onBackground = Color(0xFF172233),
    surface = Color(0xFFF4F6F9),
    onSurface = Color(0xFF172233),
    onSurfaceVariant = Color(0xFF4A586C),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFE8EDF3),
    secondaryContainer = Color(0xFFFFE6CF),
    onSecondaryContainer = Color(0xFF4A2A0A),
    error = Color(0xFFB3261E),
    outline = Color(0xFF7B889A),
    outlineVariant = Color(0xFFCBD4DF),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFFFB36B),
    onPrimary = Color(0xFF3B2106),
    secondary = Color(0xFFFFB36B),
    onSecondary = Color(0xFF3B2106),
    tertiary = Color(0xFF6FD3A9),
    onTertiary = Color(0xFF06301F),
    background = Color(0xFF111827),
    onBackground = Color(0xFFE6ECF3),
    surface = Color(0xFF111827),
    onSurface = Color(0xFFE6ECF3),
    onSurfaceVariant = Color(0xFFA9B6C6),
    surfaceContainer = Color(0xFF1B2638),
    surfaceContainerHigh = Color(0xFF263449),
    secondaryContainer = Color(0xFF4A3017),
    onSecondaryContainer = Color(0xFFFFDDBB),
    error = Color(0xFFFFB4AB),
    outline = Color(0xFF74849A),
    outlineVariant = Color(0xFF35455C),
)

// Angoli appena smussati: blocchi, non pillole.
private val Blocks = Shapes(
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(8.dp),
)

@Composable
fun BridgeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        shapes = Blocks,
        content = content,
    )
}
