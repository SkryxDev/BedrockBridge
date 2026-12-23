package dev.skryx.bedrockbridge

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** Le scelte della pagina Impostazioni. */
class AppSettings(private val preferences: SharedPreferences) {
    /** Si ferma da sola un minuto dopo che la console è passata sul server. */
    var stopsByItself by switch("stopsByItself", default = false)
    var animations by switch("animations", default = true)
    var vibration by switch("vibration", default = true)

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
