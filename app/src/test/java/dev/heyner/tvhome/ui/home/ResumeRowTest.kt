package dev.heyner.tvhome.ui.home

import dev.heyner.tvhome.data.CONTINUE_WATCHING_TITLE
import dev.heyner.tvhome.data.LocalWatch
import dev.heyner.tvhome.data.MAX_ITEMS_PER_SECTION
import dev.heyner.tvhome.data.model.AppContent
import dev.heyner.tvhome.data.model.ContentItem
import dev.heyner.tvhome.data.model.ContentSection
import dev.heyner.tvhome.data.model.TvContentResult
import dev.heyner.tvhome.data.ResumePrefs
import dev.heyner.tvhome.data.WatchSession
import dev.heyner.tvhome.data.continueWatching
import dev.heyner.tvhome.data.decodeDismissed
import dev.heyner.tvhome.data.dismiss
import dev.heyner.tvhome.data.encodeDismissed
import dev.heyner.tvhome.data.isDismissed
import dev.heyner.tvhome.data.setBlocked
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResumeRowTest {
    private fun item(pkg: String, id: String, at: Long) =
        ContentItem(id, pkg, "T$id", null, "intent:$id", null, lastEngagementMillis = at)

    private fun app(pkg: String, vararg items: ContentItem) = pkg to AppContent(
        pkg,
        listOf(ContentSection(CONTINUE_WATCHING_TITLE, items.toList()), ContentSection("Recomendados", listOf(item(pkg, "r$pkg", 999)))),
    )

    private val content = TvContentResult.Ok(
        mapOf(app("a", item("a", "1", 10), item("a", "2", 5)), app("b", item("b", "3", 7)), app("c", item("c", "4", 100))),
    )

    @Test
    fun juntaLasAppsVisiblesDeLoMasReciente() {
        // "c" está oculta; las recomendaciones no cuentan.
        assertEquals(listOf("1", "3", "2"), resumeItems(content, listOf("b", "a")).map { it.id })
    }

    @Test
    fun sinContenidoNoHayFila() {
        assertEquals(emptyList<ContentItem>(), resumeItems(null, listOf("a")))
        assertEquals(emptyList<ContentItem>(), resumeItems(TvContentResult.PermissionMissing, listOf("a")))
        assertEquals(emptyList<ContentItem>(), resumeItems(content, listOf("z")))
    }

    @Test
    fun tieneUnMaximo() {
        val many = TvContentResult.Ok(mapOf(app("a", *Array(50) { item("a", "$it", it.toLong()) })))
        val items = resumeItems(many, listOf("a"))
        assertEquals(MAX_ITEMS_PER_SECTION, items.size)
        assertEquals("49", items.first().id)
    }

    @Test
    fun appBloqueadaNoAparece() {
        val prefs = setBlocked(ResumePrefs(), "a", true)
        assertEquals(listOf("3"), resumeItems(content, listOf("a", "b"), prefs).map { it.id })
        assertEquals(ResumePrefs(), setBlocked(prefs, "a", false))
    }

    @Test
    fun soloLoVistoEnEstaTv() {
        val local = LocalWatch(sessions = listOf(WatchSession("a", 9, 20)), seen = mapOf("b|intent:3" to 1L))
        assertEquals(listOf("1", "3"), resumeItems(content, listOf("a", "b", "c"), local = local).map { it.id })
        assertEquals(emptyList<ContentItem>(), resumeItems(content, listOf("a", "b", "c"), local = LocalWatch()))
    }

    @Test
    fun tituloQuitadoVuelveSoloSiSeVeDeNuevo() {
        val item = item("a", "1", 10)
        val prefs = dismiss(ResumePrefs(), item, continueWatching(content))
        assertEquals(listOf("3", "2"), resumeItems(content, listOf("a", "b"), prefs).map { it.id })
        // La app reescribe su fila con otro id: sigue quitado.
        assertTrue(isDismissed(prefs, item.copy(id = "otro")))
        assertFalse(isDismissed(prefs, item.copy(lastEngagementMillis = 11)))
    }

    @Test
    fun quitarOlvidaLoQueYaNoSePublica() {
        val old = ResumePrefs(dismissed = mapOf("a|intent:viejo" to 1L, "a|intent:2" to 5L))
        val next = dismiss(old, item("a", "1", 10), continueWatching(content))
        assertEquals(mapOf("a|intent:2" to 5L, "a|intent:1" to 10L), next.dismissed)
    }

    @Test
    fun quitadosIdaYVuelta() {
        val d = mapOf("a|intent:#Intent;S.x=1|2;end" to 10L, "b|u" to 0L)
        assertEquals(d, decodeDismissed(encodeDismissed(d)))
        assertEquals(emptyMap<String, Long>(), decodeDismissed(setOf("", "x|a|b", "5|", "7")))
    }

    @Test
    fun focoTrasQuitar() {
        val items = listOf(item("a", "1", 9), item("b", "2", 8), item("a", "3", 7))
        assertEquals("2", focusAfterRemove(items, items[0]) { it.packageName == "a" }?.id)
        assertEquals("2", focusAfterRemove(items, items[2]) { it.id == "3" }?.id)
        assertNull(focusAfterRemove(items.take(1), items[0]) { it.id == "1" })
    }

    // La fila de abajo y la tarjeta Apps no cambian la app enfocada.
    @Test
    fun elFocoAbajoNoCambiaLaApp() {
        val focus = HomeFocus()
        focus.onDockFocused("a")
        focus.onResumeFocused()
        assertEquals(FocusArea.Resume, focus.area.value)
        focus.onAppsCardFocused()
        assertEquals(FocusArea.Dock, focus.area.value)
        assertEquals("a", focus.focusedPackage.value)
    }
}
