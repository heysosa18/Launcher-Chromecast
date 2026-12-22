package dev.heyner.tvhome.data

import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import dev.heyner.tvhome.data.model.ChannelRow
import dev.heyner.tvhome.data.model.PreviewRow
import dev.heyner.tvhome.data.model.TvContentResult
import dev.heyner.tvhome.data.model.TvRows
import dev.heyner.tvhome.data.model.WatchNextRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val READ_TV_LISTINGS = "android.permission.READ_TV_LISTINGS"

/**
 * Lee TvProvider (canales, preview programs, watch next) y mantiene una caché en memoria.
 * Las consultas van sin `selection`: el sistema ya filtra por llamante y se agrupa en memoria.
 */
class TvContentRepository(context: Context, private val scope: CoroutineScope) {
    private val appContext = context.applicationContext
    private val resolver: ContentResolver = appContext.contentResolver

    private val _content = MutableStateFlow<TvContentResult?>(null)

    /** null mientras no se ha cargado nada. */
    val content: StateFlow<TvContentResult?> = _content.asStateFlow()

    private var refreshJob: Job? = null
    private var permissionJob: Job? = null
    private var visible = true
    private var observerRegistered = false
    private val gate = RefreshGate()

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            if (gate.onChange()) scheduleRefresh()
        }
    }

    fun hasPermission(): Boolean =
        appContext.checkSelfPermission(READ_TV_LISTINGS) == PackageManager.PERMISSION_GRANTED

    /** Carga ya y registra el observador (si hay permiso). */
    suspend fun load(): TvContentResult {
        val result = withContext(Dispatchers.IO) { readTvContent(hasPermission(), ::readRows) }
        _content.value = mergeTvResult(_content.value, result)
        when (result) {
            is TvContentResult.Ok -> {
                registerObserver()
                logSummary(result)
            }
            is TvContentResult.Error -> {
                Log.w(TAG, "TvProvider falló: ${result.reason}")
                // El observador permite reintentar cuando el provider vuelva a cambiar.
                registerObserver()
            }
            TvContentResult.PermissionMissing -> {
                Log.w(TAG, "TvProvider: falta el permiso $READ_TV_LISTINGS")
                waitForPermission()
            }
        }
        return result
    }

    /**
     * Android no avisa cuando el permiso se da por ADB (`pm grant`): mientras falte y la app esté
     * visible se comprueba cada [PERMISSION_POLL_MS] y, al llegar, se lee el contenido.
     */
    private fun waitForPermission() {
        permissionJob?.cancel()
        if (!visible) return
        permissionJob = scope.launch {
            do delay(PERMISSION_POLL_MS) while (!hasPermission())
            load()
        }
    }

    /** Recarga con retardo de 2 s; cambios seguidos se agrupan en una sola lectura. */
    fun scheduleRefresh() {
        refreshJob?.cancel()
        refreshJob = scope.launch {
            delay(REFRESH_DEBOUNCE_MS)
            // Se vuelve a preguntar: la app pudo ocultarse durante la espera.
            if (gate.onChange()) load()
        }
    }

    /** Visible o no. Oculta no se consulta TvProvider; al volver se leen los cambios pendientes. */
    fun setActive(active: Boolean) {
        visible = active
        val dirty = gate.setActive(active)
        if (!active) {
            permissionJob?.cancel()
            return
        }
        if (!shouldReloadOnReturn(dirty, _content.value)) return
        refreshJob?.cancel()
        refreshJob = scope.launch { load() }
    }

    fun close() {
        refreshJob?.cancel()
        permissionJob?.cancel()
        if (observerRegistered) resolver.unregisterContentObserver(observer)
        observerRegistered = false
    }

    private fun registerObserver() {
        if (observerRegistered) return
        try {
            for (uri in listOf(CHANNEL_URI, PREVIEW_URI, WATCH_NEXT_URI)) {
                resolver.registerContentObserver(uri, true, observer)
            }
            observerRegistered = true
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo registrar el ContentObserver: $e")
        }
    }

    /** Lee las 3 tablas. Puede lanzar excepciones: [readTvContent] las convierte en resultado. */
    private fun readRows(): TvRows {
        val channels = query(CHANNEL_URI, arrayOf("_id", "package_name", "display_name")) { c ->
            ChannelRow(c.getLong(0), c.getString(1), c.getString(2))
        }
        val preview = queryWithAspect(
            PREVIEW_URI,
            arrayOf("_id", "package_name", "channel_id", "title", "browsable", "poster_art_uri", "intent_uri"),
        ) { c, aspect ->
            PreviewRow(
                id = c.getLong(0),
                packageName = c.getString(1),
                channelId = c.getLong(2),
                title = c.getString(3),
                browsable = c.getInt(4) != 0,
                posterUri = c.getString(5),
                aspectCode = aspect,
                intentUri = c.getString(6),
            )
        }
        val watchNext = queryWithAspect(
            WATCH_NEXT_URI,
            arrayOf("_id", "package_name", "title", "last_engagement_time_utc_millis", "poster_art_uri", "intent_uri"),
            extraCols = arrayOf(POSITION_COL, DURATION_COL),
        ) { c, aspect ->
            WatchNextRow(
                id = c.getLong(0),
                packageName = c.getString(1),
                title = c.getString(2),
                lastEngagementMillis = if (c.isNull(3)) 0L else c.getLong(3),
                posterUri = c.getString(4),
                aspectCode = aspect,
                intentUri = c.getString(5),
                positionMillis = c.longOrNull(POSITION_COL),
                durationMillis = c.longOrNull(DURATION_COL),
            )
        }
        Log.i(TAG, "TvProvider: canales=${channels?.size} preview=${preview?.size} watchNext=${watchNext?.size}")
        return TvRows(channels, preview, watchNext)
    }

    /**
     * Consulta añadiendo `poster_art_aspect_ratio` y [extraCols] al final; si alguna de esas
     * columnas falla, reintenta solo con [cols].
     */
    private fun <T> queryWithAspect(
        uri: Uri,
        cols: Array<String>,
        extraCols: Array<String> = emptyArray(),
        map: (Cursor, Int?) -> T,
    ): List<T>? =
        try {
            query(uri, cols + "poster_art_aspect_ratio" + extraCols) { c ->
                val i = cols.size
                map(c, if (c.isNull(i)) null else c.getInt(i))
            }
        } catch (e: SecurityException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Columnas opcionales fallaron en $uri ($e); se lee sin ellas")
            query(uri, cols) { c -> map(c, null) }
        }

    /** null si la columna no se pidió o viene vacía. */
    private fun Cursor.longOrNull(column: String): Long? {
        val i = getColumnIndex(column)
        return if (i < 0 || isNull(i)) null else getLong(i)
    }

    /** null si el provider devuelve cursor nulo. */
    private fun <T> query(uri: Uri, cols: Array<String>, map: (Cursor) -> T): List<T>? {
        val c = resolver.query(uri, cols, null, null, null) ?: return null
        val out = ArrayList<T>()
        c.use { while (it.moveToNext()) out += map(it) }
        return out
    }

    private fun logSummary(result: TvContentResult.Ok) {
        if (result.byPackage.isEmpty()) Log.i(TAG, "TvProvider: ningún paquete con contenido")
        for ((pkg, app) in result.byPackage) {
            val items = app.sections.sumOf { it.items.size }
            val names = app.sections.joinToString(", ") { "${it.title}(${it.items.size})" }
            Log.i(TAG, "$pkg | secciones=${app.sections.size} | items=$items | $names")
        }
    }

    companion object {
        private const val TAG = "TvHome"
        private const val REFRESH_DEBOUNCE_MS = 2_000L
        private const val PERMISSION_POLL_MS = 3_000L
        private const val POSITION_COL = "last_playback_position_millis"
        private const val DURATION_COL = "duration_millis"
        val CHANNEL_URI: Uri = Uri.parse("content://android.media.tv/channel")
        val PREVIEW_URI: Uri = Uri.parse("content://android.media.tv/preview_program")
        val WATCH_NEXT_URI: Uri = Uri.parse("content://android.media.tv/watch_next_program")
    }
}
