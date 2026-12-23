package dev.skryx.bedrockbridge

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class Page { List, Edit, Settings, Guide, Log, Credits, Licence, Libraries }

enum class NetworkNotice { NoWifi, Vpn, PermissionDenied }

/** Tutto ciò che la schermata deve ricordare anche quando il telefono ruota. */
class AppModel(application: Application) : AndroidViewModel(application) {
    private val preferences = AppSettings.preferences(application)
    val settings = AppSettings(preferences)
    val list = ServerList(preferences)
    val photos = Photos(application)

    /** Le pagine aperte, l'ultima è quella che si vede. */
    val pages = mutableStateListOf(Page.List)

    /** Lo stato di ogni server della lista, per indirizzo. */
    val checks = mutableStateMapOf<String, ServerCheck>()

    var draft by mutableStateOf<Draft?>(null)
        private set

    /** Il pannello di play si può chiudere anche mentre il ponte resta attivo. */
    var panelOpen by mutableStateOf(false)
    var notice by mutableStateOf<NetworkNotice?>(null)

    /** Il server su cui si è premuto play, anche se il permesso non è ancora arrivato. */
    var chosen by mutableStateOf<SavedServer?>(null)

    init {
        viewModelScope.launch { photos.keepOnly(list.servers.mapNotNullTo(mutableSetOf(), SavedServer::photo)) }
    }

    fun open(page: Page) {
        if (pages.last() != page) pages += page
    }

    fun back() {
        if (pages.size > 1) pages.removeAt(pages.lastIndex)
    }

    /** Apre la pagina per aggiungere un server, o per modificarne uno. */
    fun edit(server: SavedServer?) {
        draft = Draft(server, list.servers.filterNot { it.address == server?.address })
        open(Page.Edit)
    }

    fun saveDraft(alreadyThere: String): Boolean {
        val draft = draft ?: return false
        val server = draft.finish(alreadyThere) ?: return false
        val original = draft.original
        if (original == null) list.add(server) else list.replace(original.address, server)
        if (original != null && original.address != server.address) checks.remove(original.address)
        draft.check?.takeIf { it != ServerCheck.Running }?.let { checks[server.address] = it }
        back()
        return true
    }

    fun remove(server: SavedServer) {
        list.remove(server.address)
        checks.remove(server.address)
    }

    suspend fun importPhoto(source: Uri): String? = photos.import(source)

    /** Finché la lista è sullo schermo tiene aggiornato lo stato dei server. */
    suspend fun watch(addresses: List<String>) {
        while (true) {
            coroutineScope {
                for (address in addresses) launch {
                    val answer = askServer(address)
                    checks[address] = answer
                    if (answer is ServerCheck.Online) list.heard(address, answer.info.name)
                }
            }
            delay(REFRESH_MS)
        }
    }

    private companion object {
        const val REFRESH_MS = 20_000L
    }
}
