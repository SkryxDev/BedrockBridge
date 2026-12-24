package dev.skryx.bedrockbridge

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty
import uniffi.bridge_ffi.Console

/** The choices on the Settings page. */
class AppSettings(private val preferences: SharedPreferences) {
    private var chosenConsole by mutableStateOf(
        Console.entries.firstOrNull { it.name == preferences.getString("console", null) },
    )

    /** What the user plays on; null until they have said it. It only changes words and drawings. */
    var console: Console?
        get() = chosenConsole
        set(value) {
            chosenConsole = value
            preferences.edit { putString("console", value?.name) }
        }

    /** Stops by itself one minute after the console has moved to the server. */
    var stopsByItself by switch("stopsByItself", default = false)
    var animations by switch("animations", default = true)
    var vibration by switch("vibration", default = true)

    /** Asks GitHub for newer versions when the app opens. */
    var looksForUpdates by switch("looksForUpdates", default = true)

    /** The version the user has put off: it is not announced a second time. */
    var postponedUpdate: String?
        get() = preferences.getString("postponedUpdate", null)
        set(value) = preferences.edit { putString("postponedUpdate", value) }

    private fun switch(key: String, default: Boolean) = object : ReadWriteProperty<AppSettings, Boolean> {
        private var value by mutableStateOf(preferences.getBoolean(key, default))

        override fun getValue(thisRef: AppSettings, property: KProperty<*>) = value

        override fun setValue(thisRef: AppSettings, property: KProperty<*>, value: Boolean) {
            this.value = value
            preferences.edit { putBoolean(key, value) }
        }
    }

    companion object {
        fun preferences(context: Context): SharedPreferences =
            context.getSharedPreferences("bridge", Context.MODE_PRIVATE)
    }
}
