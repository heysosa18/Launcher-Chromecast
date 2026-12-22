package dev.heyner.tvhome.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** D2: qué se ve a la izquierda de la barra superior. */
class TopBarTextTest {

    @Test
    fun laAyudaDelModoMoverGanaATodo() {
        assertEquals("ayuda", topBarLeftText("ayuda", homeAssigned = false, appLabel = "Netflix", showAppName = true))
    }

    @Test
    fun elAvisoDeHomeGanaAlNombre() {
        assertEquals(
            "Home no está asignado a HeynerTV · Mantén OK en el engranaje",
            topBarLeftText(null, homeAssigned = false, appLabel = "Netflix", showAppName = true),
        )
    }

    @Test
    fun sinAyudaNiAvisoSaleElNombre() {
        assertEquals("Netflix", topBarLeftText(null, homeAssigned = true, appLabel = "Netflix", showAppName = true))
    }

    @Test
    fun sinAppEnfocadaNoSaleNada() {
        assertNull(topBarLeftText(null, homeAssigned = true, appLabel = null, showAppName = true))
    }

    @Test
    fun conElAjusteApagadoNoSaleElNombre() {
        assertNull(topBarLeftText(null, homeAssigned = true, appLabel = "Netflix", showAppName = false))
    }

    @Test
    fun cadaTextoTieneSuEstilo() {
        assertEquals(TopBarTextStyle.HINT, topBarLeftStyle("ayuda", homeAssigned = false))
        assertEquals(TopBarTextStyle.WARNING, topBarLeftStyle(null, homeAssigned = false))
        assertEquals(TopBarTextStyle.APP_NAME, topBarLeftStyle(null, homeAssigned = true))
    }
}
