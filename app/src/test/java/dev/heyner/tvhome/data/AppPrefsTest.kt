package dev.heyner.tvhome.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppPrefsTest {
    private val abc = AppPrefs(order = listOf("a", "x", "b", "c"), hidden = setOf("x"))

    // Prueba 1 del plan: mover en los extremos no rompe el orden.
    @Test
    fun moverEnLosExtremosNoCambiaNada() {
        assertEquals(abc, moveApp(abc, "a", -1))
        assertEquals(abc, moveApp(abc, "c", +1))
        assertEquals(abc, moveApp(abc, "x", +1)) // oculta: no se mueve
        assertEquals(abc, moveApp(abc, "nada", -1))
    }

    @Test
    fun moverSaltaLasOcultasYNoLasDesplaza() {
        val moved = moveApp(abc, "a", +1)
        assertEquals(listOf("b", "a", "c"), visiblePackages(moved))
        assertEquals("x", moved.order[1]) // la oculta sigue en su sitio
        assertEquals(listOf("a", "b", "c"), visiblePackages(moveApp(moved, "a", -1)))
        assertEquals(listOf("a", "c", "b"), visiblePackages(moveApp(abc, "c", -1)))
    }

    // Prueba 2 del plan: ocultar quita la app de la fila y conserva el orden del resto.
    @Test
    fun ocultarQuitaLaAppYConservaElOrden() {
        val hidden = hideApp(abc, "b")
        assertEquals(listOf("a", "c"), visiblePackages(hidden))
        assertEquals(abc.order, hidden.order)
        assertEquals(listOf("a", "b", "c"), visiblePackages(showApp(hidden, "b")))
    }

    @Test
    fun noOcultaLaUltimaVisible() {
        val one = AppPrefs(order = listOf("a", "x"), hidden = setOf("x"))
        assertEquals(one, hideApp(one, "a"))
    }

    // Prueba 3 del plan: app desinstalada se elimina de order y hidden.
    @Test
    fun appDesinstaladaSeLimpia() {
        val r = reconcile(abc, installed = listOf("a", "c"))
        assertEquals(listOf("a", "c"), r.order)
        assertTrue(r.hidden.isEmpty())
    }

    @Test
    fun appNuevaApareceVisibleAlFinal() {
        val r = reconcile(abc, installed = listOf("a", "x", "b", "c", "nueva"))
        assertEquals(listOf("a", "x", "b", "c", "nueva"), r.order)
        assertEquals(setOf("x"), r.hidden) // las que ya estaban ocultas siguen ocultas
        assertEquals(listOf("a", "b", "c", "nueva"), visiblePackages(r))
    }

    // Prueba 4 del plan: primera ejecución sin preferencias → los 8 por defecto en su orden.
    @Test
    fun primeraEjecucionMuestraLos8PorDefecto() {
        val installed = listOf("com.android.vending", "dev.heyner.tvhome") + DEFAULT_ORDER.reversed()
        val r = reconcile(null, installed)
        assertEquals(DEFAULT_ORDER, visiblePackages(r))
        assertEquals(setOf("com.android.vending"), r.hidden)
        assertFalse("dev.heyner.tvhome" in r.order)
    }

    @Test
    fun reconcileEsIdempotente() {
        val installed = listOf("a", "x", "b", "c")
        assertEquals(abc, reconcile(abc, installed))
        assertEquals(reconcile(null, installed), reconcile(reconcile(null, installed), installed))
    }
}
