package dev.heyner.tvhome.ui.backdrop

import dev.heyner.tvhome.data.BackdropIntensity
import dev.heyner.tvhome.data.BackdropMode

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.mapLatest

// Lógica pura del fondo por app (sin Android), probada en JVM.
// Diseño final de P5b (decisión del usuario): degradado con el color de la app (sin logo
// ni pósters). El mosaico de pósters y la marca de agua del logo se descartaron.

const val BACKDROP_DEBOUNCE_MS = 400L

/** Gris azulado si el banner no tiene un color útil. */
const val DEFAULT_BACKDROP_COLOR: Int = 0xFF3A4A5C.toInt()

private fun r(p: Int) = (p shr 16) and 0xFF
private fun g(p: Int) = (p shr 8) and 0xFF
private fun b(p: Int) = p and 0xFF

/**
 * Color promedio de un banner (píxeles ARGB). Ignora los casi transparentes, casi blancos y
 * casi negros; si no queda ninguno → [DEFAULT_BACKDROP_COLOR].
 */
fun dominantColor(pixels: IntArray): Int {
    var sr = 0L
    var sg = 0L
    var sb = 0L
    var n = 0L
    for (p in pixels) {
        if ((p ushr 24) < 128) continue
        val pr = r(p); val pg = g(p); val pb = b(p)
        if (pr > 225 && pg > 225 && pb > 225) continue
        if (pr < 30 && pg < 30 && pb < 30) continue
        sr += pr; sg += pg; sb += pb; n++
    }
    if (n == 0L) return DEFAULT_BACKDROP_COLOR
    return (0xFF shl 24) or ((sr / n).toInt() shl 16) or ((sg / n).toInt() shl 8) or (sb / n).toInt()
}

/** Multiplica RGB por [factor] (0..1). 0.4 = oscurecido al 60 %. */
fun darken(color: Int, factor: Float): Int {
    val f = factor.coerceIn(0f, 1f)
    return (0xFF shl 24) or ((r(color) * f).toInt() shl 16) or ((g(color) * f).toInt() shl 8) or (b(color) * f).toInt()
}

/** Luminancia relativa (WCAG, 0..1). */
fun luminance(color: Int): Double {
    fun lin(c: Int): Double = (c / 255.0).let { if (it <= 0.04045) it / 12.92 else Math.pow((it + 0.055) / 1.055, 2.4) }
    return 0.2126 * lin(r(color)) + 0.7152 * lin(g(color)) + 0.0722 * lin(b(color))
}

/** Con esta luminancia, el blanco al 85 % de la barra superior llega a un contraste de 4,5:1. */
const val MAX_BACKDROP_LUMINANCE = 0.125

/** Oscurece [color] lo justo para que el texto blanco se lea encima. Los ya oscuros no cambian. */
fun legibleBackdrop(color: Int): Int {
    var out = color
    while (luminance(out) > MAX_BACKDROP_LUMINANCE) out = darken(out, 0.96f)
    return out
}

/** Casi negro del final del degradado (y de todo el fondo en "Negro fijo"). */
const val NEAR_BLACK_ARGB: Int = 0xFF08090C.toInt()

/** Estilo del fondo según los ajustes. */
data class BackdropStyle(
    val mode: BackdropMode = BackdropMode.APP_COLOR,
    val intensity: BackdropIntensity = BackdropIntensity.NORMAL,
    /** Turno de la foto ([photoSlot]); 0 si no rota. */
    val photoSlot: Long = 0,
)

/** Qué fondo generar: app enfocada + estilo. */
data class BackdropRequest(val packageName: String, val style: BackdropStyle)

/** Colores del degradado vertical (arriba, 55 %, abajo). */
fun gradientStops(color: Int, mode: BackdropMode, intensity: BackdropIntensity): IntArray = when (mode) {
    // "Foto" llega aquí solo si no hay foto: color de la app.
    BackdropMode.APP_COLOR, BackdropMode.PHOTO -> intArrayOf(
        legibleBackdrop(darken(color, intensity.topFactor)),
        legibleBackdrop(darken(color, intensity.midFactor)),
        NEAR_BLACK_ARGB,
    )
    BackdropMode.BLACK -> intArrayOf(NEAR_BLACK_ARGB, NEAR_BLACK_ARGB, NEAR_BLACK_ARGB)
}

/** Clave de caché: en "Negro fijo" todas las apps comparten el mismo fondo. */
fun backdropKey(pkg: String, style: BackdropStyle): String = when (style.mode) {
    BackdropMode.BLACK -> "black"
    BackdropMode.APP_COLOR, BackdropMode.PHOTO -> "$pkg|${style.intensity.key}"
}

/**
 * Fondo de la app enfocada: el foco (o el estilo) se debouncea [debounceMs] y cada cambio
 * cancela la generación en curso ([mapLatest]).
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
fun <K : Any, T> backdropStates(
    requests: Flow<K?>,
    debounceMs: Long = BACKDROP_DEBOUNCE_MS,
    generate: suspend (K) -> T,
): Flow<T> =
    requests.debounce(debounceMs)
        .filterNotNull()
        .distinctUntilChanged()
        .mapLatest { generate(it) }
