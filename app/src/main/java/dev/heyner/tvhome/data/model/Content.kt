package dev.heyner.tvhome.data.model

/**
 * Un ítem de contenido publicado por una app en TvProvider.
 * [aspect] es ancho/alto del póster (p. ej. 0.667 para 2:3); null si la app no lo declara.
 */
data class ContentItem(
    val id: String,
    val packageName: String,
    val title: String,
    val posterUri: String?,
    val intentUri: String,
    val aspect: Float?,
    /** Fracción vista (0..1]; solo en "Continuar viendo" y si la app publica posición y duración. */
    val progress: Float? = null,
    /** Última vez que se vio, para ordenar entre apps; solo en "Continuar viendo". */
    val lastEngagementMillis: Long = 0,
)

data class ContentSection(val title: String, val items: List<ContentItem>)

data class AppContent(val packageName: String, val sections: List<ContentSection>)

/** Resultado de leer TvProvider. */
sealed interface TvContentResult {
    data class Ok(val byPackage: Map<String, AppContent>) : TvContentResult
    data object PermissionMissing : TvContentResult

    /** TvProvider falló (excepción o no respondió). La tira muestra un mensaje. */
    data class Error(val reason: String) : TvContentResult
}

/** Filas crudas de las 3 tablas. Una tabla null = el provider devolvió cursor nulo. */
data class TvRows(
    val channels: List<ChannelRow>?,
    val preview: List<PreviewRow>?,
    val watchNext: List<WatchNextRow>?,
)

/** Fila cruda de `content://android.media.tv/channel`. */
data class ChannelRow(val id: Long, val packageName: String?, val displayName: String?)

/** Fila cruda de `content://android.media.tv/preview_program`. */
data class PreviewRow(
    val id: Long,
    val packageName: String?,
    val channelId: Long,
    val title: String?,
    val browsable: Boolean,
    val posterUri: String?,
    val aspectCode: Int?,
    val intentUri: String?,
)

/** Fila cruda de `content://android.media.tv/watch_next_program`. */
data class WatchNextRow(
    val id: Long,
    val packageName: String?,
    val title: String?,
    val lastEngagementMillis: Long,
    val posterUri: String?,
    val aspectCode: Int?,
    val intentUri: String?,
    val positionMillis: Long? = null,
    val durationMillis: Long? = null,
)
