package dev.heyner.tvhome.ui.backdrop

import dev.heyner.tvhome.data.BackdropIntensity
import dev.heyner.tvhome.data.BackdropMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A3: el fondo según los ajustes. */
class BackdropStyleTest {
    private val color = 0xFF6496C8.toInt()

    @Test
    fun colorDeLaAppConIntensidadNormalEsElDe100() {
        assertArrayEquals(
            intArrayOf(darken(color, 0.65f), darken(color, 0.35f), NEAR_BLACK_ARGB),
            gradientStops(color, BackdropMode.APP_COLOR, BackdropIntensity.NORMAL),
        )
    }

    @Test
    fun intensidadCambiaLosFactores() {
        val soft = gradientStops(color, BackdropMode.APP_COLOR, BackdropIntensity.SOFT)
        assertEquals(darken(color, 0.50f), soft[0])
        assertEquals(darken(color, 0.25f), soft[1])
    }

    @Test
    fun elTextoDeLaBarraSeLeeSobreCualquierColor() {
        val colors = listOf(0xFFFFC800, 0xFFC8C8C8, 0xFF52B54B, 0xFF00A8E1, 0xFFE50914, 0xFF9146FF, 0xFFE0E0E0)
        for (c in colors) for (i in BackdropIntensity.entries) {
            val bg = gradientStops(c.toInt(), BackdropMode.APP_COLOR, i)[0]
            fun mix(shift: Int): Int = (255 * 0.85 + ((bg shr shift) and 0xFF) * 0.15).toInt()
            val text = (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
            val contrast = (luminance(text) + 0.05) / (luminance(bg) + 0.05)
            assertTrue("${c.toString(16)} $i: $contrast", contrast >= 4.5)
        }
    }

    @Test
    fun negroFijoIgnoraElColor() {
        val black = intArrayOf(NEAR_BLACK_ARGB, NEAR_BLACK_ARGB, NEAR_BLACK_ARGB)
        assertArrayEquals(black, gradientStops(color, BackdropMode.BLACK, BackdropIntensity.STRONG))
    }

    @Test
    fun claveDeCacheDistingueEstilo() {
        val n = BackdropStyle(BackdropMode.APP_COLOR, BackdropIntensity.NORMAL)
        val s = BackdropStyle(BackdropMode.APP_COLOR, BackdropIntensity.STRONG)
        val b1 = BackdropStyle(BackdropMode.BLACK, BackdropIntensity.NORMAL)
        val b2 = BackdropStyle(BackdropMode.BLACK, BackdropIntensity.SOFT)
        assertNotEquals(backdropKey("a", n), backdropKey("a", s))
        assertNotEquals(backdropKey("a", n), backdropKey("b", n))
        // Negro fijo: el mismo fondo para todas las apps e intensidades.
        assertEquals(backdropKey("a", b1), backdropKey("b", b2))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun cambiarElEstiloRegeneraLaMismaApp() = runTest(UnconfinedTestDispatcher()) {
        val req = MutableStateFlow<BackdropRequest?>(null)
        val n = BackdropStyle(BackdropMode.APP_COLOR, BackdropIntensity.NORMAL)
        val out = mutableListOf<BackdropRequest>()
        val job = launch { backdropStates(req, 400) { it }.toList(out) }
        req.value = BackdropRequest("a", n)
        advanceTimeBy(500)
        req.value = BackdropRequest("a", n.copy(mode = BackdropMode.BLACK))
        advanceTimeBy(500)
        assertEquals(listOf(BackdropMode.APP_COLOR, BackdropMode.BLACK), out.map { it.style.mode })
        job.cancel()
    }
}
