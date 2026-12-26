package dev.heyner.tvhome.ask

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class ClaudeClientTest {
    private fun failed(e: AskError) = AskResult.Failed(e)

    @Test
    fun laPeticionLlevaModeloYPreguntaEscapada() {
        val question = "¿Qué es \"Dune\"?\nDime"
        val json = JSONObject(requestBody(question, "sistema"))
        assertEquals("claude-haiku-5-5", json.getString("model"))
        assertEquals("sistema", json.getString("system"))
        assertEquals("low", json.getJSONObject("output_config").getString("effort"))
        val message = json.getJSONArray("messages").getJSONObject(0)
        assertEquals("user", message.getString("role"))
        assertEquals(question, message.getString("content"))
        // Haiku 5.5 rechaza los parámetros de muestreo.
        assertFalse(json.has("temperature"))
    }

    @Test
    fun ignoraElPensamientoYUneElTexto() {
        val body = """{"stop_reason":"end_turn","content":[{"type":"thinking","thinking":"","signature":"x"},
            {"type":"text","text":"Mira Heat"},{"type":"text","text":" (1995)."}]}"""
        assertEquals(AskResult.Answer("Mira Heat (1995)."), parseResponse(200, body))
    }

    @Test
    fun sinTextoEsFallo() {
        val body = """{"stop_reason":"max_tokens","content":[{"type":"thinking","thinking":""}]}"""
        assertEquals(failed(AskError.OTHER), parseResponse(200, body))
        assertEquals(failed(AskError.OTHER), parseResponse(200, "no es json"))
    }

    @Test
    fun rechazo() {
        assertEquals(failed(AskError.REFUSED), parseResponse(200, """{"stop_reason":"refusal","content":[]}"""))
    }

    @Test
    fun erroresHttp() {
        assertEquals(failed(AskError.BAD_KEY), parseResponse(401, "{}"))
        assertEquals(failed(AskError.BUSY), parseResponse(429, "{}"))
        assertEquals(failed(AskError.BUSY), parseResponse(529, "<html>"))
        assertEquals(failed(AskError.OTHER), parseResponse(400, """{"error":{"message":"otra cosa"}}"""))
        assertEquals(
            failed(AskError.NO_CREDIT),
            parseResponse(400, """{"error":{"message":"Your credit balance is too low"}}"""),
        )
    }

    @Test
    fun limpiaLaClavePegada() {
        val fake = "sk-ant-" + "ejemplo-de-prueba"
        assertEquals(fake, cleanApiKey("  $fake\n"))
        assertNull(cleanApiKey(""))
        assertNull(cleanApiKey("otra-cosa"))
        assertNull(cleanApiKey(fake + "ñ"))
    }
}
