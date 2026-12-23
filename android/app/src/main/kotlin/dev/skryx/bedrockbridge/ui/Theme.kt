package dev.skryx.bedrockbridge.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.skryx.bedrockbridge.R

/** I colori del banner, visti di notte. */
object Night {
    val bedrock = Color(0xFF10151F)
    val slot = Color(0xFF090D14)
    val panel = Color(0xFF1B2433)
    val tile = Color(0xFF253147)
    val button = Color(0xFF2B384D)
    val line = Color(0xFF33415A)
    val divider = Color(0xFF2A3548)
    val shade = Color(0xFF070B12)
    val text = Color(0xFFEEF3F8)
    val textOnPicture = Color(0xFFD3DCE7)
    val textSoft = Color(0xFFA7B4C5)
    val hint = Color(0xFF8794A8)
    val lantern = Color(0xFFFFB36B)
    val lanternLight = Color(0xFFFFD9A8)
    val onLantern = Color(0xFF2E1804)
    val grass = Color(0xFF7ED3B1)
    val alarm = Color(0xFFFF9C8F)
}

private val Colors = darkColorScheme(
    primary = Night.lantern,
    onPrimary = Night.onLantern,
    secondary = Night.grass,
    background = Night.bedrock,
    onBackground = Night.text,
    surface = Night.bedrock,
    onSurface = Night.text,
    onSurfaceVariant = Night.textSoft,
    surfaceContainer = Night.panel,
    error = Night.alarm,
    outline = Night.line,
)

private val JetBrainsMono = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_semibold, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
    Font(R.font.jetbrains_mono_extrabold, FontWeight.ExtraBold),
)

/** Il font è largo: le righe si stringono un po' tra una lettera e l'altra. */
private fun mono(size: Double, line: Int, weight: FontWeight = FontWeight.Normal, spacing: TextUnit = (-0.02).em) =
    TextStyle(fontFamily = JetBrainsMono, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing)

private val Type = Typography(
    headlineLarge = mono(32.0, 40, FontWeight.ExtraBold, (-0.04).em),
    headlineMedium = mono(26.0, 34, FontWeight.Bold, (-0.04).em),
    titleLarge = mono(19.0, 26, FontWeight.Bold, (-0.03).em),
    titleMedium = mono(17.5, 25, FontWeight.Bold, (-0.04).em),
    titleSmall = mono(15.0, 21, FontWeight.SemiBold),
    bodyLarge = mono(14.5, 22),
    bodyMedium = mono(14.0, 21),
    bodySmall = mono(12.5, 18),
    labelLarge = mono(17.0, 24, FontWeight.Bold),
    labelMedium = mono(14.5, 20, FontWeight.Bold),
    labelSmall = mono(12.0, 17, FontWeight.SemiBold),
)

/** Falso quando chi usa l'app ha spento le animazioni dalle impostazioni. */
val LocalAnimations = staticCompositionLocalOf { true }

@Composable
fun BridgeTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, typography = Type, content = content)
}
