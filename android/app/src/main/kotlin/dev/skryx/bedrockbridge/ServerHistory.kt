package dev.skryx.bedrockbridge

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject

data class SavedServer(val address: String, val name: String)

/** Gli ultimi server che hanno risposto, dal più recente. */
class ServerHistory(private val preferences: SharedPreferences) {
    var servers by mutableStateOf(read())
        private set

    fun remember(server: SavedServer) {
        save((listOf(server) + servers.filterNot { it.address == server.address }).take(MAX))
    }

    fun forget(server: SavedServer) = save(servers - server)

    private fun save(updated: List<SavedServer>) {
        if (updated == servers) return
        servers = updated
        val json = JSONArray(updated.map { JSONObject().put("address", it.address).put("name", it.name) })
        preferences.edit { putString(KEY, json.toString()) }
    }

    private fun read(): List<SavedServer> = runCatching {
        val json = JSONArray(preferences.getString(KEY, null) ?: "[]")
        List(json.length()) { index ->
            json.getJSONObject(index).run { SavedServer(getString("address"), getString("name")) }
        }
    }.getOrDefault(emptyList())

    private companion object {
        const val KEY = "servers"
        const val MAX = 5
    }
}
