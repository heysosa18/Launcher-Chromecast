package dev.heyner.tvhome.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.appsStore by preferencesDataStore(name = "apps", corruptionHandler = resetOnCorruption)

/** Orden y apps ocultas de la fila, y lo quitado de "Seguir viendo", guardados con DataStore Preferences. */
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

    val resume: Flow<ResumePrefs> = store.data.map(::readResume)

    suspend fun updateResume(transform: (ResumePrefs) -> ResumePrefs) {
        store.edit { p ->
            val next = transform(readResume(p))
            p[RESUME_BLOCKED] = next.blocked
            p[RESUME_DISMISSED] = encodeDismissed(next.dismissed)
        }
    }

    private fun readResume(p: Preferences) =
        ResumePrefs(p[RESUME_BLOCKED].orEmpty(), decodeDismissed(p[RESUME_DISMISSED].orEmpty()))

    /** Lo visto en este dispositivo ([LocalWatch]). No entra en la copia de seguridad: es de esta TV. */
    val localWatch: Flow<LocalWatch> = store.data.map(::readLocalWatch)

    suspend fun updateLocalWatch(transform: (LocalWatch) -> LocalWatch) {
        store.edit { p ->
            val current = readLocalWatch(p)
            val next = transform(current)
            if (next == current) return@edit
            p[WATCH_SESSIONS] = encodeSessions(next.sessions)
            p[WATCH_SEEN] = encodeDismissed(next.seen)
        }
    }

    private fun readLocalWatch(p: Preferences) =
        LocalWatch(decodeSessions(p[WATCH_SESSIONS].orEmpty()), decodeDismissed(p[WATCH_SEEN].orEmpty()))

    private companion object {
        val ORDER = stringPreferencesKey("order")
        val HIDDEN = stringSetPreferencesKey("hidden")
        val RESUME_BLOCKED = stringSetPreferencesKey("resume_blocked")
        val RESUME_DISMISSED = stringSetPreferencesKey("resume_dismissed")
        val WATCH_SESSIONS = stringSetPreferencesKey("watch_sessions")
        val WATCH_SEEN = stringSetPreferencesKey("watch_seen")
        const val SEP = ","
    }
}
