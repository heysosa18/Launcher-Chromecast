package dev.heyner.tvhome.ask

import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClaudeClientTest {
    private val heat = FoundTitle("movie:949", "Heat", 1995, "", null, streaming = listOf("Netflix"))

    private suspend fun plain(status: Int, body: String) = askClaude("hola", "s", null) { ApiReply(status, body) }

    private fun final(answer: String, vararg ids: String): String {
        val text = JSONObject().put("answer", answer).put("ids", JSONArray(ids.toList())).toString()
        return JSONObject().put("stop_reason", "end_turn")
            .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", text))).toString()
    }

    private val toolCall = """{"stop_reason":"tool_use","content":[{"type":"thinking","thinking":"","signature":"firma"},
        {"type":"tool_use","id":"t1","name":"buscar_titulos","input":{"titulos":[{"titulo":"Heat","anio":1995,"es_serie":false}]}}]}"""

    @Test
    fun peticionSinCatalogo() {
        val question = "¿Qué es \"Dune\"?\nDime"
        val json = JSONObject(requestBody(JSONArray().put(userMessage(question)), "sistema", catalog = false))
        assertEquals("claude-haiku-5-5", json.getString("model"))
        assertEquals("low", json.getJSONObject("output_config").getString("effort"))
        assertEquals(question, json.getJSONArray("messages").getJSONObject(0).getString("content"))
        // Haiku 5.5 rechaza los parámetros de muestreo.
        assertFalse(json.has("temperature"))
        assertFalse(json.has("tools"))
        assertFalse(json.getJSONObject("output_config").has("format"))
    }

    @Test
    fun ignoraElPensamientoYUneElTexto() = runTest {
        val body = """{"stop_reason":"end_turn","content":[{"type":"thinking","thinking":"","signature":"x"},
            {"type":"text","text":"Mira Heat"},{"type":"text","text":" (1995)."}]}"""
        assertEquals(AskResult.Answer("Mira Heat (1995)."), plain(200, body))
    }

    @Test
    fun fallos() = runTest {
        suspend fun reason(status: Int, body: String) = (plain(status, body) as AskResult.Failed).reason
        assertEquals(AskError.OTHER, reason(200, """{"stop_reason":"max_tokens","content":[{"type":"thinking"}]}"""))
        assertEquals(AskError.OTHER, reason(200, "no es json"))
        assertEquals(AskError.REFUSED, reason(200, """{"stop_reason":"refusal","content":[]}"""))
        assertEquals(AskError.BAD_KEY, reason(401, "{}"))
        assertEquals(AskError.BUSY, reason(429, "{}"))
        assertEquals(AskError.BUSY, reason(529, "<html>"))
        assertEquals(AskError.OTHER, reason(400, """{"error":{"message":"otra cosa"}}"""))
        assertEquals(AskError.NO_CREDIT, reason(400, """{"error":{"message":"Your credit balance is too low"}}"""))
        assertEquals(400, (plain(400, "{}") as AskResult.Failed).status)
    }

    @Test
    fun consultaElCatalogoYMuestraSoloLoEncontrado() = runTest {
        val sent = mutableListOf<JSONObject>()
        val replies = ArrayDeque(listOf(toolCall, final("Mira Heat.", "movie:949", "movie:0", "movie:949")))
        var asked: List<TitleQuery>? = null
        val result = askClaude("algo de policías", "s", { asked = it; listOf(heat) }) {
            sent += JSONObject(it)
            ApiReply(200, replies.removeFirst())
        }
        assertEquals(AskResult.Answer("Mira Heat.", listOf(heat)), result)
        assertEquals(listOf(TitleQuery("Heat", 1995, series = false)), asked)
        val messages = sent[1].getJSONArray("messages")
        assertEquals(3, messages.length())
        // El turno de Claude vuelve intacto, con su pensamiento, y el resultado lleva el id de la llamada.
        assertEquals("firma", messages.getJSONObject(1).getJSONArray("content").getJSONObject(0).getString("signature"))
        val toolResult = messages.getJSONObject(2).getJSONArray("content").getJSONObject(0)
        assertEquals("t1", toolResult.getString("tool_use_id"))
        assertTrue(toolResult.getString("content").contains("Netflix"))
    }

    @Test
    fun siFallaElCatalogoRespondeYAvisa() = runTest {
        val replies = ArrayDeque(listOf(toolCall, final("Heat, creo que en Netflix.")))
        val result = askClaude("x", "s", { throw CatalogException(badKey = true) }) { ApiReply(200, replies.removeFirst()) }
        assertEquals(true, (result as AskResult.Answer).catalogError?.badKey)
    }

    @Test
    fun noBuscaSinFin() = runTest {
        val sent = mutableListOf<JSONObject>()
        val result = askClaude("x", "s", { listOf(heat) }) { sent += JSONObject(it); ApiReply(200, toolCall) }
        assertEquals(AskResult.Failed(AskError.OTHER), result)
        assertEquals(4, sent.size)
        assertFalse(sent.first().has("tool_choice"))
        assertEquals("none", sent.last().getJSONObject("tool_choice").getString("type"))
    }

    @Test
    fun formatoDeLasClaves() {
        val fake = "sk-ant-" + "ejemplo-de-prueba"
        assertEquals(fake, KeyKind.CLAUDE.clean("  $fake\n"))
        assertNull(KeyKind.CLAUDE.clean(fake + "ñ"))
        assertNull(KeyKind.CLAUDE.clean(""))
        val short = "0a".repeat(16)
        assertEquals(short, KeyKind.TMDB.clean("$short "))
        assertNotNull(KeyKind.TMDB.clean("eyJ" + "a.b.c"))
        assertNull(KeyKind.TMDB.clean(fake))
        assertNull(KeyKind.CLAUDE.clean(short))
    }
}
