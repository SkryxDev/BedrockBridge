package dev.skryx.bedrockbridge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

enum class BlockTone(val face: Color, val light: Color, val dark: Color, val label: Color) {
    Lantern(Night.lantern, Night.lanternLight, Night.lanternDark, Night.onLantern),
    Stone(Color(0xFF33425A), Color(0xFF4C5F7C), Color(0xFF1A2434), Night.text),
}

/** Un pulsante che è un blocco: ha uno spessore, e premendolo affonda. */
@Composable
fun BlockButton(text: String, tone: BlockTone, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    Box(
        modifier
            .heightIn(min = 60.dp)
            .drawBehind {
                val step = Pixel.toPx()
                val sunk = if (pressed) step else 0f
                val face = Size(size.width, size.height - step)
                translate(top = sunk) {
                    if (!pressed) translate(top = step) { drawPath(blockPath(face, step), tone.dark) }
                    drawPath(blockPath(face, step), tone.face)
                    drawRect(tone.light, Offset(step, 0f), Size(size.width - 2 * step, step))
                }
            }
            .then(if (focused) Modifier.border(2.dp, Night.text, BlockShape()) else Modifier)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            Modifier.offset { IntOffset(0, (if (pressed) Pixel / 2 else -Pixel / 2).roundToPx()) },
            color = tone.label,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

/** Azioni secondarie: testo, con un'area di tocco piena. */
@Composable
fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Night.lantern, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    color: Color = Night.panel,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.fillMaxWidth().background(color, BlockShape()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

/** Il campo dell'indirizzo, incassato nella roccia come la casella di un inventario. */
@Composable
fun AddressSlot(
    state: TextFieldState,
    label: String,
    hint: String,
    support: String,
    error: String?,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val edge = when {
        error != null -> Night.alarm
        focused -> Night.lantern
        else -> Night.panelLight
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = Night.textSoft)
        BasicTextField(
            state = state,
            modifier = Modifier.fillMaxWidth().semantics {
                contentDescription = label
                if (error != null) error(error)
            },
            textStyle = LocalTextStyle.current.merge(MaterialTheme.typography.bodyLarge)
                .copy(color = Night.text, fontFamily = FontFamily.Monospace),
            lineLimits = TextFieldLineLimits.SingleLine,
            cursorBrush = SolidColor(Night.lantern),
            interactionSource = interaction,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Go,
            ),
            onKeyboardAction = { onSubmit() },
            decorator = { field ->
                Box(
                    Modifier
                        .heightIn(min = 56.dp)
                        .drawBehind {
                            val step = Pixel.toPx()
                            val rim = step / 2
                            drawPath(blockPath(size, step), edge)
                            translate(rim, rim) {
                                drawPath(blockPath(Size(size.width - 2 * rim, size.height - 2 * rim), step), Night.slot)
                            }
                            drawRect(Night.panelDark, Offset(step + rim, rim), Size(size.width - 2 * (step + rim), step))
                        }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (state.text.isEmpty()) {
                        Text(
                            hint,
                            style = MaterialTheme.typography.bodyLarge,
                            fontFamily = FontFamily.Monospace,
                            color = Color(0xFF7D8BA0),
                        )
                    }
                    field()
                }
            },
        )
        Text(
            error?.replaceFirstChar(Char::uppercase) ?: support,
            style = MaterialTheme.typography.bodyMedium,
            color = if (error != null) Night.alarm else Night.textSoft,
        )
    }
}
