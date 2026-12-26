package dev.heyner.tvhome.ui.home

import dev.heyner.tvhome.data.BackdropIntensity
import dev.heyner.tvhome.data.BackdropMode
import dev.heyner.tvhome.data.ClockMode
import dev.heyner.tvhome.data.DockSize
import dev.heyner.tvhome.data.FocusScale
import dev.heyner.tvhome.data.HomeLongPressAction
import dev.heyner.tvhome.data.HomeSettings
import dev.heyner.tvhome.data.PhotoRotation
import dev.heyner.tvhome.data.PosterHeight

// Filas de la pantalla de Ajustes (A4). Lógica pura, probada en JVM.

/** Secciones del panel, en orden. */
enum class SettingSection(val label: String) {
    LOOK("Apariencia"), BACKDROP("Fondo"), TOP_BAR("Barra superior"), CONTENT("Contenido"),
    CONTROL("Control y apps"), BACKUP("Copia y restablecer"),
}

/** Las filas de una misma sección van seguidas. */
enum class SettingRow(val label: String, val section: SettingSection) {
    DOCK_SIZE("Tamaño del dock", SettingSection.LOOK),
    POSTER_HEIGHT("Altura de pósters", SettingSection.LOOK),
    FOCUS_SCALE("Zoom al enfocar", SettingSection.LOOK),
    FONT("Tipo de letra", SettingSection.LOOK),
    BACKDROP("Fondo", SettingSection.BACKDROP),
    PHOTO_ROTATION("Cambiar foto", SettingSection.BACKDROP),
    BACKDROP_INTENSITY("Intensidad del fondo", SettingSection.BACKDROP),
    SHOW_APP_NAME("Nombre de la app", SettingSection.TOP_BAR),
    CLOCK("Reloj", SettingSection.TOP_BAR),
    SHOW_DATE("Fecha", SettingSection.TOP_BAR),
    SHOW_CONTINUE("Seguir viendo", SettingSection.CONTENT),
    CONTINUE_LOCAL("Solo lo visto en esta TV", SettingSection.CONTENT),
    SHOW_RECOMMENDATIONS("Recomendaciones", SettingSection.CONTENT),
    HOME_LONG_PRESS("Mantener HOME", SettingSection.CONTROL),
    CLAUDE_VOICE("Voz de Claude", SettingSection.CONTROL),
}

/** Valor siguiente ([delta] = +1) o anterior (-1) de [row], dando la vuelta en los extremos. */
fun cycle(s: HomeSettings, row: SettingRow, delta: Int): HomeSettings = when (row) {
    SettingRow.DOCK_SIZE -> s.copy(dockSize = s.dockSize.step(delta))
    SettingRow.SHOW_APP_NAME -> s.copy(showAppName = !s.showAppName)
    SettingRow.POSTER_HEIGHT -> s.copy(posterHeight = s.posterHeight.step(delta))
    SettingRow.FOCUS_SCALE -> s.copy(focusScale = s.focusScale.step(delta))
    SettingRow.FONT -> s.copy(font = s.font.step(delta))
    SettingRow.CLOCK -> s.copy(clockMode = s.clockMode.step(delta))
    SettingRow.SHOW_DATE -> s.copy(showDate = !s.showDate)
    SettingRow.BACKDROP -> s.copy(backdropMode = s.backdropMode.step(delta))
    SettingRow.PHOTO_ROTATION -> s.copy(photoRotation = s.photoRotation.step(delta))
    SettingRow.BACKDROP_INTENSITY -> s.copy(backdropIntensity = s.backdropIntensity.step(delta))
    SettingRow.SHOW_CONTINUE -> s.copy(showContinueWatching = !s.showContinueWatching)
    SettingRow.CONTINUE_LOCAL -> s.copy(continueLocalOnly = !s.continueLocalOnly)
    SettingRow.SHOW_RECOMMENDATIONS -> s.copy(showRecommendations = !s.showRecommendations)
    SettingRow.HOME_LONG_PRESS -> s.copy(homeLongPress = s.homeLongPress.step(delta))
    SettingRow.CLAUDE_VOICE -> s.copy(claudeVoice = s.claudeVoice.step(delta))
}

/** Texto del valor actual de [row]. */
fun valueLabel(s: HomeSettings, row: SettingRow): String = when (row) {
    SettingRow.DOCK_SIZE -> when (s.dockSize) {
        DockSize.SMALL -> "Pequeño"
        DockSize.NORMAL -> "Normal"
        DockSize.LARGE -> "Grande"
    }
    SettingRow.POSTER_HEIGHT -> when (s.posterHeight) {
        PosterHeight.MINI -> "Mínima"
        PosterHeight.SMALL -> "Baja"
        PosterHeight.NORMAL -> "Normal"
        PosterHeight.LARGE -> "Alta"
    }
    SettingRow.FOCUS_SCALE -> when (s.focusScale) {
        FocusScale.NONE -> "Sin zoom"
        FocusScale.SUBTLE -> "Suave"
        FocusScale.NORMAL -> "Normal"
        FocusScale.STRONG -> "Fuerte"
    }
    SettingRow.SHOW_APP_NAME -> yesNo(s.showAppName)
    SettingRow.FONT -> s.font.label
    SettingRow.CLOCK -> when (s.clockMode) {
        ClockMode.SYSTEM -> "Del sistema"
        ClockMode.H12 -> "12 h"
        ClockMode.H24 -> "24 h"
        ClockMode.HIDDEN -> "Oculto"
    }
    SettingRow.SHOW_DATE -> yesNo(s.showDate)
    SettingRow.BACKDROP -> when (s.backdropMode) {
        BackdropMode.APP_COLOR -> "Color de la app"
        BackdropMode.BLACK -> "Negro"
        BackdropMode.PHOTO -> "Foto"
    }
    SettingRow.PHOTO_ROTATION -> when (s.photoRotation) {
        PhotoRotation.OFF -> "Nunca"
        PhotoRotation.H1 -> "Cada hora"
        else -> "Cada ${s.photoRotation.hours} h"
    }
    SettingRow.BACKDROP_INTENSITY -> when (s.backdropIntensity) {
        BackdropIntensity.SOFT -> "Suave"
        BackdropIntensity.NORMAL -> "Normal"
        BackdropIntensity.STRONG -> "Intensa"
    }
    SettingRow.SHOW_CONTINUE -> yesNo(s.showContinueWatching)
    SettingRow.CONTINUE_LOCAL -> yesNo(s.continueLocalOnly)
    SettingRow.SHOW_RECOMMENDATIONS -> yesNo(s.showRecommendations)
    SettingRow.HOME_LONG_PRESS -> when (s.homeLongPress) {
        HomeLongPressAction.SYSTEM_SETTINGS -> "Ajustes del sistema"
        HomeLongPressAction.APP_SETTINGS -> "Ajustes de HeynerTV"
        HomeLongPressAction.NOTHING -> "Nada"
    }
    SettingRow.CLAUDE_VOICE -> s.claudeVoice.label
}

/** Filas que se muestran atenuadas porque dependen de otro ajuste. */
fun isEnabled(s: HomeSettings, row: SettingRow): Boolean = when (row) {
    SettingRow.PHOTO_ROTATION -> s.backdropMode == BackdropMode.PHOTO
    SettingRow.BACKDROP_INTENSITY -> s.backdropMode == BackdropMode.APP_COLOR
    SettingRow.CONTINUE_LOCAL -> s.showContinueWatching
    else -> true
}

private fun yesNo(b: Boolean) = if (b) "Sí" else "No"

private inline fun <reified E : Enum<E>> E.step(delta: Int): E {
    val all = enumValues<E>()
    return all[Math.floorMod(ordinal + delta, all.size)]
}
