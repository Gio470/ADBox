package dev.adbox.fina.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import dev.adbox.toolkit.ADBoxApplication
import kotlin.reflect.KProperty

/** The application, for code without a context at hand. */
lateinit var app: ADBoxApplication

/** Where FinaSU keeps its settings. The keys are FinaSU's too. */
internal val storedSettings by lazy { app.getSharedPreferences("settings", Context.MODE_PRIVATE) }

/** A stored setting. Whatever reads it while drawing a page follows its changes. */
class Setting<T>(initial: T, private val store: SharedPreferences.Editor.(T) -> Unit) {
    private var current by mutableStateOf(initial)

    operator fun getValue(owner: Any?, property: KProperty<*>): T = current
    operator fun setValue(owner: Any?, property: KProperty<*>, value: T) {
        current = value
        storedSettings.edit { store(value) }
    }
}

internal fun switch(key: String, default: Boolean) = Setting(storedSettings.getBoolean(key, default)) { putBoolean(key, it) }
internal fun number(key: String, default: Int) = Setting(storedSettings.getInt(key, default)) { putInt(key, it) }
internal fun amount(key: String, default: Float) = Setting(storedSettings.getFloat(key, default)) { putFloat(key, it) }

/** One of [options], stored by its name. */
internal fun <T : Enum<T>> choice(key: String, options: List<T>, default: T, nameOf: (T) -> String = { it.name }): Setting<T> {
    val saved = storedSettings.getString(key, null)
    return Setting(options.firstOrNull { nameOf(it).equals(saved, ignoreCase = true) } ?: default) { putString(key, nameOf(it)) }
}
