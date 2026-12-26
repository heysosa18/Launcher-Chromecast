package dev.heyner.tvhome.ui.backdrop

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Recorte de la imagen original, en píxeles. */
data class Crop(val left: Int, val top: Int, val right: Int, val bottom: Int)

/** Recorte centrado de [w]x[h] con la proporción de [outW]x[outH]. */
fun centerCrop(w: Int, h: Int, outW: Int, outH: Int): Crop {
    val cropW = minOf(w.toLong(), h.toLong() * outW / outH).toInt().coerceAtLeast(1)
    val cropH = minOf(h.toLong(), w.toLong() * outH / outW).toInt().coerceAtLeast(1)
    val left = (w - cropW) / 2
    val top = (h - cropH) / 2
    return Crop(left, top, left + cropW, top + cropH)
}

/** Mayor potencia de 2 por la que se puede reducir al leer sin bajar de [outW]x[outH]. */
fun photoSampleSize(w: Int, h: Int, outW: Int, outH: Int): Int {
    var sample = 1
    while (w / (sample * 2) >= outW && h / (sample * 2) >= outH) sample *= 2
    return sample
}

/** Fotos de fondo entre los archivos [names], en orden alfabético: `fondo.webp`, `fondo-dunas.webp`… */
fun photoNames(names: Collection<String>): List<String> =
    names.filter { it.startsWith("fondo") && it.endsWith(".webp") }.sorted()

/** Turno de [localMillis] (hora local, para que el cambio diario sea a medianoche). Sube 1 cada [hours] horas. */
fun photoSlot(localMillis: Long, hours: Int): Long =
    if (hours <= 0) 0 else Math.floorDiv(localMillis, hours * HOUR_MS)

/** Lo que falta para el próximo turno. */
fun millisToNextSlot(localMillis: Long, hours: Int): Long =
    hours * HOUR_MS - Math.floorMod(localMillis, hours * HOUR_MS)

private const val HOUR_MS = 3_600_000L

/** Turno actual y los siguientes, a medida que llega su hora. Sin rotación ([hours] = 0), solo el 0. */
fun photoSlots(hours: Int, localMillis: () -> Long): Flow<Long> = flow {
    while (true) {
        val now = localMillis()
        emit(photoSlot(now, hours))
        if (hours <= 0) break
        delay(millisToNextSlot(now, hours))
    }
}

/** Foto que toca en [slot]; null si no hay ninguna. */
fun <T> photoFor(photos: List<T>, slot: Long): T? =
    if (photos.isEmpty()) null else photos[Math.floorMod(slot, photos.size.toLong()).toInt()]

/**
 * Fotos de fondo propias, leídas de la carpeta [dir] (las deja `scripts/wallpaper.ps1`; nunca van en el APK).
 * Se guarda una sola en memoria, a 1920x1080 y con las zonas oscuras ya pintadas: así cada
 * fotograma solo dibuja una imagen.
 */
class PhotoBackdrop(private val dir: () -> File?) {
    private val mutex = Mutex()
    private var stamp: Triple<String, Long, Long>? = null
    private var image: ImageBitmap? = null

    /** Foto del turno [slot]; null si no hay o no se puede leer. Solo decodifica si cambió la foto. */
    suspend fun load(slot: Long = 0): ImageBitmap? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val folder = dir()
            val f = photoFor(photoNames(folder?.list().orEmpty().asList()), slot)?.let { File(folder, it) }
            val now = f?.let { Triple(it.name, it.lastModified(), it.length()) }
            if (now != stamp) {
                image = f?.let(::decode)
                stamp = now
            }
            image
        }
    }

    private fun decode(f: File): ImageBitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        val options = BitmapFactory.Options().apply {
            inSampleSize = photoSampleSize(bounds.outWidth, bounds.outHeight, W, H)
        }
        val source = BitmapFactory.decodeFile(f.path, options)
        if (source == null) Log.w(BackdropRenderer.TAG, "La foto de fondo no se puede leer")
        source?.let(::bake)?.asImageBitmap()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(BackdropRenderer.TAG, "Foto de fondo: $e")
        null
    } catch (e: OutOfMemoryError) {
        Log.w(BackdropRenderer.TAG, "Foto de fondo: sin memoria")
        null
    }

    private fun bake(source: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val c = centerCrop(source.width, source.height, W, H)
        canvas.drawBitmap(source, Rect(c.left, c.top, c.right, c.bottom), Rect(0, 0, W, H), Paint(Paint.FILTER_BITMAP_FLAG))
        source.recycle()
        val shade = Paint(Paint.DITHER_FLAG)
        shade.shader = LinearGradient(0f, 0f, 0f, H.toFloat(), SHADE_COLORS, SHADE_STOPS, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, W.toFloat(), H.toFloat(), shade)
        // En la GPU: no ocupa además memoria de la app ni se sube al dibujar.
        val hardware = out.copy(Bitmap.Config.HARDWARE, false) ?: return out
        out.recycle()
        return hardware
    }

    companion object {
        private const val W = 1920
        private const val H = 1080

        /** Negro arriba (barra) y abajo (dock y accesos); casi limpia en el centro. */
        private val SHADE_COLORS = intArrayOf(0x88000000.toInt(), 0x22000000, 0x33000000, 0xBB000000.toInt())
        private val SHADE_STOPS = floatArrayOf(0f, 0.25f, 0.45f, 1f)
    }
}
