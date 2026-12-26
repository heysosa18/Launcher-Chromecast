package dev.heyner.tvhome.data

import dev.heyner.tvhome.data.model.AppContent
import dev.heyner.tvhome.data.model.ChannelRow
import dev.heyner.tvhome.data.model.ContentItem
import dev.heyner.tvhome.data.model.ContentSection
import dev.heyner.tvhome.data.model.PreviewRow
import dev.heyner.tvhome.data.model.WatchNextRow

const val CONTINUE_WATCHING_TITLE = "Continuar viendo"
const val DEFAULT_CHANNEL_TITLE = "Recomendados"
const val MAX_ITEMS_PER_SECTION = 20

/**
 * Convierte `TvContractCompat.PreviewPrograms.ASPECT_RATIO_*` en ancho/alto.
 * Códigos: 0=16:9, 1=3:2, 2=4:3, 3=1:1, 4=2:3, 5=póster de cine (1:1.441).
 */
fun aspectFromCode(code: Int?): Float? = when (code) {
    0 -> 16f / 9f
    1 -> 3f / 2f
    2 -> 4f / 3f
    3 -> 1f
    4 -> 2f / 3f
    5 -> 1f / 1.441f
    else -> null
}

/**
 * Agrupa las filas de TvProvider por paquete. Función pura (sin Android).
 * Reglas: "Continuar viendo" primero (fecha descendente); luego una sección por nombre
 * de canal (canales con el mismo nombre se fusionan); deduplicación por intent_uri
 * (o título si no hay intent) dentro de cada paquete; filas sin título o sin intent se
 * descartan; máximo [MAX_ITEMS_PER_SECTION] por sección; secciones vacías no se devuelven.
 * `browsable` de los canales se ignora; en preview, `browsable=false` se descarta.
 */
fun buildAppContent(
    channels: List<ChannelRow>,
    previewRows: List<PreviewRow>,
    watchNextRows: List<WatchNextRow>,
): Map<String, AppContent> {
    val channelById = channels.associateBy { it.id }
    val packages = LinkedHashSet<String>()
    watchNextRows.mapNotNullTo(packages) { it.packageName }
    previewRows.mapNotNullTo(packages) { it.packageName }

    val result = LinkedHashMap<String, AppContent>()
    for (pkg in packages) {
        val seen = HashSet<String>()
        fun accept(item: ContentItem): Boolean =
            seen.add(if (item.intentUri.isNotBlank()) "i:" + item.intentUri else "t:" + item.title)

        val sections = ArrayList<ContentSection>()

        val watchNext = watchNextRows
            .filter { it.packageName == pkg }
            .sortedByDescending { it.lastEngagementMillis }
            .mapNotNull { r ->
                val title = r.title?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val intent = r.intentUri?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                ContentItem(
                    "wn:${r.id}", pkg, title, r.posterUri, intent, aspectFromCode(r.aspectCode),
                    progress = watchProgress(r.positionMillis, r.durationMillis),
                    lastEngagementMillis = r.lastEngagementMillis,
                )
            }
            .filter(::accept)
            .take(MAX_ITEMS_PER_SECTION)
        if (watchNext.isNotEmpty()) sections += ContentSection(CONTINUE_WATCHING_TITLE, watchNext)

        // Secciones por nombre de canal, en el orden en que aparecen los canales.
        val byName = LinkedHashMap<String, MutableList<ContentItem>>()
        val pkgChannels = channels.filter { it.packageName == pkg }
        for (ch in pkgChannels) byName.getOrPut(channelTitle(ch)) { ArrayList() }
        for (r in previewRows) {
            if (r.packageName != pkg || !r.browsable) continue
            val ch = channelById[r.channelId] ?: continue
            if (ch.packageName != pkg) continue
            val title = r.title?.takeIf { it.isNotBlank() } ?: continue
            val intent = r.intentUri?.takeIf { it.isNotBlank() } ?: continue
            val item = ContentItem("pp:${r.id}", pkg, title, r.posterUri, intent, aspectFromCode(r.aspectCode))
            val list = byName.getOrPut(channelTitle(ch)) { ArrayList() }
            if (list.size < MAX_ITEMS_PER_SECTION && accept(item)) list += item
        }
        for ((name, items) in byName) if (items.isNotEmpty()) sections += ContentSection(name, items)

        if (sections.isNotEmpty()) result[pkg] = AppContent(pkg, sections)
    }
    return result
}

private fun channelTitle(ch: ChannelRow): String =
    ch.displayName?.trim()?.takeIf { it.isNotEmpty() } ?: DEFAULT_CHANNEL_TITLE
