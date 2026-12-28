package dev.heyner.tvhome.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Casos límite de P9 con lógica pura. */
class EdgeCasesTest {

    @Test
    fun longTitleWithEmojisAndNewlinesIsFlattened() {
        val raw = "  🔴 EN VIVO 🎮\n\nJugando   todo\tel día 😂🔥  "
        assertEquals("🔴 EN VIVO 🎮 Jugando todo el día 😂🔥", displayTitle(raw))
        assertEquals(1, TITLE_MAX_LINES)
    }

    @Test
    fun brokenIntentUriFallsBackToApp() {
        assertEquals(LaunchTarget.OpenApp, resolveLaunch("intent:#Intent;component=x/.Y"))
        assertEquals(LaunchTarget.OpenApp, resolveLaunch("://sin-esquema"))
        assertEquals(LaunchTarget.OpenContent("twitch://stream/x"), resolveLaunch(" twitch://stream/x "))
    }

    @Test
    fun uninstalledFocusedAppReturnsToFirst() {
        val visible = listOf("a", "b", "c")
        assertEquals("b", dockReturnPackage("b", visible))
        assertEquals("a", dockReturnPackage("gone", visible))
        assertEquals("a", dockReturnPackage(null, visible))
        assertNull(dockReturnPackage("gone", emptyList()))
    }

    // Con la fila desplazada, la primera app no está compuesta y no puede recibir el foco.
    @Test
    fun uninstalledFocusedAppReturnsToOneOnScreen() {
        val visible = listOf("a", "b", "c", "d", "e")
        val onScreen = listOf("c", "d", "e", ":apps")
        assertEquals("c", dockReturnPackage("gone", visible, onScreen))
        assertEquals("d", dockReturnPackage("d", visible, onScreen))
        // La fila aún no se ha medido sin la app desinstalada.
        assertEquals("c", dockReturnPackage("gone", visible, listOf("gone") + onScreen))
        // Solo se ve la tarjeta "Apps", o nada todavía.
        assertEquals("a", dockReturnPackage("gone", visible, listOf(":apps")))
    }
}
