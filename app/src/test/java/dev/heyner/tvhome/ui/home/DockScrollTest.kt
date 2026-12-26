package dev.heyner.tvhome.ui.home

import dev.heyner.tvhome.data.DockSize
import org.junit.Assert.assertEquals
import org.junit.Test

/** La fila del dock se detiene siempre con una tarjeta entera al principio. */
class DockScrollTest {
    private val viewport = 896f
    private val padding = 24f
    private val gap = 16f

    private fun scroll(offset: Float, card: Float, size: Float = card) =
        dockScrollDistance(offset, size, viewport, card, gap, padding)

    @Test
    fun noSeMueveMientrasLaTarjetaCabe() {
        for (i in 0..5) assertEquals(0f, scroll(padding + i * 144f, 128f), 0.01f)
    }

    @Test
    fun avanzaYRetrocedeUnaTarjetaEntera() {
        assertEquals(144f, scroll(padding + 6 * 144f, 128f), 0.01f)
        assertEquals(-144f, scroll(padding - 144f, 128f), 0.01f)
    }

    @Test
    fun conCualquierTamanoQuedaAlineadaAlInicio() {
        for (size in DockSize.entries) {
            val step = size.widthDp + gap
            for (i in 0..20) {
                assertEquals("$size $i", 0f, scroll(padding + i * step, size.widthDp.toFloat()) % step, 0.01f)
            }
        }
    }

    @Test
    fun laEscalaDeFocoNoCambiaElDesplazamiento() {
        // Agrandada ×1.1 desde el centro: 6,4 dp más por lado.
        assertEquals(0f, scroll(padding - 6.4f, 128f, 140.8f), 0.01f)
        assertEquals(144f, scroll(padding + 6 * 144f - 6.4f, 128f, 140.8f), 0.01f)
    }
}
