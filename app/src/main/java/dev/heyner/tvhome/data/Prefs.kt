package dev.heyner.tvhome.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.appsStore by preferencesDataStore(name = "apps", corruptionHandler = resetOnCorruption)

/** Orden y apps ocultas de la fila, guardados con DataStore Preferences. */
class Prefs(context: Context) {
    private val store = context.applicationContext.appsStore

    /** null = nunca se guardó (primera ejecución). */
    val apps: Flow<AppPrefs?> = store.data.map { p ->
        val order = p[ORDER] ?: return@map null
        AppPrefs(order = order.split(SEP).filter { it.isNotEmpty() }, hidden = p[HIDDEN].orEmpty())
    }

    /** Cambio atómico: [transform] recibe lo guardado (o null) y devuelve lo nuevo. */
    suspend fun update(transform: (AppPrefs?) -> AppPrefs) {
        store.edit { p ->
            val current = p[ORDER]?.let { o ->
                AppPrefs(order = o.split(SEP).filter { it.isNotEmpty() }, hidden = p[HIDDEN].orEmpty())
            }
            val next = transform(current)
            if (next != current) {
                p[ORDER] = next.order.joinToString(SEP)
                p[HIDDEN] = next.hidden
            }
        }
    }

    private companion object {
        val ORDER = stringPreferencesKey("order")
        val HIDDEN = stringSetPreferencesKey("hidden")
        const val SEP = ","
    }
}
