package dev.heyner.tvhome.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Archivo dañado → se empieza de cero (valores de fábrica). Sin esto la lectura lanza
 * CorruptionException y la app, con el servicio de Home, se cerraría en cada arranque.
 */
internal val resetOnCorruption = ReplaceFileCorruptionHandler<Preferences> { emptyPreferences() }

/** DataStore propio ("settings"), separado de "apps" para no tocar el orden de la fila. */
private val Context.settingsStore by preferencesDataStore(name = "settings", corruptionHandler = resetOnCorruption)

/** Ajustes de HeynerTV guardados con DataStore Preferences. Lectura tolerante vía [HomeSettings.fromMap]. */
class SettingsStore(private val store: DataStore<Preferences>) {
    constructor(context: Context) : this(context.applicationContext.settingsStore)

    val settings: Flow<HomeSettings> = store.data.map { HomeSettings.fromMap(it.toStringMap()) }

    /** Cambio atómico: [transform] recibe lo guardado y devuelve lo nuevo. */
    suspend fun update(transform: (HomeSettings) -> HomeSettings) {
        store.edit { p ->
            val current = HomeSettings.fromMap(p.toStringMap())
            val next = transform(current)
            if (next != current) p.write(next)
        }
    }

    /** Vuelve todo a los valores de fábrica. */
    suspend fun reset() {
        store.edit { it.clear() }
    }

    private fun Preferences.toStringMap(): Map<String, String> =
        asMap().mapNotNull { (k, v) -> (v as? String)?.let { k.name to it } }.toMap()

    private fun MutablePreferences.write(s: HomeSettings) {
        s.toMap().forEach { (k, v) -> this[stringPreferencesKey(k)] = v }
    }
}
