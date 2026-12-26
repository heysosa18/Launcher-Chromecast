package dev.heyner.tvhome.ask

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceLevelTest {
    @Test
    fun nivelDeVozEntreCeroYUno() {
        assertEquals(0f, voiceLevel(-20f), 0f)
        assertEquals(0f, voiceLevel(-2f), 0f)
        assertEquals(0.5f, voiceLevel(4f), 0.001f)
        assertEquals(1f, voiceLevel(30f), 0f)
    }
}
