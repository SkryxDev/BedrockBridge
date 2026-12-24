package dev.skryx.bedrockbridge.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.skryx.bedrockbridge.BridgeUiState
import dev.skryx.bedrockbridge.NetworkNotice
import dev.skryx.bedrockbridge.R
import dev.skryx.bedrockbridge.Stage

/** Half a screen that rises after play: the bridge being built and how far we are. */
@Composable
fun PlayPanel(
    open: Boolean,
    state: BridgeUiState,
    /** What the user calls the server. */
    title: String,
    notice: NetworkNotice?,
    onHide: () -> Unit,
    onStop: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val denied = notice == NetworkNotice.PermissionDenied && !state.running
    val busy = state.stage != Stage.Idle
    val console = LocalConsole.current.look.shortName
    // While the panel goes down it must keep showing the last thing it said.
    var last by remember { mutableStateOf(state) }
    if (busy) last = state
    val shown = if (denied) BridgeUiState() else last
    BottomPanel(open && (busy || denied), onHide) {
        Box(contentAlignment = Alignment.TopCenter) {
            BridgeScene(shown.stage, SceneFrame.Panel)
            PanelHandle()
        }
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 12.dp).panelBottom()) {
            Words(shown, title, denied, onStop, onOpenSettings)
            if (notice != null && !denied) {
                Text(
                    stringResource(if (notice == NetworkNotice.NoWifi) R.string.network_none else R.string.network_vpn, console),
                    Modifier.padding(bottom = 14.dp).fillMaxWidth()
                        .background(Night.onLantern, RoundedCornerShape(16.dp)).padding(14.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = Night.lanternLight,
                )
            }
            if (hasLargeText()) {
                Column(Modifier.padding(bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Steps(shown.stage) { icon, name, detail, step -> StepLine(icon, name, detail, step) }
                }
            } else {
                Row(
                    Modifier.height(IntrinsicSize.Max).padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) { Steps(shown.stage) { icon, name, detail, step -> StepBox(icon, name, detail, step) } }
            }
        }
    }
}

@Composable
private fun Words(
    state: BridgeUiState, title: String, denied: Boolean, onStop: () -> Unit, onOpenSettings: () -> Unit,
) {
    val detail = state.error?.let(::sentence).orEmpty()
    val console = LocalConsole.current.look.shortName
    // Among the LAN games the server appears under the name it gave itself, not the one chosen in the app.
    val inGame = state.server?.name ?: title
    val (head, body) = when (state.stage) {
        Stage.Idle -> stringResource(R.string.permission_title) to stringResource(R.string.permission_denied, console)
        Stage.StartFailed -> stringResource(R.string.start_failed_title) to detail
        Stage.Contacting -> stringResource(R.string.contacting_title) to stringResource(R.string.contacting_body)
        Stage.ServerDown -> stringResource(R.string.down_title) to stringResource(R.string.down_body, detail)
        Stage.WaitingConsole -> stringResource(R.string.waiting_title, console) to stringResource(R.string.waiting_body, inGame)
        Stage.ConsoleFound -> stringResource(R.string.found_title, console) to stringResource(R.string.found_body, inGame)
        Stage.Joining -> stringResource(R.string.joining_title, console) to stringResource(R.string.joining_body)
        Stage.JoinFailed -> stringResource(R.string.failed_title, console) to stringResource(R.string.failed_body, detail, console)
        Stage.Transferred ->
            stringResource(R.string.transferred_title, title, console) to stringResource(R.string.transferred_body)
    }
    val done = state.stage == Stage.Transferred || state.stage == Stage.StartFailed
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        AnimatedContent(
            head, Modifier.weight(1f), transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "title",
        ) {
            Text(
                it,
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                color = Night.text,
                maxLines = if (hasLargeText()) 4 else 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        SoftButton(
            stringResource(if (denied) R.string.open_settings else if (done) R.string.close else R.string.stop),
            if (denied) onOpenSettings else onStop,
            Modifier.widthIn(min = 88.dp),
        )
    }
    val waiting = state.stage in setOf(Stage.WaitingConsole, Stage.ConsoleFound, Stage.JoinFailed)
    Column(Modifier.padding(top = 6.dp, bottom = 14.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
        AnimatedContent(body, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "explanation") {
            Text(
                it,
                Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.bodyMedium,
                color = Night.textSoft,
                minLines = 2,
            )
        }
        if (waiting && state.server?.secure == false) {
            Text(
                stringResource(R.string.server_insecure, console),
                Modifier.padding(top = 6.dp),
                style = MaterialTheme.typography.bodySmall,
                color = Night.lantern,
            )
        }
    }
}

private enum class Step(val color: Color) { Later(Night.hint), Now(Night.lantern), Done(Night.grass), Wrong(Night.alarm) }

@Composable
private fun Steps(stage: Stage, show: @Composable (icon: List<String>, name: String, detail: String, step: Step) -> Unit) {
    val (server, serverText) = when (stage) {
        Stage.Idle, Stage.StartFailed -> Step.Later to R.string.step_later
        Stage.Contacting -> Step.Now to R.string.step_server_calling
        Stage.ServerDown -> Step.Wrong to R.string.step_server_down
        else -> Step.Done to R.string.step_server_on
    }
    val (console, consoleText) = when {
        stage < Stage.WaitingConsole -> Step.Later to R.string.step_later
        stage == Stage.WaitingConsole -> Step.Now to R.string.step_console_searching
        else -> Step.Done to R.string.step_console_found
    }
    val (game, gameText) = when (stage) {
        Stage.ConsoleFound -> Step.Now to R.string.step_game_choose
        Stage.Joining -> Step.Now to R.string.step_game_joining
        Stage.JoinFailed -> Step.Wrong to R.string.step_game_failed
        Stage.Transferred -> Step.Done to R.string.step_game_done
        else -> Step.Later to R.string.step_game_later
    }
    show(ServerIcon, stringResource(R.string.step_server), stringResource(serverText), server)
    val look = LocalConsole.current.look
    show(look.icon, look.shortName, stringResource(consoleText), console)
    show(PadIcon, stringResource(R.string.step_game), stringResource(gameText), game)
}

@Composable
private fun Modifier.stepFrame(step: Step, color: Color): Modifier {
    val shape = RoundedCornerShape(18.dp)
    val marked = step == Step.Now || step == Step.Wrong
    return background(Night.panel, shape)
        .border(if (marked) 2.dp else 1.dp, if (marked) color else Night.line, shape)
        .semantics(mergeDescendants = true) {}
}

@Composable
private fun StepLine(icon: List<String>, name: String, detail: String, step: Step) {
    val color by animateColorAsState(step.color, label = "color")
    Row(
        Modifier.fillMaxWidth().stepFrame(step, color).padding(horizontal = 16.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(32.dp), Alignment.Center) { PixelIcon(icon, color) }
        Column {
            Text(name, style = MaterialTheme.typography.labelSmall, color = if (step == Step.Later) Night.hint else Night.text)
            Text(detail, style = MaterialTheme.typography.labelSmall, color = color)
        }
    }
}

@Composable
private fun RowScope.StepBox(icon: List<String>, name: String, detail: String, step: Step) {
    val color by animateColorAsState(step.color, label = "color")
    Column(
        Modifier.weight(1f).fillMaxHeight().heightIn(min = 80.dp).stepFrame(step, color)
            .padding(horizontal = 4.dp, vertical = 11.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.height(20.dp), Alignment.Center) { PixelIcon(icon, color) }
        Text(
            name,
            Modifier.padding(top = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            color = if (step == Step.Later) Night.hint else Night.text,
            textAlign = TextAlign.Center,
        )
        Text(
            detail,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize * 0.94f),
            color = color,
            textAlign = TextAlign.Center,
        )
    }
}
