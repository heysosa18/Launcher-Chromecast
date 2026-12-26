package dev.heyner.tvhome.home

import dev.heyner.tvhome.data.WatchSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchTrackerTest {
    private val t = WatchTracker(self = "home")

    @Test
    fun cadaAppAbiertaEsUnRato() {
        assertNull(t.onApp("home", 0))
        assertNull(t.onApp("a", 10))
        assertNull(t.onApp("a", 15))
        assertEquals(WatchSession("a", 10, 20), t.onApp("b", 20))
        assertEquals(WatchSession("b", 20, 30), t.onApp("home", 30))
        assertNull(t.onApp("a", 40))
    }

    @Test
    fun conLaPantallaApagadaNoCuenta() {
        t.onApp("a", 10)
        assertEquals(WatchSession("a", 10, 20), t.onIdle(20))
        assertNull(t.onIdle(21)) // salvapantallas y luego apagado
        t.onAwake(100)
        assertEquals(WatchSession("a", 100, 110), t.onApp("home", 110))
    }

    @Test
    fun alDespertarEnOtraApp() {
        t.onApp("a", 10)
        t.onIdle(20)
        assertNull(t.onApp("home", 100)) // la ventana puede llegar antes que el aviso de encendido
        t.onAwake(101)
        assertNull(t.onApp("b", 110))
        assertEquals(WatchSession("b", 110, 120), t.onApp("home", 120))
    }
}
