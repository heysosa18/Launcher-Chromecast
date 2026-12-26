package dev.heyner.tvhome.data

import dev.heyner.tvhome.data.model.ContentItem

/**
 * Qué se vio en este dispositivo. Funciones puras: se prueban en JVM.
 *
 * TvProvider no dice en qué dispositivo se vio un título: muchas apps publican el de toda la
 * cuenta. Se deduce: cuenta como visto aquí si su última fecha cae mientras su app estaba
 * abierta en este dispositivo.
 */
data class LocalWatch(
    /** Ratos en que cada app estuvo abierta, del más antiguo al más reciente. */
    val sessions: List<WatchSession> = emptyList(),
    /** Títulos ya reconocidos ([resumeKey]) → fecha con que se reconocieron. */
    val seen: Map<String, Long> = emptyMap(),
)

data class WatchSession(val packageName: String, val start: Long, val end: Long)

/** Margen tras salir: algunas apps anotan la fecha un momento después de cerrarse el video. */
const val SESSION_GRACE_MS = 30_000L
const val MAX_SESSIONS = 200
const val MAX_SEEN = 300

fun addSession(local: LocalWatch, s: WatchSession): LocalWatch =
    if (s.end <= s.start) local else local.copy(sessions = (local.sessions + s).takeLast(MAX_SESSIONS))

private fun inSession(local: LocalWatch, item: ContentItem): Boolean = local.sessions.any {
    it.packageName == item.packageName && item.lastEngagementMillis in it.start..it.end + SESSION_GRACE_MS
}

/** Un título reconocido sigue contando aunque después se continúe en otro dispositivo. */
fun watchedHere(local: LocalWatch, item: ContentItem): Boolean = resumeKey(item) in local.seen || inSession(local, item)

/**
 * Recuerda los títulos de [published] vistos aquí. Los quitados se olvidan: solo vuelven si se
 * ven otra vez aquí, no en otro dispositivo.
 */
fun confirmSeen(local: LocalWatch, published: List<ContentItem>, prefs: ResumePrefs): LocalWatch {
    val kept = local.seen.filter { (key, at) -> prefs.dismissed[key]?.let { at > it } ?: true }
    val fresh = published.filter { resumeKey(it) !in kept && !isDismissed(prefs, it) && inSession(local, it) }
    if (fresh.isEmpty() && kept.size == local.seen.size) return local
    val seen = kept + fresh.associate { resumeKey(it) to it.lastEngagementMillis }
    return local.copy(seen = seen.entries.sortedByDescending { it.value }.take(MAX_SEEN).associate { it.toPair() })
}

/** Formato guardado de una sesión: `inicio|fin|paquete`. */
fun encodeSessions(sessions: List<WatchSession>): Set<String> =
    sessions.map { "${it.start}|${it.end}|${it.packageName}" }.toSet()

/** Las entradas dañadas se ignoran. */
fun decodeSessions(raw: Set<String>): List<WatchSession> = raw.mapNotNull { line ->
    val parts = line.split('|')
    if (parts.size != 3 || parts[2].isEmpty()) return@mapNotNull null
    WatchSession(parts[2], parts[0].toLongOrNull() ?: return@mapNotNull null, parts[1].toLongOrNull() ?: return@mapNotNull null)
}.sortedBy { it.start }
