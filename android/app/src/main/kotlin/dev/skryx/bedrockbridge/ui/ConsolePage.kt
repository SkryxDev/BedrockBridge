package dev.skryx.bedrockbridge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.skryx.bedrockbridge.R
import uniffi.bridge_ffi.Console
import uniffi.bridge_ffi.allConsoles
import uniffi.bridge_ffi.consoleLook
import uniffi.bridge_ffi.renderConsole

/** The console that texts and drawings refer to. */
val LocalConsole = staticCompositionLocalOf { Console.XBOX }

private val Looks by lazy { allConsoles().associateWith(::consoleLook) }
val Console.look get() = Looks.getValue(this)

/** Asks what the user plays on. The first time nothing is [chosen] yet and there is nowhere to go back to. */
@Composable
fun ConsolePage(chosen: Console?, onBack: () -> Unit, onChoose: (Console) -> Unit) {
    Box(Modifier.fillMaxSize().background(Night.bedrock).verticalScroll(rememberScrollState()), Alignment.TopCenter) {
        Column(Modifier.pageMargins().padding(top = 10.dp, bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
            if (chosen == null) {
                Column(Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp)) {
                    Text(
                        stringResource(R.string.console_question), Modifier.semantics { heading() },
                        style = MaterialTheme.typography.headlineMedium, color = Night.text,
                    )
                    Note(R.string.console_question_detail)
                }
            } else {
                PageTitle(stringResource(R.string.console_title), onBack)
            }
            allConsoles().forEach { ConsoleCard(it, it == chosen) { onChoose(it) } }
            Note(R.string.console_all, Modifier.padding(horizontal = 4.dp))
        }
    }
}

@Composable
private fun Note(text: Int, modifier: Modifier = Modifier) {
    Text(
        stringResource(text), modifier.padding(top = 4.dp),
        style = MaterialTheme.typography.bodyMedium, color = Night.textSoft,
    )
}

@Composable
private fun ConsoleCard(console: Console, chosen: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        Modifier.fillMaxWidth().clip(shape)
            .then(if (chosen) Modifier.border(2.dp, Night.lantern, shape) else Modifier)
            .selectable(chosen, role = Role.RadioButton, onClick = onClick),
    ) {
        Box(Modifier.matchParentSize()) { CorePicture { columns, rows -> renderConsole(console, columns, rows) } }
        Spacer(
            Modifier.matchParentSize().background(
                Brush.linearGradient(0f to Night.shade.copy(alpha = 0.8f), 0.5f to Night.shade.copy(alpha = 0.3f), 0.7f to Color.Transparent),
            ),
        )
        Box(Modifier.fillMaxWidth().heightIn(min = 168.dp).padding(16.dp), Alignment.BottomStart) {
            Text(console.look.name, style = MaterialTheme.typography.titleMedium, color = Night.text)
        }
        if (chosen) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(12.dp).size(30.dp).background(Night.lantern, RoundedCornerShape(10.dp)),
                Alignment.Center,
            ) { Icon(Icons.Check, null, Modifier.size(18.dp), Night.onLantern) }
        }
    }
}
