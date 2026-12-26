package dev.heyner.tvhome.ask

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Resultado de una pregunta. */
sealed interface AskResult {
    data class Answer(val text: String) : AskResult
    data class Failed(val reason: AskError) : AskResult
}

enum class AskError { BAD_KEY, NO_CREDIT, BUSY, NETWORK, REFUSED, OTHER }

const val CLAUDE_MODEL = "claude-haiku-5-5"

/** Incluye lo que el modelo piensa además de la respuesta, por eso sobra sitio. */
private const val MAX_TOKENS = 4_000

/** Instrucciones fijas. [today] y [country] sitúan la respuesta. */
fun systemPrompt(today: String, country: String): String =
    """
    Respondes preguntas hechas por voz desde un televisor. Muchas son sobre películas y series: qué ver, de qué trata algo o dónde está.
    Responde en español, en texto plano sin Markdown, con menos de 90 palabras. Si recomiendas títulos, da como máximo tres, uno por línea, con el año y una frase.
    La pregunta viene de un reconocimiento de voz y puede traer palabras mal transcritas: interpreta lo más probable.
    No puedes consultar catálogos ni internet. Los catálogos cambian: si dices en qué plataforma está un título, aclara que puede haber cambiado, y si no lo sabes, dilo.
    Fecha de hoy: $today. País: $country.
    """.trimIndent()

fun requestBody(question: String, system: String): String = JSONObject()
    .put("model", CLAUDE_MODEL)
    .put("max_tokens", MAX_TOKENS)
    .put("system", system)
    .put("output_config", JSONObject().put("effort", "low"))
    .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", question)))
    .toString()

/** Traduce la respuesta HTTP de la API. Los bloques que no son de texto (p. ej. `thinking`) se ignoran. */
fun parseResponse(status: Int, body: String): AskResult {
    val json = try {
        JSONObject(body)
    } catch (e: JSONException) {
        JSONObject()
    }
    if (status != 200) return AskResult.Failed(errorFor(status, json.optJSONObject("error")))
    if (json.optString("stop_reason") == "refusal") return AskResult.Failed(AskError.REFUSED)
    val content = json.optJSONArray("content") ?: JSONArray()
    val text = (0 until content.length())
        .mapNotNull { content.optJSONObject(it) }
        .filter { it.optString("type") == "text" }
        .joinToString("") { it.optString("text") }
        .trim()
    return if (text.isEmpty()) AskResult.Failed(AskError.OTHER) else AskResult.Answer(text)
}

private fun errorFor(status: Int, error: JSONObject?): AskError = when {
    status == 401 || status == 403 -> AskError.BAD_KEY
    status == 402 || error?.optString("message").orEmpty().contains("credit balance", ignoreCase = true) -> AskError.NO_CREDIT
    status == 429 || status >= 500 -> AskError.BUSY
    else -> AskError.OTHER
}

/** Una pregunta, una respuesta: no guarda conversación. */
class ClaudeClient {
    private val http = OkHttpClient.Builder()
        .callTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun ask(apiKey: String, question: String, system: String): AskResult = try {
        runInterruptible(Dispatchers.IO) {
            val request = Request.Builder()
                .url("https://api.anthropic.com/v1/messages")
                .header("x-api-key", apiKey)
                .header("anthropic-version", "2026-10-21")
                .post(requestBody(question, system).toRequestBody("application/json".toMediaType()))
                .build()
            http.newCall(request).execute().use { parseResponse(it.code, it.body?.string().orEmpty()) }
        }
    } catch (e: IOException) {
        AskResult.Failed(AskError.NETWORK)
    }
}
