package dev.heyner.tvhome.ui.backdrop

import android.graphics.Bitmap
import android.util.Log
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.heyner.tvhome.data.BackdropMode
import kotlinx.coroutines.CancellationException

/** Fondo que muestra la pantalla. [Default] = degradado genérico de la app. */
sealed interface BackdropState {
    data object Default : BackdropState
    data class Ready(val packageName: String, val image: ImageBitmap) : BackdropState
}

/** Caché en memoria de fondos ya pintados: máximo 4 (≈0,5 MB cada uno). Clave: [backdropKey]. */
class BackdropCache(maxEntries: Int = MAX_ENTRIES) {
    private val lru = LruCache<String, BackdropState.Ready>(maxEntries)
    operator fun get(key: String): BackdropState.Ready? = lru.get(key)
    fun put(key: String, value: BackdropState.Ready) { lru.put(key, value) }

    companion object {
        const val MAX_ENTRIES = 4
    }
}

/** Genera y guarda el fondo de cada app. Nunca lanza: ante un fallo, fondo genérico. */
class BackdropRepository(private val photo: PhotoBackdrop) {
    private val renderer = BackdropRenderer()
    private val cache = BackdropCache()

    /** [banner] = el del dock ([dev.heyner.tvhome.data.AppArtCache]); se ignora en "Negro". */
    suspend fun get(pkg: String, banner: Bitmap?, style: BackdropStyle = BackdropStyle()): BackdropState {
        // Con "Foto" el fondo es el mismo para todas las apps; sin foto, el color de la app.
        if (style.mode == BackdropMode.PHOTO) photo.load(style.photoSlot)?.let { return BackdropState.Ready(PHOTO_PACKAGE, it) }
        val key = backdropKey(pkg, style)
        cache[key]?.let { return it }
        return try {
            val ready = BackdropState.Ready(pkg, renderer.render(banner, style).asImageBitmap())
            cache.put(key, ready)
            ready
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(BackdropRenderer.TAG, "Fondo de $pkg falló: $e")
            BackdropState.Default
        }
    }

    private companion object {
        /** La foto no es de ninguna app: mismo estado para todas, así no hay fundido al moverse. */
        const val PHOTO_PACKAGE = ""
    }
}
