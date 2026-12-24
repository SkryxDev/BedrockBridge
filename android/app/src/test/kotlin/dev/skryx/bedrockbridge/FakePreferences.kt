package dev.skryx.bedrockbridge

import android.content.SharedPreferences

/** Preferences kept in memory. Handing [saved] to another one is like closing and reopening the app. */
class FakePreferences(val saved: MutableMap<String, Any?> = mutableMapOf()) : SharedPreferences {
    override fun getAll() = saved
    override fun getString(key: String, default: String?) = saved[key] as String? ?: default
    override fun getBoolean(key: String, default: Boolean) = saved[key] as Boolean? ?: default
    override fun contains(key: String) = key in saved
    override fun getStringSet(key: String, default: Set<String>?) = error("not used")
    override fun getInt(key: String, default: Int) = error("not used")
    override fun getLong(key: String, default: Long) = error("not used")
    override fun getFloat(key: String, default: Float) = error("not used")
    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) = Unit

    override fun edit() = object : SharedPreferences.Editor {
        private fun put(key: String, value: Any?) = apply { saved[key] = value }
        override fun putString(key: String, value: String?) = put(key, value)
        override fun putBoolean(key: String, value: Boolean) = put(key, value)
        override fun putStringSet(key: String, value: Set<String>?) = put(key, value)
        override fun putInt(key: String, value: Int) = put(key, value)
        override fun putLong(key: String, value: Long) = put(key, value)
        override fun putFloat(key: String, value: Float) = put(key, value)
        override fun remove(key: String) = apply { saved -= key }
        override fun clear() = apply { saved.clear() }
        override fun commit() = true
        override fun apply() = Unit
    }
}
