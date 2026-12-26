package dev.heyner.tvhome.data

import dev.heyner.tvhome.data.model.ContentItem
import dev.heyner.tvhome.data.model.TvContentResult

/**
 * Lo que el usuario quitó de "Seguir viendo". Funciones puras: se prueban en JVM.
 *
 * Solo la app que publica un título puede borrarlo de TvProvider, así que HeynerTV lo oculta.
 */
data class ResumePrefs(
    /** Apps que no aparecen en la fila. */
    val blocked: Set<String> = emptySet(),
    /** Títulos quitados ([resumeKey]) → última vez que se habían visto al quitarlos. */
    val dismissed: Map<String, Long> = emptyMap(),
)

/** Identifica un título aunque la app reescriba sus filas (el id de TvProvider cambia; el intent no). */
fun resumeKey(item: ContentItem): String = item.packageName + "|" + item.intentUri

/** "Seguir viendo" de todas las apps, sin filtrar. */
fun continueWatching(result: TvContentResult?): List<ContentItem> =
    (result as? TvContentResult.Ok)?.byPackage?.values.orEmpty()
        .flatMap { app -> app.sections.filter { it.title == CONTINUE_WATCHING_TITLE }.flatMap { it.items } }

/** Un título quitado vuelve si se ve de nuevo después de quitarlo. */
fun isDismissed(prefs: ResumePrefs, item: ContentItem): Boolean =
    prefs.dismissed[resumeKey(item)]?.let { item.lastEngagementMillis <= it } ?: false

/** Quita [item]. Olvida los títulos que ya no están en [published], para que la lista no crezca. */
fun dismiss(prefs: ResumePrefs, item: ContentItem, published: List<ContentItem>): ResumePrefs {
    val alive = published.mapTo(HashSet(), ::resumeKey)
    return prefs.copy(dismissed = prefs.dismissed.filterKeys { it in alive } + (resumeKey(item) to item.lastEngagementMillis))
}

fun setBlocked(prefs: ResumePrefs, pkg: String, blocked: Boolean): ResumePrefs =
    prefs.copy(blocked = if (blocked) prefs.blocked + pkg else prefs.blocked - pkg)

/** Formato guardado de un título quitado: `milisegundos|clave`. */
fun encodeDismissed(dismissed: Map<String, Long>): Set<String> = dismissed.map { (k, at) -> "$at|$k" }.toSet()

/** Las entradas dañadas se ignoran. */
fun decodeDismissed(raw: Set<String>): Map<String, Long> = raw.mapNotNull { line ->
    val at = line.substringBefore('|').toLongOrNull() ?: return@mapNotNull null
    line.substringAfter('|', "").takeIf { it.isNotEmpty() }?.let { it to at }
}.toMap()
