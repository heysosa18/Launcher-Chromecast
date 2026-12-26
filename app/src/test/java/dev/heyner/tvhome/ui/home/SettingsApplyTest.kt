package dev.heyner.tvhome.ui.home

import dev.heyner.tvhome.data.CONTINUE_WATCHING_TITLE
import dev.heyner.tvhome.data.ClockMode
import dev.heyner.tvhome.data.FocusScale
import dev.heyner.tvhome.data.model.AppContent
import dev.heyner.tvhome.data.model.ContentItem
import dev.heyner.tvhome.data.model.ContentSection
import dev.heyner.tvhome.data.model.TvContentResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** A3: cómo se aplican los ajustes a la tira, los pósters y el reloj. */
class SettingsApplyTest {

    // --- Pósters ---

    @Test
    fun anchoDePosterConElAltoPorDefectoNoCambia() {
        for (aspect in listOf(null, 0.667f, 1f, 16f / 9f, 0.1f, 9f)) {
            assertEquals(posterWidthDp(aspect), posterWidthDp(aspect, POSTER_HEIGHT_DP))
        }
    }

    @Test
    fun anchoDePosterSigueAlAltoYSusLimitesEscalan() {
        assertEquals(356, posterWidthDp(16f / 9f, 200)) // no se corta en 320: el límite escala
        assertEquals(356, posterWidthDp(null, 200))
        assertEquals(93, posterWidthDp(0.667f, 140))
        assertEquals(82, posterWidthDp(0.1f, 140))      // mínimo 100 × 140/170
        assertEquals(376, posterWidthDp(9f, 200))       // máximo 320 × 200/170
    }

    @Test
    fun flattenShelfUsaElAltoDado() {
        val app = AppContent("p", listOf(ContentSection("S", listOf(item("1", 1f), item("2", 1f)))))
        assertEquals(listOf(170, 170), flattenShelf(app).map { it.widthDp })
        assertEquals(listOf(200, 200), flattenShelf(app, 200).map { it.widthDp })
        assertEquals(200 + SHELF_ITEM_GAP_DP + 200, flattenShelf(app, 200).first().sectionWidthDp)
    }

    // --- Tiras ---

    private val cw = ContentSection(CONTINUE_WATCHING_TITLE, listOf(item("c")))
    private val rec = ContentSection("Populares", listOf(item("r")))
    private val ok = TvContentResult.Ok(mapOf("p" to AppContent("p", listOf(cw, rec))))

    @Test
    fun laTiraSoloMuestraRecomendaciones() {
        assertEquals(listOf(rec), sections(filterSections(ok, showRecommendations = true)))
    }

    @Test
    fun appSinSeccionesTrasFiltrarSeVeComoVacia() {
        val r = filterSections(ok, showRecommendations = false)
        assertEquals(emptyList<ContentSection>(), sections(r))
        assertEquals(ShelfState.Empty("p"), shelfStateFor("p", r))
    }

    @Test
    fun permisoOErrorNoSeFiltran() {
        val e = TvContentResult.Error("x")
        assertSame(e, filterSections(e, false))
        assertSame(TvContentResult.PermissionMissing, filterSections(TvContentResult.PermissionMissing, false))
        assertNull(filterSections(null, false))
    }

    // --- Reloj ---

    @Test
    fun formatoDelReloj() {
        assertEquals(true, clockIs24(ClockMode.SYSTEM, system24 = true))
        assertEquals(false, clockIs24(ClockMode.SYSTEM, system24 = false))
        assertEquals(false, clockIs24(ClockMode.H12, system24 = true))
        assertEquals(true, clockIs24(ClockMode.H24, system24 = false))
        assertNull(clockIs24(ClockMode.HIDDEN, system24 = true))
    }

    // --- Escala ---

    @Test
    fun escalaNormalEsLaDe100EnDockYPosters() {
        assertEquals(1.08f, FocusScale.NORMAL.factor, 0f)
        assertEquals(1.10f, FocusScale.NORMAL.dockFactor, 0f)
        assertEquals(1.00f, FocusScale.NONE.dockFactor, 0f)
    }

    private fun sections(r: TvContentResult?) = (r as TvContentResult.Ok).byPackage.getValue("p").sections

    private fun item(id: String, aspect: Float? = null) =
        ContentItem(id = id, packageName = "p", title = id, posterUri = null, intentUri = "", aspect = aspect)
}
