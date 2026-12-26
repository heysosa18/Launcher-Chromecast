package dev.heyner.tvhome.ask

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TmdbTest {
    private val results = JSONArray(
        """[{"id":1,"title":"Heat","release_date":"2013-06-27","overview":"","poster_path":null},
            {"id":949,"title":"Fuego contra fuego","release_date":"1995-12-15","overview":"Policías","poster_path":"/a.jpg"}]""",
    )

    private fun pick(year: Int?) = pickResult(results, TitleQuery("Heat", year, series = false))

    @Test
    fun eligePorAnio() {
        assertEquals("movie:949", pick(1995)?.id)
        assertEquals("movie:949", pick(1996)?.id)
        assertEquals("movie:1", pick(null)?.id)
        assertEquals("movie:1", pick(1950)?.id)
        assertNull(pickResult(JSONArray(), TitleQuery("x", null, series = false)))
    }

    @Test
    fun posterNuloNoEsTexto() {
        assertNull(pick(null)?.posterUrl)
        assertEquals("https://image.tmdb.org/t/p/w185/a.jpg", pick(1995)?.posterUrl)
    }

    @Test
    fun lasSeriesUsanSusCampos() {
        val tv = JSONArray("""[{"id":1396,"name":"Breaking Bad","first_air_date":"2008-01-20","poster_path":null}]""")
        val found = pickResult(tv, TitleQuery("Breaking Bad", 2008, series = true))!!
        assertEquals("tv:1396" to "Breaking Bad", found.id to found.title)
        assertEquals(2008, found.year)
    }

    @Test
    fun plataformasSoloDelPais() {
        val body = JSONObject(
            """{"results":{"CO":{"flatrate":[{"provider_name":"Netflix"}],"ads":[{"provider_name":"Netflix"}],
                "rent":[{"provider_name":"Apple TV"}],"buy":[{"provider_name":"Apple TV"}]},
                "US":{"flatrate":[{"provider_name":"Hulu"}]}}}""",
        )
        val title = withProviders(pick(1995)!!, body, "CO")
        assertEquals(listOf("Netflix"), title.streaming)
        assertEquals(listOf("Apple TV"), title.paid)
        assertEquals(emptyList<String>(), withProviders(pick(1995)!!, body, "AR").streaming)
    }

    @Test
    fun emparejaPlataformaYApp() {
        val apps = listOf("Netflix", "Prime Video", "Disney+", "HBO Max", "TV", "Descargador").map { WatchApp(it, it) }
        fun app(vararg providers: String) = matchApp(providers.toList(), apps)?.label
        assertEquals("Netflix", app("Netflix Standard with Ads"))
        assertEquals("Prime Video", app("Amazon Prime Video"))
        assertEquals("Disney+", app("Disney Plus"))
        assertEquals("Prime Video", app("HBO Max Amazon Channel"))
        assertEquals("HBO Max", app("HBO Max"))
        assertEquals("Disney+", app("MUBI", "Disney Plus"))
        assertNull(app("Apple TV Plus"))
        assertNull(app())
    }
}
