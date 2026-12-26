package dev.heyner.tvhome.ui.home

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class MenuPositionTest {
    private fun at(anchor: Rect, w: Int = 500, h: Int = 300) = menuPosition(anchor, w, h, 1920, 1080, gap = 28, marginX = 96, marginY = 54)

    @Test
    fun encimaDeLaTarjetaYAlineadoConElla() {
        assertEquals(IntOffset(400, 850 - 28 - 300), at(Rect(400f, 850f, 656f, 994f)))
    }

    @Test
    fun debajoSiArribaNoCabe() {
        assertEquals(IntOffset(96, 134 + 28), at(Rect(96f, 54f, 176f, 134f)))
    }

    @Test
    fun noSeSaleDeLosMargenes() {
        assertEquals(1920 - 96 - 500, at(Rect(1700f, 850f, 1900f, 994f)).x)
        assertEquals(96, at(Rect(-40f, 850f, 200f, 994f)).x)
        assertEquals(1080 - 54 - 700, at(Rect(400f, 600f, 656f, 744f), h = 700).y)
    }
}
