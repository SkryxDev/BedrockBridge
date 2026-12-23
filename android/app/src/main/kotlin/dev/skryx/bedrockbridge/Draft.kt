package dev.skryx.bedrockbridge

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import uniffi.bridge_ffi.BridgeException
import uniffi.bridge_ffi.Scenery
import uniffi.bridge_ffi.chooseScenery
import uniffi.bridge_ffi.joinAddress
import uniffi.bridge_ffi.splitAddress

/** Un server mentre lo si aggiunge o lo si modifica. */
class Draft(val original: SavedServer?, private val others: List<SavedServer>) {
    private val parts = original?.let { splitAddress(it.address) }
    val host = TextFieldState(parts?.host.orEmpty())
    val port = TextFieldState(parts?.port.orEmpty())
    val nickname = TextFieldState(original?.nickname.orEmpty())

    private val taken = others.map(SavedServer::scenery)
    var scenery by mutableStateOf(original?.scenery ?: chooseScenery("", "", taken))
        private set
    var photo by mutableStateOf(original?.photo)
        private set
    private var sceneryChosen = original != null

    /** Il risultato del controllo sull'indirizzo scritto adesso; null se non è ancora un indirizzo. */
    var check by mutableStateOf<ServerCheck?>(null)
        private set

    /** Perché l'indirizzo non va bene, e il testo a cui si riferisce: vale finché non cambia. */
    private var rejected by mutableStateOf<Pair<String, String>?>(null)
    val error get() = rejected?.takeIf { it.first == typed }?.second

    private val typed get() = "${host.text}|${port.text}"

    val name: String
        get() = (check as? ServerCheck.Online)?.info?.name
            ?: original?.name?.takeIf { address() == original.address }.orEmpty()

    fun choose(scenery: Scenery) {
        sceneryChosen = true
        this.scenery = scenery
        photo = null
    }

    fun choose(photo: String) {
        this.photo = photo
    }

    /** Segue ciò che si scrive e chiede subito al server come si chiama. */
    suspend fun follow() = coroutineScope {
        launch {
            var before = host.text.length
            snapshotFlow { host.text.toString() }.collect { text ->
                // Più lettere insieme vogliono dire che l'indirizzo è stato incollato.
                if (text.length - before > 1) splitHost()
                before = host.text.length
            }
        }
        snapshotFlow { typed }.collectLatest {
            check = null
            val address = address() ?: return@collectLatest
            delay(TYPING_PAUSE_MS)
            if ('.' !in address) return@collectLatest
            check = ServerCheck.Running
            val answer = askServer(address)
            check = answer
            if (answer is ServerCheck.Online && !sceneryChosen) {
                scenery = chooseScenery(answer.info.name, address, taken)
            }
        }
    }

    /** «casa.it:19140» scritto tutto nel primo campo va diviso nei due. */
    fun splitHost() {
        val text = host.text.toString().trim()
        val whole = text.substringAfter(':', "").toUShortOrNull()?.let { address(text, "") } ?: return
        val split = splitAddress(whole)
        host.setTextAndPlaceCursorAtEnd(split.host)
        port.setTextAndPlaceCursorAtEnd(split.port)
    }

    /** Il server da salvare, oppure null se l'indirizzo non va bene: allora [error] dice perché. */
    fun finish(alreadyThere: String): SavedServer? {
        splitHost()
        val address = try {
            joinAddress(host.text.toString(), port.text.toString())
        } catch (error: BridgeException) {
            rejected = typed to error.message.orEmpty()
            return null
        }
        if (others.any { it.address == address }) {
            rejected = typed to alreadyThere
            return null
        }
        return SavedServer(
            address = address,
            name = name,
            scenery = if (sceneryChosen) scenery else chooseScenery(name, address, taken),
            nickname = nickname.text.trim().toString(),
            photo = photo,
        )
    }

    private fun address(host: String = this.host.text.toString(), port: String = this.port.text.toString()) =
        try {
            joinAddress(host, port)
        } catch (_: BridgeException) {
            null
        }

    private companion object {
        const val TYPING_PAUSE_MS = 600L
    }
}
