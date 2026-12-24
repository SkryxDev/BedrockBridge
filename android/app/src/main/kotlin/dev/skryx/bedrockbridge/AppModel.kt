package dev.skryx.bedrockbridge

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.bridge_ffi.Update
import uniffi.bridge_ffi.findUpdate

enum class Page { List, Console, Edit, Settings, Guide, Log, Credits, License, Libraries }

enum class NetworkNotice { NoWifi, Vpn, PermissionDenied }

/** Everything the screen must remember even when the phone is rotated. */
class AppModel(application: Application) : AndroidViewModel(application) {
    private val preferences = AppSettings.preferences(application)
    val settings = AppSettings(preferences)
    val list = ServerList(preferences)
    val photos = Photos(application)

    /** The open pages, the last one is the one on screen. */
    val pages = mutableStateListOf(Page.List).apply { if (settings.console == null) add(Page.Console) }

    /** The status of every server in the list, by address. */
    val checks = mutableStateMapOf<String, ServerCheck>()

    var draft by mutableStateOf<Draft?>(null)
        private set

    /** The address in the link the app was opened with, while the page to add it is waiting. */
    var linked = ""

    /** The server held down, whose menu is open. */
    var held by mutableStateOf<SavedServer?>(null)

    /** The play panel can be closed even while the bridge stays up. */
    var panelOpen by mutableStateOf(false)
    var notice by mutableStateOf<NetworkNotice?>(null)

    /** The server play was pressed on, even if the permission has not been given yet. */
    var chosen by mutableStateOf<SavedServer?>(null)

    /** The newer version found on GitHub, if there is one. */
    var update by mutableStateOf<Update?>(null)
        private set
    var updateOpen by mutableStateOf(false)
    val shortcuts = Shortcuts(application, photos)
    val updater = AppUpdater(application, viewModelScope)
    private var nextLook = 0L

    init {
        viewModelScope.launch { updater.tidy() }
        viewModelScope.launch { snapshotFlow { list.servers }.collectLatest(shortcuts::follow) }
        viewModelScope.launch { photos.keepOnly(list.servers.mapNotNullTo(mutableSetOf(), SavedServer::photo)) }
    }

    fun open(page: Page) {
        if (pages.last() != page) pages += page
    }

    fun back() {
        if (pages.size > 1) pages.removeAt(pages.lastIndex)
    }

    /** Opens the page to edit a server or, without one, to add it. The address may come from a link. */
    fun edit(server: SavedServer?, address: String = "") {
        val draft = Draft(server, list.servers.filterNot { it.address == server?.address }, address)
        // If it is already in the list, say so right away.
        if (address.isNotEmpty()) draft.finish(getApplication<Application>().getString(R.string.add_already_there))
        this.draft = draft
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

    /** While the list is on screen, keeps the servers' status up to date. */
    suspend fun watch(addresses: Set<String>) {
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

    fun lookForUpdate() {
        val now = SystemClock.elapsedRealtime()
        if (!settings.looksForUpdates || now < nextLook) return
        nextLook = now + LOOK_AGAIN_MS
        viewModelScope.launch {
            val found = look() ?: return@launch
            if (found.version != settings.postponedUpdate) updateOpen = true
        }
    }

    private suspend fun look() =
        withContext(Dispatchers.IO) { findUpdate(BuildConfig.VERSION_NAME) }?.also { update = it }

    fun installUpdate() {
        viewModelScope.launch {
            // Allowing installations can close the app: when it comes back it has to look again.
            val found = update ?: look() ?: return@launch
            updateOpen = true
            found.apk?.let { updater.start(found.version, it) }
        }
    }

    fun postponeUpdate() {
        updater.cancel()
        settings.postponedUpdate = update?.version
        updateOpen = false
    }

    private companion object {
        const val REFRESH_MS = 20_000L
        const val LOOK_AGAIN_MS = 6 * 60 * 60_000L
    }
}
