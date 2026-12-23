package dev.skryx.bedrockbridge.ui

import android.content.ClipData
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.skryx.bedrockbridge.BridgeUiState
import dev.skryx.bedrockbridge.R
import dev.skryx.bedrockbridge.SavedServer
import dev.skryx.bedrockbridge.Stage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import uniffi.bridge_ffi.ServerInfo

enum class NetworkNotice { NoWifi, Vpn, PermissionDenied }

/** Ciò che l'utente può fare dalla schermata. */
class BridgeActions(
    val onStart: () -> Unit,
    val onStartSaved: (SavedServer) -> Unit,
    val onForget: (SavedServer) -> Unit,
    val onStop: () -> Unit,
    val onShareLog: (String) -> Unit,
    val onOpenSettings: () -> Unit,
)

private const val VISIBLE_LOG_LINES = 80

@Composable
fun BridgeScreen(
    state: BridgeUiState,
    log: List<String>,
    address: TextFieldState,
    addressError: String?,
    recent: List<SavedServer>,
    notice: NetworkNotice?,
    actions: BridgeActions,
) {
    val scroll = rememberScrollState()
    BoxWithConstraints(Modifier.fillMaxSize().background(Night.bedrock)) {
        val content = @Composable {
            Content(state, log, address, addressError, recent, notice, actions)
        }
        if (maxWidth > maxHeight && maxWidth >= 640.dp) {
            Row {
                BridgeScene(state.stage, Modifier.weight(1f).fillMaxHeight())
                Column(
                    Modifier.weight(1f).imePadding().verticalScroll(scroll)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End + WindowInsetsSides.Vertical))
                        .padding(top = 16.dp),
                ) { content() }
            }
        } else {
            Column(
                Modifier.imePadding().verticalScroll(scroll),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BridgeScene(state.stage)
                Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))) {
                    content()
                }
            }
            StatusBarShade(scroll)
        }
    }
}

/** Quando la scena scorre via, il testo non deve finire sotto l'orologio. */
@Composable
private fun StatusBarShade(scroll: ScrollState) {
    val scrolled by remember(scroll) { derivedStateOf { scroll.value > 0 } }
    if (scrolled) {
        Spacer(
            Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(Night.sky),
        )
    }
}

@Composable
private fun Content(
    state: BridgeUiState,
    log: List<String>,
    address: TextFieldState,
    addressError: String?,
    recent: List<SavedServer>,
    notice: NetworkNotice?,
    actions: BridgeActions,
) {
    Column(
        Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Headline(state)
        if (!state.running && state.error != null) {
            Panel(color = Night.onLantern) {
                Text(
                    sentence(state.error),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Night.alarm,
                )
            }
        }
        notice?.let { Notice(it, actions.onOpenSettings) }
        AnimatedContent(
            state.running,
            transitionSpec = { (fadeIn() + slideInVertically { it / 12 }) togetherWith fadeOut() },
            label = "comandi",
        ) { running ->
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                if (running) {
                    ServerPanel(state.address, state.server)
                    BlockButton(stringResource(R.string.stop), BlockTone.Stone, actions.onStop, Modifier.fillMaxWidth())
                } else {
                    ServerForm(address, addressError, actions.onStart)
                    if (recent.isNotEmpty()) Recent(recent, actions)
                }
            }
        }
        if (log.isNotEmpty()) Log(log, actions.onShareLog)
    }
}

@Composable
private fun ServerForm(address: TextFieldState, error: String?, onStart: () -> Unit) {
    val focus = LocalFocusManager.current
    val submit = { focus.clearFocus(); onStart() }
    // Con la tastiera aperta deve restare visibile anche il pulsante, non solo il campo.
    val form = remember { BringIntoViewRequester() }
    var editing by remember { mutableStateOf(false) }
    val keyboard = WindowInsets.ime
    val density = LocalDensity.current
    LaunchedEffect(editing) {
        if (editing) snapshotFlow { keyboard.getBottom(density) }.collectLatest { form.bringIntoView() }
    }
    Column(
        Modifier.bringIntoViewRequester(form).onFocusChanged { editing = it.hasFocus }.padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        AddressSlot(
            state = address,
            label = stringResource(R.string.address_label),
            hint = stringResource(R.string.address_hint),
            support = stringResource(R.string.address_support),
            error = error,
            onSubmit = submit,
        )
        BlockButton(stringResource(R.string.start), BlockTone.Lantern, submit, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Headline(state: BridgeUiState) {
    val detail = state.error?.let(::sentence).orEmpty()
    val (title, body) = when (state.stage) {
        Stage.Idle -> stringResource(R.string.idle_title) to stringResource(R.string.idle_body)
        Stage.Contacting -> stringResource(R.string.contacting_title) to stringResource(R.string.contacting_body)
        Stage.ServerDown -> stringResource(R.string.down_title) to stringResource(R.string.down_body, detail)
        Stage.WaitingConsole -> stringResource(R.string.waiting_title) to stringResource(R.string.waiting_body)
        Stage.ConsoleFound ->
            stringResource(R.string.found_title) to stringResource(R.string.found_body, state.server?.name.orEmpty())
        Stage.Joining -> stringResource(R.string.joining_title) to stringResource(R.string.joining_body)
        Stage.JoinFailed -> stringResource(R.string.failed_title) to stringResource(R.string.failed_body, detail)
        Stage.Transferred -> stringResource(R.string.transferred_title) to stringResource(R.string.transferred_body)
    }
    AnimatedContent(
        title to body,
        transitionSpec = { (fadeIn() + slideInVertically { it / 6 }) togetherWith fadeOut() },
        label = "stato",
    ) { (shownTitle, shownBody) ->
        Column(
            Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(shownTitle, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium, color = Night.text)
            Text(shownBody, style = MaterialTheme.typography.bodyLarge, color = Night.textSoft)
        }
    }
}

/** I messaggi del core sono frammenti: qui diventano frasi compiute. */
private fun sentence(text: String): String {
    val start = text.replaceFirstChar(Char::uppercase)
    return if (start.last() in ".?!") start else "$start."
}

@Composable
private fun ServerPanel(address: String, server: ServerInfo?) {
    Panel(Modifier.animateContentSize()) {
        Text(
            server?.name ?: address,
            style = MaterialTheme.typography.titleMedium,
            color = Night.text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (server != null) {
            Text(address, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace, color = Night.textSoft)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    stringResource(R.string.server_players, server.players, server.maxPlayers),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Night.grass,
                )
                Text(
                    stringResource(R.string.server_version, server.version),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Night.textSoft,
                )
            }
            if (!server.secure) {
                Text(
                    stringResource(R.string.server_insecure),
                    Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Night.lantern,
                )
            }
        }
    }
}

@Composable
private fun Notice(notice: NetworkNotice, onOpenSettings: () -> Unit) {
    val text = when (notice) {
        NetworkNotice.NoWifi -> R.string.network_none
        NetworkNotice.Vpn -> R.string.network_vpn
        NetworkNotice.PermissionDenied -> R.string.permission_denied
    }
    Panel(color = Night.onLantern) {
        Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = Night.lanternLight)
        if (notice == NetworkNotice.PermissionDenied) {
            QuietButton(stringResource(R.string.open_settings), onOpenSettings)
        }
    }
}

@Composable
private fun Recent(servers: List<SavedServer>, actions: BridgeActions) {
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.recent_title),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.labelMedium,
            color = Night.textSoft,
        )
        servers.forEach { server -> RecentRow(server, actions) }
    }
}

@Composable
private fun RecentRow(server: SavedServer, actions: BridgeActions) {
    Row(
        Modifier.fillMaxWidth().background(Night.panel, BlockShape()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier
                .weight(1f)
                .clickable(
                    onClickLabel = stringResource(R.string.recent_start, server.name),
                    role = Role.Button,
                ) { actions.onStartSaved(server) }
                .padding(start = 16.dp, top = 12.dp, bottom = 12.dp),
        ) {
            Text(
                server.name,
                style = MaterialTheme.typography.titleMedium,
                color = Night.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                server.address,
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
                color = Night.textSoft,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val remove = stringResource(R.string.recent_remove, server.name)
        Box(
            Modifier.size(56.dp)
                .clickable(role = Role.Button) { actions.onForget(server) }
                .semantics { contentDescription = remove },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(14.dp)) {
                val dot = size.width / 7
                for (step in 0 until 7) {
                    drawRect(Night.textSoft, Offset(step * dot, step * dot), Size(dot, dot))
                    drawRect(Night.textSoft, Offset((6 - step) * dot, step * dot), Size(dot, dot))
                }
            }
        }
    }
}

@Composable
private fun Log(lines: List<String>, onShare: (String) -> Unit) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var open by rememberSaveable { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(2_000)
            copied = false
        }
    }
    val text = lines.joinToString("\n")
    Column(Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.log_title),
                Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                color = Night.text,
            )
            // Il testo si allinea al bordo, l'area di tocco sporge.
            Row(Modifier.offset(x = 10.dp)) {
                QuietButton(stringResource(if (open) R.string.log_hide else R.string.log_show), { open = !open })
                QuietButton(
                    stringResource(if (copied) R.string.log_copied else R.string.log_copy),
                    {
                        scope.launch {
                            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("BedrockBridge", text)))
                            copied = true
                        }
                    },
                )
                QuietButton(stringResource(R.string.log_share), { onShare(text) })
            }
        }
        Text(
            stringResource(R.string.log_privacy),
            style = MaterialTheme.typography.bodyMedium,
            color = Night.textSoft,
        )
        if (open) {
            Panel(Modifier.padding(top = 8.dp), color = Night.slot) {
                SelectionContainer {
                    Text(
                        lines.takeLast(VISIBLE_LOG_LINES).joinToString("\n"),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = Night.textSoft,
                    )
                }
            }
        }
    }
}
