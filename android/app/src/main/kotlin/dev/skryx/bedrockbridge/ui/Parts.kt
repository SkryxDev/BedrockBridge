package dev.skryx.bedrockbridge.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.skryx.bedrockbridge.R

/** A square button with just an icon. */
@Composable
fun IconTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    color: Color = Night.tile,
    tint: Color = Night.text,
) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(size / 3)).background(color)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(size * 0.48f), tint) }
}

/** A page's main action: there is only one. */
@Composable
fun MainButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    ButtonBox(text, onClick, modifier.fillMaxWidth().heightIn(min = 60.dp), 20.dp, Night.lantern, Night.onLantern, large = true)
}

@Composable
fun SoftButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = Night.text) {
    ButtonBox(text, onClick, modifier.heightIn(min = 46.dp), 16.dp, Night.button, tint, large = false)
}

@Composable
private fun ButtonBox(
    text: String, onClick: () -> Unit, modifier: Modifier, corner: Dp, color: Color, tint: Color, large: Boolean,
) {
    Box(
        modifier.clip(RoundedCornerShape(corner)).background(color)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 18.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        val type = MaterialTheme.typography
        Text(text, color = tint, style = if (large) type.labelLarge else type.labelMedium, textAlign = TextAlign.Center)
    }
}

/** A text field with its label above. */
@Composable
fun Field(
    state: TextFieldState,
    label: String,
    hint: String,
    keyboard: KeyboardOptions,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    filter: InputTransformation? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val edge = when {
        error != null -> Night.alarm
        focused -> Night.lantern
        else -> Night.line
    }
    val shape = RoundedCornerShape(18.dp)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Night.textSoft)
        BasicTextField(
            state = state,
            modifier = Modifier.fillMaxWidth().semantics {
                contentDescription = label
                if (error != null) error(error)
            },
            inputTransformation = filter,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = Night.text),
            lineLimits = TextFieldLineLimits.SingleLine,
            cursorBrush = SolidColor(Night.lantern),
            interactionSource = interaction,
            keyboardOptions = keyboard,
            onKeyboardAction = { onSubmit() },
            decorator = { field ->
                Box(
                    Modifier.heightIn(min = 56.dp).background(Night.panel, shape)
                        .border(if (focused || error != null) 2.dp else 1.dp, edge, shape)
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (state.text.isEmpty()) {
                        Text(hint, style = MaterialTheme.typography.bodyLarge, color = Night.hint, maxLines = 1)
                    }
                    field()
                }
            },
        )
    }
}

/** A secondary page: back, title and scrolling content. */
@Composable
fun SubPage(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Night.bedrock).verticalScroll(rememberScrollState()), Alignment.TopCenter) {
        Column(
            Modifier.pageMargins().padding(top = 10.dp, bottom = 24.dp),
        ) {
            PageTitle(title, onBack)
            content()
        }
    }
}

/** The margins of every page, clear of the camera and the gesture bar. */
@Composable
fun Modifier.pageMargins(): Modifier =
    windowInsetsPadding(WindowInsets.safeDrawing).widthIn(max = 600.dp).fillMaxWidth().padding(horizontal = 16.dp)

@Composable
fun PageTitle(title: String, onBack: () -> Unit) {
    Row(
        Modifier.padding(bottom = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BackButton(onBack)
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium, color = Night.text)
    }
}

@Composable
fun BackButton(onBack: () -> Unit, color: Color = Night.tile) =
    IconTile(Icons.Back, stringResource(R.string.back), onBack, size = 46.dp, color = color)

@Composable
fun SectionLabel(text: String) {
    Text(
        text,
        Modifier.padding(start = 6.dp, end = 6.dp, bottom = 7.dp).semantics { heading() },
        style = MaterialTheme.typography.bodySmall,
        color = Night.textSoft,
    )
}

/** Rows gathered in a card. */
@Composable
fun Group(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.padding(bottom = 18.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Night.panel),
        content = content,
    )
}

@Composable
fun GroupRow(
    title: String,
    detail: String?,
    modifier: Modifier = Modifier,
    first: Boolean = false,
    tint: Color = Night.text,
    lead: (@Composable () -> Unit)? = null,
    end: @Composable () -> Unit = {},
) {
    Row(
        modifier
            .drawBehind {
                if (!first) drawLine(Night.divider, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
            }
            .fillMaxWidth().heightIn(min = 62.dp).padding(horizontal = 16.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        lead?.invoke()
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = tint)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = Night.textSoft)
        }
        end()
    }
}

/** A row that leads to another page, or out of the app if [external]. */
@Composable
fun LinkRow(title: String, detail: String?, onClick: () -> Unit, first: Boolean = false, external: Boolean = false) {
    GroupRow(title, detail, Modifier.clickable(role = Role.Button, onClick = onClick), first) {
        Icon(
            if (external) Icons.External else Icons.Forward, null, Modifier.size(18.dp),
            if (external) Night.lantern else Night.hint,
        )
    }
}

@Composable
fun SwitchRow(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit, first: Boolean = false) {
    GroupRow(
        title, detail,
        Modifier.toggleable(checked, role = Role.Switch, onValueChange = onChange),
        first,
    ) {
        val track by animateColorAsState(if (checked) Night.lantern else Night.line, label = "track")
        val thumb by animateColorAsState(if (checked) Night.onLantern else Night.textSoft, label = "knob")
        val shift by animateDpAsState(if (checked) 24.dp else 4.dp, label = "position")
        Box(Modifier.size(50.dp, 30.dp).background(track, CircleShape)) {
            Box(Modifier.offset { IntOffset(shift.roundToPx(), 4.dp.roundToPx()) }.size(22.dp).background(thumb, CircleShape))
        }
    }
}

/** A panel that rises from the bottom. It also closes by dragging it down or tapping outside. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BottomPanel(visible: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    // A bit of the page always stays uncovered, to tap and close.
    val density = LocalDensity.current
    val tallest = with(density) {
        (LocalWindowInfo.current.containerSize.height - WindowInsets.statusBars.getTop(density)).toDp() - 24.dp
    }
    val state = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    LaunchedEffect(visible) { if (!visible) state.hide() }
    if (!visible && !state.isVisible) return
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = Night.bedrock,
        contentColor = Night.text,
        scrimColor = Color(0xFF05080E).copy(alpha = 0.62f),
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0) },
        properties = ModalBottomSheetProperties(
            isAppearanceLightStatusBars = false, isAppearanceLightNavigationBars = false,
        ),
    ) { Column(Modifier.heightIn(max = tallest).verticalScroll(rememberScrollState()), content = content) }
}

/** With the text this large, what stands side by side no longer fits. */
@Composable
fun hasLargeText(): Boolean = LocalDensity.current.fontScale >= 1.5f

@Composable
fun PanelHandle(modifier: Modifier = Modifier) {
    Box(modifier.padding(vertical = 10.dp).size(36.dp, 4.dp).background(Night.textOnPicture.copy(alpha = 0.8f), CircleShape))
}

/** The bottom of a panel, above the gesture bar. */
@Composable
fun Modifier.panelBottom(): Modifier =
    windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)).padding(bottom = 14.dp)

/** The core's messages are fragments: here they become full sentences. */
fun sentence(text: String): String {
    val start = text.replaceFirstChar(Char::uppercase)
    return if (start.isEmpty() || start.last() in ".?!") start else "$start."
}
