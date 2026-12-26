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
}
