package dev.heyner.tvhome.ask

import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationTest {
    private var time = 0L
    private val thread = Conversation { time }
    private val heat = FoundTitle("movie:949", "Heat", 1995, "", null, streaming = listOf("Netflix"))

    private fun reply(text: String) = ApiReply(
        200,
        JSONObject().put("stop_reason", "end_turn")
            .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", text))).toString(),
    )

    @Test
    fun conservaLasUltimasCinco() {
        (1..6).forEach { thread.add(Exchange("p$it", "r$it")) }
        assertEquals(listOf("p2", "p3", "p4", "p5", "p6"), thread.recent().map { it.question })
        thread.clear()
        assertTrue(thread.recent().isEmpty())
    }

    @Test
    fun caducaDiezMinutosDespuesDeLaUltimaRespuesta() {
        thread.add(Exchange("a", "1"))
        time = 9 * 60_000L
        thread.add(Exchange("b", "2"))
        time = 18 * 60_000L
        assertEquals(2, thread.recent().size)
        time = 19 * 60_000L
        assertTrue(thread.recent().isEmpty())
    }

    @Test
    fun laPreguntaNuevaLlevaElHilo() = runTest {
        var sent = JSONObject()
        askClaude("¿y quién la dirige?", "s", null, listOf(Exchange("¿de qué trata Heat?", "De un robo."))) {
            sent = JSONObject(it)
            reply("Michael Mann.")
        }
        val messages = sent.getJSONArray("messages")
        assertEquals(listOf("user", "assistant", "user"), (0..2).map { messages.getJSONObject(it).getString("role") })
        assertEquals("De un robo.", messages.getJSONObject(1).getString("content"))
        assertEquals("¿y quién la dirige?", messages.getJSONObject(2).getString("content"))
    }

    @Test
    fun losTitulosAnterioresSePuedenVolverAMostrar() = runTest {
        var sent = JSONObject()
        val history = listOf(Exchange("recomiéndame algo", "Mira Heat.", listOf(heat)))
        val result = askClaude("¿dónde está?", "s", { emptyList() }, history) {
            sent = JSONObject(it)
            reply("""{"answer":"En Netflix.","ids":["movie:949"]}""")
        }
        assertEquals(AskResult.Answer("En Netflix.", listOf(heat)), result)
        val messages = sent.getJSONArray("messages")
        // La respuesta anterior va con el mismo formato que se le pide.
        assertEquals("Mira Heat.", JSONObject(messages.getJSONObject(1).getString("content")).getString("answer"))
        val last = messages.getJSONObject(2).getJSONArray("content")
        assertTrue(last.getJSONObject(0).getString("text").contains("Netflix"))
        assertEquals("¿dónde está?", last.getJSONObject(1).getString("text"))
    }
}
