package dev.skryx.bedrockbridge

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject
import uniffi.bridge_ffi.Scenery
import uniffi.bridge_ffi.chooseScenery

/** A server in the list. The address, always with its port, identifies it. */
data class SavedServer(
    val address: String,
    /** What the server calls itself; empty if it has never answered. */
    val name: String,
    val scenery: Scenery,
    /** The name chosen by the user, if there is one. */
    val nickname: String = "",
    /** A photo instead of the landscape: the name of its file in [Photos]. */
    val photo: String? = null,
) {
    /** The port is only shown when it is not the standard one. */
    val shownAddress get() = address.removeSuffix(":19132")
    val title get() = nickname.ifEmpty { name.ifEmpty { shownAddress } }
}

/** The servers saved on the phone, in the order they are shown. */
class ServerList(private val preferences: SharedPreferences) {
    var servers by mutableStateOf(read())
        private set

    fun find(address: String) = servers.firstOrNull { it.address == address }

    fun add(server: SavedServer) = save(listOf(server) + servers.filterNot { it.address == server.address })

    fun replace(address: String, server: SavedServer) =
        save(servers.map { if (it.address == address) server else it })

    fun remove(address: String) = save(servers.filterNot { it.address == address })

    /** Keeps up to date the name the server gives itself. */
    fun heard(address: String, name: String) {
        if (name.isNotEmpty()) save(servers.map { if (it.address == address) it.copy(name = name) else it })
    }

    private fun save(updated: List<SavedServer>) {
        if (updated == servers) return
        servers = updated
        val json = JSONArray(updated.map(::toJson))
        preferences.edit { putString(KEY, json.toString()) }
    }

    private fun toJson(server: SavedServer) = JSONObject()
        .put("address", server.address)
        .put("name", server.name)
        .put("scenery", server.scenery.name)
        .put("nickname", server.nickname)
        .putOpt("photo", server.photo)

    private fun read(): List<SavedServer> = runCatching {
        val json = JSONArray(preferences.getString(KEY, null) ?: "[]")
        val read = mutableListOf<SavedServer>()
        for (index in 0 until json.length()) {
            val item = json.getJSONObject(index)
            val address = item.getString("address")
            val name = item.getString("name")
            read += SavedServer(
                address = address,
                name = name,
                // Versions before 0.2.0 had no landscapes.
                scenery = Scenery.entries.firstOrNull { it.name == item.optString("scenery") }
                    ?: chooseScenery(name, address, read.map(SavedServer::scenery)),
                nickname = item.optString("nickname"),
                photo = item.optString("photo").ifEmpty { null },
            )
        }
        read
    }.getOrDefault(emptyList())

    private companion object {
        const val KEY = "servers"
    }
}
