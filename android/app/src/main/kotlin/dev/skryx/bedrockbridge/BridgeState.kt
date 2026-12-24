package dev.skryx.bedrockbridge

import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import uniffi.bridge_ffi.BridgeEvent
import uniffi.bridge_ffi.ServerInfo

/** How far the console's journey has got. */
enum class Stage { Idle, StartFailed, Contacting, ServerDown, WaitingConsole, ConsoleFound, Joining, JoinFailed, Transferred }

data class BridgeUiState(
    val running: Boolean = false,
    val address: String = "",
    val server: ServerInfo? = null,
    val console: String? = null,
    val joining: Boolean = false,
    val transferred: Boolean = false,
    val error: String? = null,
) {
    val stage: Stage
        get() = when {
            !running -> if (error == null) Stage.Idle else Stage.StartFailed
            joining -> Stage.Joining
            server == null -> if (error == null) Stage.Contacting else Stage.ServerDown
            error != null -> Stage.JoinFailed
            transferred -> Stage.Transferred
            console != null -> Stage.ConsoleFound
            else -> Stage.WaitingConsole
        }
}

/** State shared between the service, which updates it, and the screen, which shows it. */
object BridgeState {
    private const val MAX_LOG_LINES = 600
    private val clock = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")

    private val _ui = MutableStateFlow(BridgeUiState())
    val ui: StateFlow<BridgeUiState> = _ui.asStateFlow()

    private val _log = MutableStateFlow<List<String>>(emptyList())
    val log: StateFlow<List<String>> = _log.asStateFlow()

    /** Play pressed: the screen answers at once, the service arrives a moment later. */
    fun opening(address: String) {
        _ui.value = BridgeUiState(running = true, address = address)
    }

    fun started(address: String, header: List<String>) {
        _log.value = emptyList()
        header.forEach(::log)
        _ui.value = BridgeUiState(running = true, address = address)
    }

    /** On another network everything starts over. */
    fun reopened() {
        log("The network changed, starting again")
        _ui.update { BridgeUiState(running = true, address = it.address) }
    }

    fun stopped() {
        // If starting failed the service stops by itself: the error must stay visible.
        if (!_ui.value.running) return
        log("Stopped")
        _ui.value = BridgeUiState()
    }

    /** The user has read why it could not start. */
    fun dismissed() = _ui.update { if (it.running) it else BridgeUiState() }

    fun failed(message: String) {
        log("Error: $message")
        _ui.value = BridgeUiState(error = message)
    }

    fun log(line: String) {
        // The periodic checks repeat the same lines: one is enough.
        if (_log.value.lastOrNull()?.endsWith("  $line") == true) return
        val stamped = "${LocalTime.now().format(clock)}  $line"
        _log.update { (it + stamped).takeLast(MAX_LOG_LINES) }
    }

    fun on(event: BridgeEvent) {
        when (event) {
            is BridgeEvent.ServerOnline -> {
                val info = event.info
                log("${event.server}: “${info.name}” ${info.version}, ${info.players}/${info.maxPlayers}, HTTPS ${if (info.secure) "yes" else "no"}")
                _ui.update { it.copy(server = info, error = null) }
            }
            is BridgeEvent.ServerOffline -> {
                log("${event.server}: ${event.message}")
                _ui.update { it.copy(server = null, error = event.message) }
            }
            is BridgeEvent.ConsoleFound -> {
                log("Console found: ${event.address}")
                _ui.update { it.copy(console = event.address) }
            }
            is BridgeEvent.Joining -> {
                log("${event.console} is joining")
                _ui.update { it.copy(console = event.console, joining = true, transferred = false, error = null) }
            }
            is BridgeEvent.Transferred -> {
                log("${event.console} transferred to ${event.server}")
                _ui.update { it.copy(joining = false, transferred = true) }
            }
            is BridgeEvent.JoinFailed -> {
                log("${event.console} did not get in: ${event.message}")
                _ui.update { it.copy(joining = false, error = event.message) }
            }
            is BridgeEvent.LocalNetworkBlocked -> log("The system is blocking the local network")
        }
    }
}
