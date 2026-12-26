package dev.heyner.tvhome.ask

import java.io.IOException
import java.text.Normalizer
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runInterruptible
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

// Catálogos: datos de títulos y de dónde verlos (TMDB, con disponibilidad de JustWatch).

/** Título que pide Claude. [year] es null si no lo sabe. */
data class TitleQuery(val title: String, val year: Int?, val series: Boolean)

/** App instalada donde se puede ver un título. */
data class WatchApp(val packageName: String, val label: String)

/** [id] es `movie:949` o `tv:1396`. [streaming] son suscripción o gratis; [paid], alquiler o compra. */
data class FoundTitle(
    val id: String,
    val title: String,
    val year: Int?,
    val overview: String,
    val posterUrl: String?,
    val streaming: List<String> = emptyList(),
    val paid: List<String> = emptyList(),
    val app: WatchApp? = null,
)

fun interface TitleLookup {
    /** Lanza [CatalogException] si TMDB rechaza la clave o no responde. */
    suspend fun find(queries: List<TitleQuery>): List<FoundTitle>
}

class CatalogException(val badKey: Boolean) : IOException(if (badKey) "clave rechazada" else "sin respuesta")

/** De los resultados de búsqueda, el del año pedido (±1: los estrenos varían por país) o, si no, el primero. */
fun pickResult(results: JSONArray, query: TitleQuery): FoundTitle? {
    val all = (0 until results.length()).mapNotNull { results.optJSONObject(it) }.map { toTitle(it, query.series) }
    if (query.year == null) return all.firstOrNull()
    return all.firstOrNull { it.year == query.year }
        ?: all.firstOrNull { it.year != null && abs(it.year - query.year) <= 1 }
        ?: all.firstOrNull()
}

private fun toTitle(o: JSONObject, series: Boolean) = FoundTitle(
    id = (if (series) "tv:" else "movie:") + o.optInt("id"),
    title = o.optString(if (series) "name" else "title"),
    year = o.optString(if (series) "first_air_date" else "release_date").take(4).toIntOrNull(),
    overview = o.optString("overview"),
    // optString devolvería "null" para un valor nulo.
    posterUrl = if (o.isNull("poster_path")) null else "https://image.tmdb.org/t/p/w185" + o.getString("poster_path"),
)

/** Añade a [title] dónde verlo en [country] (código de dos letras). */
fun withProviders(title: FoundTitle, body: JSONObject, country: String): FoundTitle {
    val here = body.optJSONObject("results")?.optJSONObject(country) ?: return title
    fun names(vararg kinds: String) = kinds.flatMap { kind ->
        val list = here.optJSONArray(kind) ?: JSONArray()
        (0 until list.length()).mapNotNull { list.optJSONObject(it)?.optString("provider_name") }
    }.filter { it.isNotBlank() }.distinct()
    return title.copy(streaming = names("flatrate", "free", "ads"), paid = names("rent", "buy"))
}

/**
 * App instalada para el primero de [providers] que tenga una. Compara nombres sin signos ("Disney+" =
 * "Disney Plus"). Un canal contratado dentro de Amazon se ve en Prime Video, no en la app del canal.
 */
fun matchApp(providers: List<String>, installed: List<WatchApp>): WatchApp? =
    providers.firstNotNullOfOrNull { provider ->
        val name = normalize(provider)
        val target = if ("amazonchannel" in name) "primevideo" else name
        installed
            .filter { app -> normalize(app.label).let { it == target || (it.length >= 4 && it in target) } }
            .maxByOrNull { normalize(it.label).length }
    }

private fun normalize(s: String): String =
    Normalizer.normalize(s.lowercase().replace("+", "plus"), Normalizer.Form.NFD).filter { it in 'a'..'z' || it in '0'..'9' }

/** [auth]: clave corta (v3) o token de lectura (v4); los dos sirven. */
class TmdbClient(
    private val http: OkHttpClient,
    private val auth: String,
    private val country: String,
    private val language: String,
) : TitleLookup {
    override suspend fun find(queries: List<TitleQuery>): List<FoundTitle> = coroutineScope {
        queries.map { async { findOne(it) } }.awaitAll().filterNotNull().distinctBy { it.id }
    }

    private suspend fun findOne(query: TitleQuery): FoundTitle? {
        val kind = if (query.series) "tv" else "movie"
        val search = get("search/$kind") {
            addQueryParameter("query", query.title)
            addQueryParameter("language", language)
        }
        val found = pickResult(search.optJSONArray("results") ?: JSONArray(), query) ?: return null
        return withProviders(found, get("$kind/${found.id.substringAfter(':')}/watch/providers"), country)
    }

    private suspend fun get(path: String, params: HttpUrl.Builder.() -> Unit = {}): JSONObject {
        val isToken = auth.startsWith("eyJ")
        val url = "https://api.themoviedb.org/3/$path".toHttpUrl().newBuilder().apply(params)
        if (!isToken) url.addQueryParameter("api_key", auth)
        val request = Request.Builder().url(url.build())
        if (isToken) request.header("Authorization", "Bearer $auth")
        return try {
            runInterruptible(Dispatchers.IO) {
                http.newCall(request.build()).execute().use {
                    if (it.code == 401) throw CatalogException(badKey = true)
                    if (!it.isSuccessful) throw CatalogException(badKey = false)
                    JSONObject(it.body?.string().orEmpty())
                }
            }
        } catch (e: CatalogException) {
            throw e
        } catch (e: IOException) {
            throw CatalogException(badKey = false)
        } catch (e: JSONException) {
            throw CatalogException(badKey = false)
        }
    }
}
