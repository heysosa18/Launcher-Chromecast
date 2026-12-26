package dev.heyner.tvhome.data

import dev.heyner.tvhome.data.model.AppEntry
import org.junit.Assert.assertEquals
import org.junit.Test

class GridAppsTest {
    private fun app(pkg: String, label: String, component: String? = null) =
        AppEntry(pkg, label, launchIntent = null, launchComponent = component)

    @Test
    fun juntaTvYTelefonoPorNombreSinRepetir() {
        val tv = listOf(app("b", "Zeta", "tv"), app("a", "beta"))
        val mobile = listOf(app("b", "Zeta", "movil"), app("c", "Alfa"))
        val grid = gridApps(tv, mobile)
        assertEquals(listOf("c", "a", "b"), grid.map { it.packageName })
        // Si la app tiene las dos versiones, se abre la de TV.
        assertEquals("tv", grid.last().launchComponent)
    }

    @Test
    fun heynerTvNoSale() {
        assertEquals(emptyList<AppEntry>(), gridApps(emptyList(), listOf(app("dev.heyner.tvhome", "HeynerTV"))))
    }
}
