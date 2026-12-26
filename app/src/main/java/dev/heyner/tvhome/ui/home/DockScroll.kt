package dev.heyner.tvhome.ui.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import kotlin.math.floor

/**
 * Cuánto desplazar la fila del dock para que se vea la tarjeta enfocada (medidas en px).
 * Se mueve solo si no cabe, y por tarjetas enteras: la primera visible nunca queda cortada.
 * [offset] y [size] pueden incluir la escala de foco; por eso se parte del centro y de [card].
 */
internal fun dockScrollDistance(
    offset: Float,
    size: Float,
    viewport: Float,
    card: Float,
    gap: Float,
    padding: Float,
): Float {
    val step = card + gap
    val start = offset + (size - card) / 2 - padding
    val whole = floor((viewport - 2 * padding + gap) / step).coerceAtLeast(1f)
    val lastStart = (whole - 1) * step
    return when {
        start < 0f -> start
        start > lastStart -> start - lastStart
        else -> 0f
    }
}

/** Sustituye al de Compose para TV, que fija la tarjeta enfocada al 30 % del ancho y corta la primera. */
@OptIn(ExperimentalFoundationApi::class)
internal class DockBringIntoViewSpec(
    private val card: Float,
    private val gap: Float,
    private val padding: Float,
) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
        dockScrollDistance(offset, size, containerSize, card, gap, padding)
}
