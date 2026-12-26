package dev.heyner.tvhome.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsTest {

    // Inicio con foto (decisión del usuario): apps de 72 dp y pósters de 110 dp.
    @Test
    fun porDefectoEsElInicioConFoto() {
        val s = HomeSettings()
        assertEquals(128, s.dockSize.widthDp)
        assertEquals(72, s.dockSize.heightDp)
        assertEquals(110, s.posterHeight.dp)
        assertEquals(1.08f, s.focusScale.factor, 0f)
        assertEquals(ClockMode.SYSTEM, s.clockMode)
        assertEquals(BackdropMode.PHOTO, s.backdropMode)
        assertEquals(0.65f, s.backdropIntensity.topFactor, 0f)
        assertEquals(0.35f, s.backdropIntensity.midFactor, 0f)
        assertTrue(s.showContinueWatching)
        assertTrue(s.showRecommendations)
        assertEquals(HomeLongPressAction.SYSTEM_SETTINGS, s.homeLongPress)
    }

    @Test
    fun sinNadaGuardadoDaLosValoresPorDefecto() {
        assertEquals(HomeSettings(), HomeSettings.fromMap(emptyMap()))
    }

    @Test
    fun valorDesconocidoOCorruptoCaeAlDefectoSinTocarLosDemas() {
        val raw = mapOf(
            "dock_size" to "gigante",       // desconocido
            "poster_height" to "",          // vacío
            "focus_scale" to "STRONG",      // mayúsculas: las claves son exactas
            "clock_mode" to "h24",          // válido
            "show_continue_watching" to "quizá",
            "show_recommendations" to "false", // válido
            "otra_clave" to "lo que sea",   // clave ajena: se ignora
        )
        val s = HomeSettings.fromMap(raw)
        val d = HomeSettings()
        assertEquals(d.dockSize, s.dockSize)
        assertEquals(d.posterHeight, s.posterHeight)
        assertEquals(d.focusScale, s.focusScale)
        assertEquals(d.showContinueWatching, s.showContinueWatching)
        assertEquals(ClockMode.H24, s.clockMode)
        assertEquals(false, s.showRecommendations)
    }

    @Test
    fun idaYVueltaConservaTodo() {
        val s = HomeSettings(
            dockSize = DockSize.LARGE,
            posterHeight = PosterHeight.SMALL,
            focusScale = FocusScale.NONE,
            clockMode = ClockMode.HIDDEN,
            backdropMode = BackdropMode.BLACK,
            photoRotation = PhotoRotation.H12,
            backdropIntensity = BackdropIntensity.STRONG,
            showContinueWatching = false,
            continueLocalOnly = false,
            showRecommendations = false,
            homeLongPress = HomeLongPressAction.NOTHING,
            font = AppFont.FIGTREE,
            showAppName = true,
            showDate = false,
            claudeVoice = ClaudeVoice.KORE,
        )
        assertEquals(s, HomeSettings.fromMap(s.toMap()))
    }

    // Las cadenas guardadas son el formato en disco: renombrar un enum no debe cambiarlas.
    @Test
    fun clavesYValoresGuardadosSonEstables() {
        assertEquals(
            mapOf(
                "dock_size" to "small",
                "poster_height" to "mini",
                "focus_scale" to "normal",
                "clock_mode" to "system",
                "backdrop_mode" to "photo",
                "photo_rotation" to "h3",
                "backdrop_intensity" to "normal",
                "show_continue_watching" to "true",
                "continue_local_only" to "true",
                "show_recommendations" to "true",
                "home_long_press" to "system_settings",
                "font" to "lexend",
                "show_app_name" to "false",
                "show_date" to "true",
                "claude_voice" to "aoede",
            ),
            HomeSettings().toMap(),
        )
    }

    @Test
    fun opcionesEnOrdenDeMenorAMayor() {
        assertEquals(listOf(128, 160, 192), DockSize.entries.map { it.widthDp })
        assertEquals(listOf(110, 140, 170, 200), PosterHeight.entries.map { it.dp })
        assertEquals(listOf(1.00f, 1.05f, 1.08f, 1.12f), FocusScale.entries.map { it.factor })
    }

    // Excepción a "nada cambia": la fuente por defecto de 1.2.0 es Lexend (decisión del usuario).
    @Test
    fun fuentePorDefecto() {
        assertEquals(AppFont.LEXEND, HomeSettings().font)
    }

    @Test
    fun fuenteDesconocidaVuelveAlDefecto() {
        assertEquals(HomeSettings().font, HomeSettings.fromMap(mapOf("font" to "comic")).font)
    }

    @Test
    fun nombreDeLaAppSePuedeEncender() {
        assertEquals(false, HomeSettings().showAppName)
        assertTrue(HomeSettings.fromMap(mapOf("show_app_name" to "true")).showAppName)
    }

    @Test
    fun fechaSePuedeApagar() {
        assertTrue(HomeSettings().showDate)
        assertEquals(false, HomeSettings.fromMap(mapOf("show_date" to "false")).showDate)
        assertTrue(HomeSettings.fromMap(mapOf("show_date" to "quizá")).showDate)
    }

    // Lo guardado por 1.2.1 no se pisa con los valores de fábrica nuevos.
    @Test
    fun losAjustesDe121SeConservan() {
        val s = HomeSettings.fromMap(
            mapOf("dock_size" to "normal", "poster_height" to "normal", "backdrop_mode" to "app_color", "show_date" to "false"),
        )
        assertEquals(DockSize.NORMAL, s.dockSize)
        assertEquals(PosterHeight.NORMAL, s.posterHeight)
        assertEquals(BackdropMode.APP_COLOR, s.backdropMode)
        assertEquals(false, s.showDate)
    }

    // [label] va en el nombre de la voz de la API: solo voces femeninas (decisión del usuario).
    @Test
    fun vocesDeClaude() {
        assertEquals(14, ClaudeVoice.entries.size)
        assertTrue(ClaudeVoice.entries.all { it.key == it.label.lowercase() })
    }

    @Test
    fun clavesDeFuenteEstables() {
        assertEquals(listOf("system", "lexend", "outfit", "nunito", "figtree", "atkinson"), AppFont.entries.map { it.key })
    }
}
