package dev.heyner.tvhome.data

/**
 * Preferencias de la fila (P8). Funciones puras: se prueban en JVM.
 *
 * [order] contiene **todas** las apps conocidas (visibles y ocultas) en su orden.
 * La fila muestra `order` sin las de [hidden].
 */
data class AppPrefs(val order: List<String>, val hidden: Set<String>)

/** Primera ejecución: los paquetes por defecto visibles en su orden; el resto, al final y ocultas. */
fun initialPrefs(installed: List<String>, defaults: List<String> = DEFAULT_ORDER): AppPrefs {
    val inst = installed.filter { it !in ALWAYS_EXCLUDED }.distinct()
    val visible = defaults.distinct().filter { it in inst }
    val rest = inst.filter { it !in visible }
    return AppPrefs(order = visible + rest, hidden = rest.toSet())
}

/**
 * Ajusta las preferencias a las apps instaladas ahora:
 * - sin preferencias guardadas → [initialPrefs];
 * - app desinstalada → sale de `order` y de `hidden`;
 * - app nueva → al final de `order` y visible, u oculta con [hideNew].
 */
fun reconcile(prefs: AppPrefs?, installed: List<String>, hideNew: Boolean = false): AppPrefs {
    if (prefs == null) return initialPrefs(installed)
    val inst = installed.filter { it !in ALWAYS_EXCLUDED }.toSet()
    val kept = prefs.order.distinct().filter { it in inst }
    val added = installed.distinct().filter { it in inst && it !in kept }
    return AppPrefs(
        order = kept + added,
        hidden = prefs.hidden.filter { it in inst }.toSet() + if (hideNew) added else emptyList(),
    )
}

fun visiblePackages(prefs: AppPrefs): List<String> = prefs.order.filter { it !in prefs.hidden }

/**
 * Mueve [pkg] una posición entre las apps **visibles** ([delta] = -1 izquierda, +1 derecha).
 * Las ocultas no cambian de sitio. En los extremos, o si [pkg] no está visible, no cambia nada.
 */
fun moveApp(prefs: AppPrefs, pkg: String, delta: Int): AppPrefs {
    val visible = visiblePackages(prefs).toMutableList()
    val from = visible.indexOf(pkg)
    val to = from + delta
    if (from < 0 || to !in visible.indices) return prefs
    visible.add(to, visible.removeAt(from))
    // Las posiciones de `order` que ocupaban las visibles se rellenan con el nuevo orden visible.
    val it = visible.iterator()
    return prefs.copy(order = prefs.order.map { p -> if (p in prefs.hidden) p else it.next() })
}

/** Oculta [pkg]. No oculta la última app visible (la fila nunca queda vacía). */
fun hideApp(prefs: AppPrefs, pkg: String): AppPrefs {
    val visible = visiblePackages(prefs)
    if (pkg !in visible || visible.size <= 1) return prefs
    return prefs.copy(hidden = prefs.hidden + pkg)
}

fun showApp(prefs: AppPrefs, pkg: String): AppPrefs = prefs.copy(hidden = prefs.hidden - pkg)
