package dev.skryx.bedrockbridge.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Il lato di un pixel della scena: anche angoli e bordi dei comandi stanno su questa griglia. */
val Pixel: Dp = 4.dp

/** I colori del banner, visti di notte. */
object Night {
    val sky = Color(0xFF121A2B)
    val bedrock = Color(0xFF10151F)
    val slot = Color(0xFF090D14)
    val panel = Color(0xFF1B2433)
    val panelLight = Color(0xFF2D3A4E)
    val panelDark = Color(0xFF0A0E16)
    val text = Color(0xFFEEF3F8)
    val textSoft = Color(0xFFA7B4C5)
    val lantern = Color(0xFFFFB36B)
    val lanternLight = Color(0xFFFFD9A8)
    val lanternDark = Color(0xFFA9612B)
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
    outline = Night.panelLight,
)

private val Type = Typography(
    headlineMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.01).em),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 24.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 24.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
)

/** Un rettangolo a cui manca un pixel per angolo: l'unica curva permessa in un mondo a blocchi. */
class BlockShape(private val step: Dp = Pixel) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(blockPath(size, with(density) { step.toPx() }))
}

fun blockPath(size: Size, step: Float): Path = Path().apply {
    val (w, h) = size
    moveTo(step, 0f)
    lineTo(w - step, 0f)
    lineTo(w - step, step)
    lineTo(w, step)
    lineTo(w, h - step)
    lineTo(w - step, h - step)
    lineTo(w - step, h)
    lineTo(step, h)
    lineTo(step, h - step)
    lineTo(0f, h - step)
    lineTo(0f, step)
    lineTo(step, step)
    close()
}

@Composable
fun BridgeTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, typography = Type, content = content)
}
