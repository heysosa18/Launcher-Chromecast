package dev.heyner.tvhome.ask

import android.util.Log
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
    /** [titles] son los que se muestran con póster. [catalogError]: se respondió sin poder consultar TMDB. */
    data class Answer(
        val text: String,
        val titles: List<FoundTitle> = emptyList(),
        val catalogError: CatalogException? = null,
    ) : AskResult

    /** [status] es el código HTTP, si lo hubo. */
    data class Failed(val reason: AskError, val status: Int? = null) : AskResult
}

enum class AskError { BAD_KEY, NO_CREDIT, BUSY, NETWORK, REFUSED, OTHER }

const val CLAUDE_MODEL = "claude-haiku-5-5"
const val LOOKUP_TOOL = "buscar_titulos"

/** Incluye lo que el modelo piensa además de la respuesta, por eso sobra sitio. */
private const val MAX_TOKENS = 4_000

/** Peticiones por pregunta: en la última ya no puede volver a buscar. */
private const val MAX_ROUNDS = 4
private const val MAX_QUERIES = 8
private const val MAX_CARDS = 3

/** Instrucciones fijas. [today] y [country] sitúan la respuesta; [catalog]: hay clave de TMDB. */
fun systemPrompt(today: String, country: String, catalog: Boolean): String {
    val availability = if (catalog) {
        """
        Antes de recomendar títulos o de decir dónde se ve algo, consulta $LOOKUP_TOOL: da la disponibilidad actual en $country. No la digas de memoria.
        Para recomendar, busca de una vez entre 5 y 8 candidatos y elige como máximo $MAX_CARDS, primero los que tengan en_tus_apps en true. Si no aparece en ninguna plataforma, dilo.
        En answer va la respuesta, con menos de 45 palabras. En ids van los id de los títulos de los que hablas, en el mismo orden; se muestran con póster y plataforma, así que no repitas la sinopsis. Si la pregunta no es de películas ni series, deja ids vacío.
        """
    } else {
        """
        Responde con menos de 70 palabras. Si recomiendas títulos, da como máximo $MAX_CARDS.
        No puedes consultar catálogos ni internet. Los catálogos cambian: si dices en qué plataforma está un título, aclara que puede haber cambiado, y si no lo sabes, dilo.
        """
    }
    return """
        Respondes preguntas hechas por voz desde un televisor. Muchas son sobre películas y series: qué ver, de qué trata algo o dónde está.
        La respuesta se muestra y además se lee en voz alta: responde en español, con frases naturales al oído, sin Markdown, listas, emojis ni símbolos.
        La pregunta viene de un reconocimiento de voz y puede traer palabras mal transcritas: interpreta lo más probable.
        Si la pregunta sigue la conversación anterior, responde en ese contexto; si cambia de tema, no lo mezcles.
        $availability
        Fecha de hoy: $today. País: $country.
    """.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
}

private fun schemaObject(vararg properties: Pair<String, JSONObject>): JSONObject = JSONObject()
    .put("type", "object")
    .put("properties", JSONObject().apply { properties.forEach { (name, schema) -> put(name, schema) } })
    .put("required", JSONArray(properties.map { it.first }))
    .put("additionalProperties", false)

private fun type(name: String) = JSONObject().put("type", name)

private fun listSchema(items: JSONObject) = type("array").put("items", items)

private fun lookupTool(): JSONObject = JSONObject()
    .put("name", LOOKUP_TOOL)
    .put(
        "description",
        "Busca películas y series por nombre y devuelve su id, año, sinopsis y en qué plataformas se ven ahora en el país " +
            "del usuario. suscripcion incluye también las gratuitas. en_tus_apps indica si el usuario tiene instalada una " +
            "app donde verlo. Acepta hasta $MAX_QUERIES títulos por llamada: pídelos todos juntos.",
    )
    .put("strict", true)
    .put(
        "input_schema",
        schemaObject(
            "titulos" to listSchema(
                schemaObject(
                    "titulo" to type("string").put("description", "Título original o en español, sin el año"),
                    "anio" to type("integer").put("description", "Año de estreno; 0 si no lo sabes"),
                    "es_serie" to type("boolean"),
                ),
            ),
        ),
    )

fun requestBody(messages: JSONArray, system: String, catalog: Boolean, lastRound: Boolean = false): String {
    val output = JSONObject().put("effort", "low")
    val body = JSONObject()
        .put("model", CLAUDE_MODEL)
        .put("max_tokens", MAX_TOKENS)
        .put("system", system)
        .put("messages", messages)
    if (catalog) {
        val answer = schemaObject("answer" to type("string"), "ids" to listSchema(type("string")))
        output.put("format", JSONObject().put("type", "json_schema").put("schema", answer))
        body.put("tools", JSONArray().put(lookupTool()))
        if (lastRound) body.put("tool_choice", type("none"))
    }
    return body.put("output_config", output).toString()
}

fun userMessage(content: Any): JSONObject = JSONObject().put("role", "user").put("content", content)

private fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }

private fun parseJson(text: String): JSONObject? = try {
    JSONObject(text)
} catch (e: JSONException) {
    null
}

/** Lo que pide una llamada a [LOOKUP_TOOL]. */
fun parseQueries(input: JSONObject): List<TitleQuery> =
    (input.optJSONArray("titulos") ?: JSONArray()).objects()
        .map { TitleQuery(it.optString("titulo").trim(), it.optInt("anio").takeIf { y -> y > 0 }, it.optBoolean("es_serie")) }
        .filter { it.title.isNotEmpty() }
        .take(MAX_QUERIES)

private fun toolContent(titles: List<FoundTitle>): String = JSONArray(
    titles.map {
        JSONObject()
            .put("id", it.id)
            .put("titulo", it.title)
            .put("anio", it.year ?: JSONObject.NULL)
            .put("sinopsis", it.overview.take(200))
            .put("suscripcion", JSONArray(it.streaming))
            .put("alquiler_o_compra", JSONArray(it.paid))
            .put("en_tus_apps", it.app != null)
    },
).toString()

private fun errorFor(status: Int, error: JSONObject?): AskError = when {
    status == 401 || status == 403 -> AskError.BAD_KEY
    status == 402 || error?.optString("message").orEmpty().contains("credit balance", ignoreCase = true) -> AskError.NO_CREDIT
    status == 429 || status >= 500 -> AskError.BUSY
    else -> AskError.OTHER
}

private fun textBlock(text: String) = type("text").put("text", text)

/** El hilo anterior y la pregunta nueva, con los datos de los títulos ya mostrados ([known]). */
private fun conversation(history: List<Exchange>, question: String, known: Collection<FoundTitle>, structured: Boolean): JSONArray {
    val messages = JSONArray()
    for (turn in history) {
        val answer = if (structured) {
            JSONObject().put("answer", turn.answer).put("ids", JSONArray(turn.titles.map { it.id })).toString()
        } else {
            turn.answer
        }
        messages.put(userMessage(turn.question)).put(JSONObject().put("role", "assistant").put("content", answer))
    }
    if (known.isEmpty()) return messages.put(userMessage(question))
    val shown = textBlock("Datos del catálogo de los títulos ya mostrados: ${toolContent(known.toList())}")
    return messages.put(userMessage(JSONArray().put(shown).put(textBlock(question))))
}

/** Respuesta HTTP de la API. */
class ApiReply(val status: Int, val body: String)

/**
 * Una pregunta, una respuesta, siguiendo el hilo de [history]. Con [lookup], Claude puede consultar catálogos antes de contestar:
 * se le devuelven los títulos y se repite, hasta [MAX_ROUNDS] peticiones. [send] hace cada petición.
 */
suspend fun askClaude(
    question: String,
    system: String,
    lookup: TitleLookup?,
    history: List<Exchange> = emptyList(),
    onLookup: () -> Unit = {},
    send: suspend (String) -> ApiReply,
): AskResult {
    val known = LinkedHashMap<String, FoundTitle>()
    if (lookup != null) history.flatMap { it.titles }.associateByTo(known) { it.id }
    val messages = conversation(history, question, known.values, structured = lookup != null)
    var catalogError: CatalogException? = null
    for (round in 1..MAX_ROUNDS) {
        val reply = send(requestBody(messages, system, lookup != null, lastRound = round == MAX_ROUNDS))
        val json = parseJson(reply.body)
        if (reply.status != 200) return AskResult.Failed(errorFor(reply.status, json?.optJSONObject("error")), reply.status)
        val content = json?.optJSONArray("content") ?: return AskResult.Failed(AskError.OTHER)
        when (json.optString("stop_reason")) {
            "refusal" -> return AskResult.Failed(AskError.REFUSED)
            "tool_use" -> {
                if (lookup == null) return AskResult.Failed(AskError.OTHER)
                onLookup()
                val results = JSONArray()
                for (call in content.objects().filter { it.optString("type") == "tool_use" }) {
                    val result = JSONObject().put("type", "tool_result").put("tool_use_id", call.optString("id"))
                    try {
                        val found = lookup.find(parseQueries(call.optJSONObject("input") ?: JSONObject()))
                        found.associateByTo(known) { it.id }
                        result.put("content", toolContent(found))
                    } catch (e: CatalogException) {
                        catalogError = e
                        result.put("is_error", true)
                            .put("content", "El catálogo no responde. Contesta sin él y avisa de que la plataforma puede haber cambiado.")
                    }
                    results.put(result)
                }
                // El contenido vuelve tal cual, con sus bloques de pensamiento.
                messages.put(JSONObject().put("role", "assistant").put("content", content)).put(userMessage(results))
            }
            else -> return finalAnswer(content, lookup != null, known, catalogError)
        }
    }
    return AskResult.Failed(AskError.OTHER)
}

private fun finalAnswer(
    content: JSONArray,
    structured: Boolean,
    known: Map<String, FoundTitle>,
    catalogError: CatalogException?,
): AskResult {
    val text = content.objects().filter { it.optString("type") == "text" }.joinToString("") { it.optString("text") }.trim()
    if (!structured) return if (text.isEmpty()) AskResult.Failed(AskError.OTHER) else AskResult.Answer(text)
    val json = parseJson(text) ?: return AskResult.Failed(AskError.OTHER)
    val answer = json.optString("answer").trim()
    if (answer.isEmpty()) return AskResult.Failed(AskError.OTHER)
    val ids = json.optJSONArray("ids") ?: JSONArray()
    // Solo títulos que devolvió el catálogo: un id inventado se descarta.
    val titles = (0 until ids.length()).mapNotNull { known[ids.optString(it)] }.distinctBy { it.id }.take(MAX_CARDS)
    return AskResult.Answer(answer, titles, catalogError)
}

class ClaudeClient {
    val http: OkHttpClient = OkHttpClient.Builder()
        .callTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun ask(
        apiKey: String,
        question: String,
        system: String,
        lookup: TitleLookup?,
        history: List<Exchange>,
        onLookup: () -> Unit,
    ): AskResult =
        try {
            askClaude(question, system, lookup, history, onLookup) { body -> post(apiKey, body) }
        } catch (e: IOException) {
            AskResult.Failed(AskError.NETWORK)
        }

    private suspend fun post(apiKey: String, body: String): ApiReply = runInterruptible(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://api.anthropic.com/v1/messages")
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2026-10-21")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        http.newCall(request).execute().use {
            // Solo el código: el cuerpo puede llevar parte de la pregunta.
            if (!it.isSuccessful) Log.w("ClaudeClient", "La API respondió ${it.code}")
            ApiReply(it.code, it.body?.string().orEmpty())
        }
    }
}
