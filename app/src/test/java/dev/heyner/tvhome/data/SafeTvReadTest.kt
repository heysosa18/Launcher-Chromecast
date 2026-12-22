package dev.heyner.tvhome.data

import dev.heyner.tvhome.data.model.AppContent
import dev.heyner.tvhome.data.model.TvContentResult
import dev.heyner.tvhome.data.model.TvRows
import dev.heyner.tvhome.data.model.WatchNextRow
import dev.heyner.tvhome.ui.home.ShelfState
import dev.heyner.tvhome.ui.home.shelfStateFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeTvReadTest {
    @Test
    fun alVolverReleeSiHuboCambiosOFalloLaUltimaLectura() {
        val ok = TvContentResult.Ok(emptyMap())
        assertEquals(false, shouldReloadOnReturn(dirty = false, last = ok))
        assertEquals(false, shouldReloadOnReturn(dirty = false, last = null))
        assertEquals(true, shouldReloadOnReturn(dirty = true, last = ok))
        assertEquals(true, shouldReloadOnReturn(dirty = false, last = TvContentResult.PermissionMissing))
        assertEquals(true, shouldReloadOnReturn(dirty = false, last = TvContentResult.Error("x")))
    }

    private val pkg = "com.example.app"
    private val wn = WatchNextRow(1, pkg, "Serie", 10, "https://img/1", null, "https://x/1")

    @Test
    fun allCursorsNullGivesErrorAndShelfMessage() {
        val r = readTvContent(true) { TvRows(null, null, null) }
        assertTrue(r is TvContentResult.Error)
        assertEquals(ShelfState.Error, shelfStateFor(pkg, r))
    }

    @Test
    fun oneNullCursorCountsAsEmpty() {
        val r = readTvContent(true) { TvRows(null, null, listOf(wn)) }
        r as TvContentResult.Ok
        assertEquals(listOf("Serie"), r.byPackage.getValue(pkg).sections.single().items.map { it.title })
        // Las tres vacías (no nulas) → Ok sin contenido → "Esta app no publica contenido".
        val empty = readTvContent(true) { TvRows(emptyList(), emptyList(), emptyList()) }
        assertEquals(ShelfState.Empty(pkg), shelfStateFor(pkg, empty))
    }

    @Test
    fun exceptionGivesErrorWithoutCrash() {
        val r = readTvContent(true) { throw IllegalStateException("provider murió") }
        assertTrue(r is TvContentResult.Error)
        assertTrue((r as TvContentResult.Error).reason.contains("provider murió"))
    }

    @Test
    fun securityExceptionOrNoPermissionGivesPermissionMissing() {
        assertEquals(TvContentResult.PermissionMissing, readTvContent(true) { throw SecurityException("no") })
        var called = false
        assertEquals(TvContentResult.PermissionMissing, readTvContent(false) { called = true; TvRows(null, null, null) })
        assertEquals(false, called)
    }

    @Test
    fun failedRefreshKeepsPreviousContent() {
        val ok = TvContentResult.Ok(mapOf(pkg to AppContent(pkg, emptyList())))
        val err = TvContentResult.Error("x")
        assertSame(ok, mergeTvResult(ok, err))
        assertSame(err, mergeTvResult(null, err))
        assertEquals(TvContentResult.PermissionMissing, mergeTvResult(ok, TvContentResult.PermissionMissing))
    }
}
