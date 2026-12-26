package dev.heyner.tvhome.data

/**
 * Ajustes de HeynerTV (Fase A). Modelo puro: se prueba en JVM.
 *
 * Los valores por defecto son los del inicio con foto de 1.3.0: foto de fondo, dock y pósters
 * pequeños, fecha visible y "Seguir viendo" de todas las apps bajo el dock.
 * Cada opción tiene una [Keyed.key] estable: es lo que se guarda en disco,
 * así renombrar un enum no invalida lo guardado.
 */
interface Keyed { val key: String }

enum class DockSize(override val key: String, val widthDp: Int, val heightDp: Int) : Keyed {
    SMALL("small", 128, 72),
    NORMAL("normal", 160, 90),
    LARGE("large", 192, 108),
}

enum class PosterHeight(override val key: String, val dp: Int) : Keyed {
    MINI("mini", 110),
    SMALL("small", 140),
    NORMAL("normal", 170),
    LARGE("large", 200),
}

/** [factor]: pósters; [dockFactor]: tarjetas del dock (en 1.0.0 eran 1.08 y 1.10). */
enum class FocusScale(override val key: String, val factor: Float, val dockFactor: Float) : Keyed {
    NONE("none", 1.00f, 1.00f),
    SUBTLE("subtle", 1.05f, 1.06f),
    NORMAL("normal", 1.08f, 1.10f),
    STRONG("strong", 1.12f, 1.15f),
}

enum class ClockMode(override val key: String) : Keyed {
    SYSTEM("system"), H12("h12"), H24("h24"), HIDDEN("hidden"),
}

enum class BackdropMode(override val key: String) : Keyed {
    APP_COLOR("app_color"), BLACK("black"),

    /** Foto propia copiada a la TV; si falta, color de la app. */
    PHOTO("photo"),
}

/** Cada cuántas horas cambia la foto de fondo si hay varias; 0 = siempre la primera. */
enum class PhotoRotation(override val key: String, val hours: Int) : Keyed {
    OFF("off", 0), H1("h1", 1), H3("h3", 3), H6("h6", 6), H12("h12", 12), H24("h24", 24),
}

enum class BackdropIntensity(override val key: String, val topFactor: Float, val midFactor: Float) : Keyed {
    SOFT("soft", 0.50f, 0.25f),
    NORMAL("normal", 0.65f, 0.35f),
    STRONG("strong", 0.80f, 0.50f),
}

enum class HomeLongPressAction(override val key: String) : Keyed {
    SYSTEM_SETTINGS("system_settings"), APP_SETTINGS("app_settings"), NOTHING("nothing"),
}

/** Tipo de letra de toda la app. [SYSTEM] es la fuente de 1.1.0; el defecto es [LEXEND]. */
enum class AppFont(override val key: String, val label: String) : Keyed {
    SYSTEM("system", "Sistema"),
    LEXEND("lexend", "Lexend"),
    OUTFIT("outfit", "Outfit"),
    NUNITO("nunito", "Nunito"),
    FIGTREE("figtree", "Figtree"),
    ATKINSON("atkinson", "Atkinson"),
}

/** Voces femeninas de Chirp 3 HD para las respuestas de Claude. [label] es también su nombre en la API. */
enum class ClaudeVoice(override val key: String, val label: String) : Keyed {
    AOEDE("aoede", "Aoede"),
    ACHERNAR("achernar", "Achernar"),
    AUTONOE("autonoe", "Autonoe"),
    CALLIRRHOE("callirrhoe", "Callirrhoe"),
    DESPINA("despina", "Despina"),
    ERINOME("erinome", "Erinome"),
    GACRUX("gacrux", "Gacrux"),
    KORE("kore", "Kore"),
    LAOMEDEIA("laomedeia", "Laomedeia"),
    LEDA("leda", "Leda"),
    PULCHERRIMA("pulcherrima", "Pulcherrima"),
    SULAFAT("sulafat", "Sulafat"),
    VINDEMIATRIX("vindemiatrix", "Vindemiatrix"),
    ZEPHYR("zephyr", "Zephyr"),
}

data class HomeSettings(
    val dockSize: DockSize = DockSize.SMALL,
    val posterHeight: PosterHeight = PosterHeight.MINI,
    val focusScale: FocusScale = FocusScale.NORMAL,
    val clockMode: ClockMode = ClockMode.SYSTEM,
    val backdropMode: BackdropMode = BackdropMode.PHOTO,
    val photoRotation: PhotoRotation = PhotoRotation.H3,
    val backdropIntensity: BackdropIntensity = BackdropIntensity.NORMAL,
    val showContinueWatching: Boolean = true,
    /** Solo lo visto en este dispositivo ([LocalWatch]), no lo de toda la cuenta. */
    val continueLocalOnly: Boolean = true,
    val showRecommendations: Boolean = true,
    val homeLongPress: HomeLongPressAction = HomeLongPressAction.SYSTEM_SETTINGS,
    val font: AppFont = AppFont.LEXEND,
    val showAppName: Boolean = false,
    val showDate: Boolean = true,
    val claudeVoice: ClaudeVoice = ClaudeVoice.AOEDE,
) {
    fun toMap(): Map<String, String> = mapOf(
        K_DOCK to dockSize.key,
        K_POSTER to posterHeight.key,
        K_SCALE to focusScale.key,
        K_CLOCK to clockMode.key,
        K_BACKDROP to backdropMode.key,
        K_ROTATION to photoRotation.key,
        K_INTENSITY to backdropIntensity.key,
        K_CONTINUE to showContinueWatching.toString(),
        K_CONTINUE_LOCAL to continueLocalOnly.toString(),
        K_RECOMMEND to showRecommendations.toString(),
        K_LONG_PRESS to homeLongPress.key,
        K_FONT to font.key,
        K_APP_NAME to showAppName.toString(),
        K_DATE to showDate.toString(),
        K_VOICE to claudeVoice.key,
    )

    companion object {
        private const val K_DOCK = "dock_size"
        private const val K_POSTER = "poster_height"
        private const val K_SCALE = "focus_scale"
        private const val K_CLOCK = "clock_mode"
        private const val K_BACKDROP = "backdrop_mode"
        private const val K_ROTATION = "photo_rotation"
        private const val K_INTENSITY = "backdrop_intensity"
        private const val K_CONTINUE = "show_continue_watching"
        private const val K_CONTINUE_LOCAL = "continue_local_only"
        private const val K_RECOMMEND = "show_recommendations"
        private const val K_LONG_PRESS = "home_long_press"
        private const val K_FONT = "font"
        private const val K_APP_NAME = "show_app_name"
        private const val K_DATE = "show_date"
        private const val K_VOICE = "claude_voice"

        /** Lectura tolerante: clave ausente, valor desconocido o corrupto → valor por defecto de ese campo. */
        fun fromMap(raw: Map<String, String>): HomeSettings {
            val d = HomeSettings()
            return HomeSettings(
                dockSize = raw[K_DOCK].toEnum(d.dockSize),
                posterHeight = raw[K_POSTER].toEnum(d.posterHeight),
                focusScale = raw[K_SCALE].toEnum(d.focusScale),
                clockMode = raw[K_CLOCK].toEnum(d.clockMode),
                backdropMode = raw[K_BACKDROP].toEnum(d.backdropMode),
                photoRotation = raw[K_ROTATION].toEnum(d.photoRotation),
                backdropIntensity = raw[K_INTENSITY].toEnum(d.backdropIntensity),
                showContinueWatching = raw[K_CONTINUE].toBool(d.showContinueWatching),
                continueLocalOnly = raw[K_CONTINUE_LOCAL].toBool(d.continueLocalOnly),
                showRecommendations = raw[K_RECOMMEND].toBool(d.showRecommendations),
                homeLongPress = raw[K_LONG_PRESS].toEnum(d.homeLongPress),
                font = raw[K_FONT].toEnum(d.font),
                showAppName = raw[K_APP_NAME].toBool(d.showAppName),
                showDate = raw[K_DATE].toBool(d.showDate),
                claudeVoice = raw[K_VOICE].toEnum(d.claudeVoice),
            )
        }

        private inline fun <reified E> String?.toEnum(default: E): E where E : Enum<E>, E : Keyed =
            enumValues<E>().firstOrNull { it.key == this } ?: default

        private fun String?.toBool(default: Boolean): Boolean = when (this) {
            "true" -> true
            "false" -> false
            else -> default
        }
    }
}
