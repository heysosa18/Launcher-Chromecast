package dev.heyner.tvhome.data

import dev.heyner.tvhome.data.model.ContentItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalWatchTest {
    private fun item(pkg: String, id: String, at: Long) =
        ContentItem(id, pkg, "T$id", null, "intent:$id", null, lastEngagementMillis = at)

    private val local = addSession(LocalWatch(), WatchSession("a", 1_000, 2_000))

    @Test
    fun soloCuentaConSuAppAbiertaAqui() {
        assertTrue(watchedHere(local, item("a", "1", 1_500)))
        assertTrue(watchedHere(local, item("a", "1", 2_000 + SESSION_GRACE_MS)))
        assertFalse(watchedHere(local, item("a", "1", 999)))
        assertFalse(watchedHere(local, item("a", "1", 2_001 + SESSION_GRACE_MS)))
        assertFalse(watchedHere(local, item("b", "1", 1_500)))
        assertFalse(watchedHere(local, item("a", "1", 0)))
        assertFalse(watchedHere(LocalWatch(), item("a", "1", 1_500)))
    }

    @Test
    fun loReconocidoSigueAunqueSeContinueEnOtroDispositivo() {
        val seen = confirmSeen(local, listOf(item("a", "1", 1_500), item("a", "2", 500)), ResumePrefs())
        assertTrue(watchedHere(seen, item("a", "1", 900_000)))
        assertFalse(watchedHere(seen, item("a", "2", 900_000)))
    }

    @Test
    fun loQuitadoSoloVuelveSiSeVeAqui() {
        val watched = item("a", "1", 1_500)
        val seen = confirmSeen(local, listOf(watched), ResumePrefs())
        val prefs = dismiss(ResumePrefs(), watched, listOf(watched))
        val after = confirmSeen(seen, listOf(watched), prefs)
        assertEquals(emptyMap<String, Long>(), after.seen)

        val elsewhere = watched.copy(lastEngagementMillis = 900_000)
        assertFalse(watchedHere(confirmSeen(after, listOf(elsewhere), prefs), elsewhere))
        // Aunque no se haya leído TvProvider entre quitarlo y verlo fuera.
        assertFalse(watchedHere(confirmSeen(seen, listOf(elsewhere), prefs), elsewhere))

        val again = addSession(after, WatchSession("a", 899_000, 901_000))
        val back = confirmSeen(again, listOf(elsewhere), prefs)
        assertTrue(watchedHere(back, elsewhere))
        // Vista otra vez aquí, sigue contando aunque se continúe fuera.
        val later = elsewhere.copy(lastEngagementMillis = 5_000_000)
        assertTrue(watchedHere(confirmSeen(back, listOf(later), prefs), later))
    }

    @Test
    fun sinNovedadesNoCambia() {
        val seen = confirmSeen(local, listOf(item("a", "1", 1_500)), ResumePrefs())
        assertEquals(seen, confirmSeen(seen, emptyList(), ResumePrefs()))
        assertEquals(local, addSession(local, WatchSession("a", 5_000, 4_000)))
    }

    @Test
    fun tieneUnMaximo() {
        val many = (1L..MAX_SESSIONS + 5).fold(LocalWatch()) { l, i -> addSession(l, WatchSession("a", i * 10, i * 10 + 1)) }
        assertEquals(MAX_SESSIONS, many.sessions.size)
        assertEquals((MAX_SESSIONS + 5) * 10L, many.sessions.last().start)
    }

    @Test
    fun sesionesIdaYVuelta() {
        val s = listOf(WatchSession("a", 1, 2), WatchSession("b", 3, 4))
        assertEquals(s, decodeSessions(encodeSessions(s)))
        assertEquals(emptyList<WatchSession>(), decodeSessions(setOf("", "1|2", "x|2|a", "1|2|")))
    }
}
