package dev.skryx.bedrockbridge.ui

import android.content.ClipData
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.skryx.bedrockbridge.BridgeUiState
import dev.skryx.bedrockbridge.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class NetworkNotice { NoWifi, Vpn, PermissionDenied }

private const val VISIBLE_LOG_LINES = 80

@Composable
fun BridgeScreen(
    state: BridgeUiState,
    log: List<String>,
    address: String,
    addressError: String?,
    notice: NetworkNotice?,
    onAddressChange: (String) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onShareLog: (String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(
            Modifier.verticalScroll(rememberScrollState()).safeDrawingPadding().imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Text(
                    stringResource(R.string.app_name),
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                ServerForm(state.running, address, addressError, onAddressChange, onStart, onStop)
                notice?.let { NetworkCard(it, onOpenSettings) }
                if (state.running || state.error != null) Progress(state)
                if (state.server?.secure == false && !state.transferred) {
                    Note(stringResource(R.string.insecure_body), stringResource(R.string.insecure_title))
                }
                Log(log, onShareLog)
            }
        }
    }
}

@Composable
private fun ServerForm(
    running: Boolean,
    address: String,
    error: String?,
    onAddressChange: (String) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
) {
    val focus = LocalFocusManager.current
    val submit = { focus.clearFocus(); onStart() }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = address,
            onValueChange = onAddressChange,
            modifier = Modifier.fillMaxWidth(),
            enabled = !running,
            label = { Text(stringResource(R.string.address_label)) },
            placeholder = { Text(stringResource(R.string.address_hint)) },
            supportingText = { Text(error ?: stringResource(R.string.address_support)) },
            isError = error != null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Go,
            ),
            keyboardActions = KeyboardActions(onGo = { submit() }),
        )
        val size = Modifier.fillMaxWidth().heightIn(min = 52.dp)
        if (running) {
            OutlinedButton(onStop, size, shape = MaterialTheme.shapes.medium) {
                Text(stringResource(R.string.stop))
            }
        } else {
            Button(submit, size, shape = MaterialTheme.shapes.medium) {
                Text(stringResource(R.string.start))
            }
        }
    }
}

@Composable
private fun NetworkCard(notice: NetworkNotice, onOpenSettings: () -> Unit) {
    val text = when (notice) {
        NetworkNotice.NoWifi -> R.string.network_none
        NetworkNotice.Vpn -> R.string.network_vpn
        NetworkNotice.PermissionDenied -> R.string.permission_denied
    }
    Note(stringResource(text)) {
        if (notice == NetworkNotice.PermissionDenied) {
            TextButton(onOpenSettings) { Text(stringResource(R.string.open_settings)) }
        }
    }
}

@Composable
private fun Note(body: String, title: String? = null, action: @Composable () -> Unit = {}) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            title?.let { Text(it, style = MaterialTheme.typography.titleSmall) }
            Text(body, style = MaterialTheme.typography.bodyMedium)
            action()
        }
    }
}

private enum class StepState { Waiting, Active, Done }

private data class Step(val state: StepState, val title: String, val detail: String? = null)

/** Il percorso della console, dal telefono al server: ogni blocco posato è un passo riuscito. */
@Composable
private fun Progress(state: BridgeUiState) {
    val server = state.server
    val found = state.console != null
    val steps = listOf(
        if (server == null) {
            Step(StepState.Active, stringResource(R.string.step_server_wait))
        } else {
            Step(
                StepState.Done,
                stringResource(R.string.step_server),
                stringResource(
                    R.string.step_server_detail, server.name, server.version, server.players, server.maxPlayers,
                ),
            )
        },
        when {
            found -> Step(StepState.Done, stringResource(R.string.step_console), state.console)
            server == null -> Step(StepState.Waiting, stringResource(R.string.step_console_wait))
            else -> Step(
                StepState.Active,
                stringResource(R.string.step_console_wait),
                stringResource(R.string.step_console_hint),
            )
        },
        when {
            state.transferred -> Step(StepState.Done, stringResource(R.string.step_join))
            state.joining -> Step(StepState.Active, stringResource(R.string.step_joining))
            found -> Step(StepState.Active, stringResource(R.string.step_join_wait))
            else -> Step(StepState.Waiting, stringResource(R.string.step_join))
        },
        if (state.transferred) {
            Step(StepState.Done, stringResource(R.string.step_transfer), stringResource(R.string.step_transfer_hint))
        } else {
            Step(StepState.Waiting, stringResource(R.string.step_transfer))
        },
    )
    Surface(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
            state.error?.let {
                Text(
                    it.replaceFirstChar(Char::uppercase),
                    Modifier.padding(bottom = if (state.running) 16.dp else 0.dp),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (state.running) steps.forEachIndexed { index, step -> StepRow(step, index == steps.lastIndex) }
        }
    }
}

@Composable
private fun StepRow(step: Step, last: Boolean) {
    val colors = MaterialTheme.colorScheme
    val block = when (step.state) {
        StepState.Waiting -> colors.outlineVariant
        StepState.Active -> colors.secondary
        StepState.Done -> colors.tertiary
    }
    Row(Modifier.height(IntrinsicSize.Min)) {
        Column(Modifier.fillMaxHeight().width(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(5.dp))
            Box(Modifier.size(14.dp).background(block))
            if (!last) {
                val laid = if (step.state == StepState.Done) colors.tertiary else colors.outlineVariant
                Box(Modifier.weight(1f).width(4.dp).background(laid))
            }
        }
        Column(Modifier.padding(start = 14.dp, bottom = if (last) 0.dp else 18.dp)) {
            Text(
                step.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (step.state == StepState.Waiting) colors.onSurfaceVariant else colors.onSurface,
            )
            step.detail?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Log(lines: List<String>, onShare: (String) -> Unit) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(2_000)
            copied = false
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.log_title),
                Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            if (lines.isNotEmpty()) {
                val text = lines.joinToString("\n")
                TextButton({
                    scope.launch {
                        clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("BedrockBridge", text)))
                        copied = true
                    }
                }) { Text(stringResource(if (copied) R.string.log_copied else R.string.log_copy)) }
                TextButton({ onShare(text) }) { Text(stringResource(R.string.log_share)) }
            }
        }
        Text(
            stringResource(if (lines.isEmpty()) R.string.log_empty else R.string.log_privacy),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (lines.isNotEmpty()) {
            Surface(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                SelectionContainer {
                    Text(
                        lines.takeLast(VISIBLE_LOG_LINES).joinToString("\n"),
                        Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
        }
    }
}
