package dev.heyner.tvhome.ui.home

import dev.heyner.tvhome.data.CONTINUE_WATCHING_TITLE
import dev.heyner.tvhome.data.model.AppContent
import dev.heyner.tvhome.data.model.ContentItem
import dev.heyner.tvhome.data.model.TvContentResult
import kotlin.math.roundToInt
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged

// Lógica pura de la tira de contenido (sin Android), probada en JVM.

const val POSTER_HEIGHT_DP = 170
const val POSTER_MIN_WIDTH_DP = 100
const val POSTER_MAX_WIDTH_DP = 320
const val FOCUS_DEBOUNCE_MS = 250L
const val SHELF_CONTINUE_TITLE = "Seguir viendo"

/**
 * Ancho del póster para [heightDp] de alto. Aspecto nulo o inválido → 16:9 (302 a 170 dp).
 * Acotado a 100..320 a 170 dp; los límites escalan con el alto.
 */
fun posterWidthDp(aspect: Float?, heightDp: Int = POSTER_HEIGHT_DP): Int {
    if (aspect == null || aspect.isNaN() || aspect.isInfinite() || aspect <= 0f) {
        return (heightDp * 16f / 9f).roundToInt()
    }
    val k = heightDp.toFloat() / POSTER_HEIGHT_DP
    val min = (POSTER_MIN_WIDTH_DP * k).roundToInt()
    val max = (POSTER_MAX_WIDTH_DP * k).roundToInt()
    return (heightDp * aspect).roundToInt().coerceIn(min, max)
}

/**
 * Lo que muestra la tira de cada app: sus recomendaciones, o nada si están apagadas. "Continuar
 * viendo" va en la fila de abajo ([resumeItems]). Permiso, error o null no se tocan.
 */
fun filterSections(result: TvContentResult?, showRecommendations: Boolean): TvContentResult? {
    if (result !is TvContentResult.Ok) return result
    return TvContentResult.Ok(
        result.byPackage.mapValues { (_, app) ->
            app.copy(sections = app.sections.filter { showRecommendations && it.title != CONTINUE_WATCHING_TITLE })
        },
    )
}

const val TITLE_MAX_LINES = 1

/**
 * Título para mostrar: saltos de línea, tabuladores y espacios repetidos → un espacio
 * (algunos títulos de Twitch traen varias líneas). Los emojis se conservan; el corte a
 * [TITLE_MAX_LINES] línea lo hace el Text con elipsis.
 */
fun displayTitle(title: String): String = title.replace(WhitespaceRegex, " ").trim()

private val WhitespaceRegex = Regex("\\s+")

/** Qué abrir al pulsar OK sobre un póster. */
sealed interface LaunchTarget {
    data class OpenContent(val uri: String) : LaunchTarget
    data object OpenApp : LaunchTarget
}

/** ¿Hay que pedir otra vez este póster? Solo si falló, tiene URL y ya hay conexión. */
fun shouldRetryPoster(online: Boolean, failed: Boolean, posterUri: String?): Boolean =
    online && failed && posterUri != null

private val SchemeRegex = Regex("^[A-Za-z][A-Za-z0-9+.-]*:.+")

/**
 * Decide si el `intent_uri` es usable. Nulo, vacío, sin esquema, o `intent:` mal formado
 * (sin `#Intent;` … `end`) → abrir la app. El resto se intenta abrir como contenido.
 */
fun resolveLaunch(intentUri: String?): LaunchTarget {
    val uri = intentUri?.trim().orEmpty()
    if (uri.isEmpty() || !SchemeRegex.matches(uri)) return LaunchTarget.OpenApp
    if (uri.startsWith("intent:", ignoreCase = true)) {
        val hash = uri.indexOf("#Intent;")
        if (hash < 0 || !uri.endsWith(";end")) return LaunchTarget.OpenApp
    }
    return LaunchTarget.OpenContent(uri)
}

/** Lo que muestra la zona de la tira. */
sealed interface ShelfState {
    /** Contenido aún no cargado o ninguna app enfocada. */
    data object Loading : ShelfState
    data object PermissionMissing : ShelfState

    /** TvProvider falló: mensaje en la tira, el resto de la pantalla sigue usable. */
    data object Error : ShelfState
    data class Empty(val packageName: String) : ShelfState
    data class Content(val app: AppContent) : ShelfState
}

val ShelfState.packageName: String?
    get() = when (this) {
        is ShelfState.Empty -> packageName
        is ShelfState.Content -> app.packageName
        else -> null
    }

fun shelfStateFor(pkg: String?, result: TvContentResult?): ShelfState = when {
    result is TvContentResult.PermissionMissing -> ShelfState.PermissionMissing
    result is TvContentResult.Error -> ShelfState.Error
    result == null || pkg == null -> ShelfState.Loading
    result is TvContentResult.Ok -> {
        val app = result.byPackage[pkg]
        if (app == null || app.sections.isEmpty()) ShelfState.Empty(pkg) else ShelfState.Content(app)
    }
    else -> ShelfState.Loading
}

/**
 * Estado de la tira: el foco se debouncea [debounceMs] (pasar rápido por el dock no trabaja);
 * los cambios de contenido de TvProvider se aplican al instante.
 */
@OptIn(FlowPreview::class)
fun shelfStates(
    focusedPackage: Flow<String?>,
    content: Flow<TvContentResult?>,
    debounceMs: Long = FOCUS_DEBOUNCE_MS,
): Flow<ShelfState> =
    focusedPackage.debounce(debounceMs)
        .combine(content) { pkg, result -> shelfStateFor(pkg, result) }
        .distinctUntilChanged()

enum class FocusArea { Dock, Shelf, Settings, Resume }

/**
 * A qué app del dock vuelve el foco: la que lo tenía si sigue en la fila; si no (desinstalada
 * u oculta mientras tenía el foco), la primera de las que están en pantalla ([onScreen], claves
 * de la fila): una tarjeta fuera de pantalla no está compuesta y no puede recibir el foco.
 * null si la fila está vacía.
 */
fun dockReturnPackage(focused: String?, visible: List<String>, onScreen: List<Any> = visible): String? =
    focused?.takeIf { it in visible } ?: visible.firstOrNull { it in onScreen } ?: visible.firstOrNull()

/**
 * Dónde está el foco. [focusedPackage] solo cambia con el foco en el dock: en la tira, la
 * fila de abajo o el engranaje la tira y el fondo no cambian de app.
 */
class HomeFocus {
    private val _focusedPackage = MutableStateFlow<String?>(null)
    val focusedPackage: StateFlow<String?> = _focusedPackage.asStateFlow()

    private val _area = MutableStateFlow(FocusArea.Dock)
    val area: StateFlow<FocusArea> = _area.asStateFlow()

    fun onDockFocused(packageName: String) {
        _area.value = FocusArea.Dock
        _focusedPackage.value = packageName
    }

    @Suppress("UNUSED_PARAMETER")
    fun onShelfFocused(item: ContentItem) {
        _area.value = FocusArea.Shelf
    }

    fun onResumeFocused() {
        _area.value = FocusArea.Resume
    }

    /** Tarjeta "Apps" al final del dock: no es una app, la enfocada sigue siendo la última. */
    fun onAppsCardFocused() {
        _area.value = FocusArea.Dock
    }

    fun onSettingsFocused() {
        _area.value = FocusArea.Settings
    }
}

/** Un póster de la tira con lo necesario para dibujarlo en una sola LazyRow. */
data class ShelfEntry(
    val item: ContentItem,
    val widthDp: Int,
    /** Título de sección si es el primer ítem de su sección; null si no. */
    val sectionTitle: String?,
    /** Ancho total de la sección (para acotar su título), solo en el primer ítem. */
    val sectionWidthDp: Int,
    val isFirst: Boolean,
    val isLast: Boolean,
)

const val SHELF_ITEM_GAP_DP = 12
const val SHELF_SECTION_GAP_DP = 28

/** Aplana las secciones en una lista para una sola LazyRow. "Continuar viendo" → "Seguir viendo". */
fun flattenShelf(app: AppContent, posterHeightDp: Int = POSTER_HEIGHT_DP): List<ShelfEntry> {
    val out = ArrayList<ShelfEntry>()
    val total = app.sections.sumOf { it.items.size }
    for (section in app.sections) {
        val widths = section.items.map { posterWidthDp(it.aspect, posterHeightDp) }
        val sectionWidth = widths.sum() + SHELF_ITEM_GAP_DP * (widths.size - 1).coerceAtLeast(0)
        val title = if (section.title == CONTINUE_WATCHING_TITLE) SHELF_CONTINUE_TITLE else section.title
        section.items.forEachIndexed { i, item ->
            out += ShelfEntry(
                item = item,
                widthDp = widths[i],
                sectionTitle = if (i == 0) title else null,
                sectionWidthDp = sectionWidth,
                isFirst = out.isEmpty(),
                isLast = out.size == total - 1,
            )
        }
    }
    return out
}
