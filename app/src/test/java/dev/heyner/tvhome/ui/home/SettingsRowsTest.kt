package dev.heyner.tvhome.ui.home

import dev.heyner.tvhome.data.AppFont
import dev.heyner.tvhome.data.BackdropMode
import dev.heyner.tvhome.data.ClockMode
import dev.heyner.tvhome.data.DockSize
import dev.heyner.tvhome.data.HomeSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsRowsTest {
    // Punto de partida fijo, para no depender de los valores de fábrica.
    private val d = HomeSettings(
        dockSize = DockSize.NORMAL, backdropMode = BackdropMode.APP_COLOR, showAppName = true, showDate = false,
    )

    @Test
    fun ordenDeLasFilasPorSeccion() {
        assertEquals(
            listOf(
                "Tamaño del dock", "Altura de pósters", "Zoom al enfocar", "Tipo de letra", "Fondo", "Cambiar foto", "Intensidad del fondo",
                "Nombre de la app", "Reloj", "Fecha", "Seguir viendo", "Solo lo visto en esta TV", "Recomendaciones", "Mantener HOME",
                "Voz de Claude",
            ),
            SettingRow.entries.map { it.label },
        )
    }

    @Test
    fun lasFilasDeCadaSeccionVanSeguidas() {
        val runs = SettingRow.entries.map { it.section }.fold(emptyList<SettingSection>()) { a, s -> if (a.lastOrNull() == s) a else a + s }
        assertEquals(runs.distinct(), runs)
        assertEquals(runs.sorted(), runs)
    }

    @Test
    fun okAvanzaYDaLaVuelta() {
        val s1 = cycle(d, SettingRow.DOCK_SIZE, +1)
        assertEquals(DockSize.LARGE, s1.dockSize)
        assertEquals(DockSize.SMALL, cycle(s1, SettingRow.DOCK_SIZE, +1).dockSize)
    }

    @Test
    fun izquierdaRetrocedeYDaLaVuelta() {
        val s = d.copy(clockMode = ClockMode.SYSTEM)
        assertEquals(ClockMode.HIDDEN, cycle(s, SettingRow.CLOCK, -1).clockMode)
        assertEquals(ClockMode.SYSTEM, cycle(cycle(s, SettingRow.CLOCK, -1), SettingRow.CLOCK, +1).clockMode)
    }

    @Test
    fun siNoAlternaEnAmbosSentidos() {
        assertFalse(cycle(d, SettingRow.SHOW_CONTINUE, +1).showContinueWatching)
        assertFalse(cycle(d, SettingRow.SHOW_RECOMMENDATIONS, -1).showRecommendations)
    }

    @Test
    fun cadaFilaSoloCambiaSuCampo() {
        for (row in SettingRow.entries) {
            val changed = cycle(d, row, +1)
            val others = SettingRow.entries.filter { it != row }
            for (o in others) assertEquals("$row tocó $o", valueLabel(d, o), valueLabel(changed, o))
            assertTrue("$row no cambió", valueLabel(d, row) != valueLabel(changed, row))
        }
    }

    @Test
    fun todosLosValoresTienenTextoDistinto() {
        for (row in SettingRow.entries) {
            val labels = mutableListOf<String>()
            var s = d
            repeat(15) { labels += valueLabel(s, row); s = cycle(s, row, +1) }
            val distinct = labels.distinct()
            assertTrue(distinct.all { it.isNotBlank() })
            // Tras recorrer todas las opciones se vuelve al inicio, sin repetir textos por el camino.
            val period = labels.drop(1).indexOf(labels[0]) + 1
            assertTrue("$row sin opciones", period >= 2)
            assertEquals("$row repite textos", distinct.size, period)
        }
    }

    @Test
    fun textosDeLosValores() {
        assertEquals("Normal", valueLabel(d, SettingRow.DOCK_SIZE))
        assertEquals("Del sistema", valueLabel(d, SettingRow.CLOCK))
        assertEquals("Color de la app", valueLabel(d, SettingRow.BACKDROP))
        assertEquals("Foto", valueLabel(d.copy(backdropMode = BackdropMode.PHOTO), SettingRow.BACKDROP))
        assertEquals("Sí", valueLabel(d, SettingRow.SHOW_CONTINUE))
        assertEquals("Ajustes del sistema", valueLabel(d, SettingRow.HOME_LONG_PRESS))
    }

    @Test
    fun intensidadNoAplicaConFondoNegro() {
        assertTrue(isEnabled(d, SettingRow.BACKDROP_INTENSITY))
        assertFalse(isEnabled(d.copy(backdropMode = BackdropMode.BLACK), SettingRow.BACKDROP_INTENSITY))
        assertFalse(isEnabled(d.copy(backdropMode = BackdropMode.PHOTO), SettingRow.BACKDROP_INTENSITY))
        assertTrue((SettingRow.entries - SettingRow.BACKDROP_INTENSITY - SettingRow.PHOTO_ROTATION).all { isEnabled(d.copy(backdropMode = BackdropMode.BLACK), it) })
    }

    @Test
    fun cambiarFotoSoloAplicaConFoto() {
        assertFalse(isEnabled(d, SettingRow.PHOTO_ROTATION))
        assertTrue(isEnabled(d.copy(backdropMode = BackdropMode.PHOTO), SettingRow.PHOTO_ROTATION))
        assertEquals("Cada 3 h", valueLabel(d, SettingRow.PHOTO_ROTATION))
    }

    @Test
    fun soloEstaTvNecesitaSeguirViendo() {
        assertTrue(isEnabled(d, SettingRow.CONTINUE_LOCAL))
        assertFalse(isEnabled(d.copy(showContinueWatching = false), SettingRow.CONTINUE_LOCAL))
    }

    @Test
    fun fuenteDaLaVuelta() {
        assertEquals(AppFont.ATKINSON, cycle(d.copy(font = AppFont.SYSTEM), SettingRow.FONT, -1).font)
    }

    @Test
    fun nombreDeLaAppAlterna() {
        val off = cycle(d, SettingRow.SHOW_APP_NAME, +1)
        assertFalse(off.showAppName)
        assertEquals("No", valueLabel(off, SettingRow.SHOW_APP_NAME))
        assertTrue(cycle(off, SettingRow.SHOW_APP_NAME, -1).showAppName)
    }

    @Test
    fun fechaAlterna() {
        assertEquals("No", valueLabel(d, SettingRow.SHOW_DATE))
        val on = cycle(d, SettingRow.SHOW_DATE, +1)
        assertTrue(on.showDate)
        assertEquals("Sí", valueLabel(on, SettingRow.SHOW_DATE))
        assertFalse(cycle(on, SettingRow.SHOW_DATE, -1).showDate)
    }

    @Test
    fun etiquetaDeFuente() {
        assertEquals("Nunito", valueLabel(d.copy(font = AppFont.NUNITO), SettingRow.FONT))
    }
}
