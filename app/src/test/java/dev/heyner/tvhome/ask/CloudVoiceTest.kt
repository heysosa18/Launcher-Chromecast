package dev.heyner.tvhome.ask

import java.util.Locale
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CloudVoiceTest {
    @Test
    fun peticionConVozDelIdioma() {
        val json = JSONObject(voiceRequest("Hola \"mundo\"", voiceLanguage(Locale("es", "CO")), "Kore"))
        assertEquals("Hola \"mundo\"", json.getJSONObject("input").getString("text"))
        assertEquals("es-US", json.getJSONObject("voice").getString("languageCode"))
        assertEquals("es-US-Chirp3-HD-Kore", json.getJSONObject("voice").getString("name"))
        assertEquals("es-ES", voiceLanguage(Locale("es", "ES")))
    }

    @Test
    fun respuestaConYSinAudio() {
        assertArrayEquals("abc".toByteArray(), parseVoice("""{"audioContent":"YWJj"}"""))
        assertNull(parseVoice("{}"))
        assertNull(parseVoice("no es json"))
    }

    @Test
    fun topeMensual() {
        val full = VoiceUsage("2026-12", VOICE_MONTHLY_LIMIT - 10)
        assertEquals(VoiceUsage("2026-12", VOICE_MONTHLY_LIMIT), addUsage(full, "2026-12", 10))
        assertNull(addUsage(full, "2026-12", 11))
        assertEquals(VoiceUsage("2027-01", 11), addUsage(full, "2027-01", 11))
    }

    @Test
    fun formatoDeLaClaveDeVoz() {
        val fake = "AI" + "za" + "x".repeat(35)
        assertEquals(fake, KeyKind.VOICE.clean(" $fake\n"))
        assertNotNull(KeyKind.VOICE.clean("AQ" + "." + "x".repeat(40)))
        assertNull(KeyKind.VOICE.clean("$fake;ls"))
        assertNull(KeyKind.TMDB.clean(fake))
    }
}
