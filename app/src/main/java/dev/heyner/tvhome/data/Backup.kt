package dev.heyner.tvhome.data

/**
 * Copia de seguridad del orden de la fila y de los ajustes (F3). Modelo puro: se prueba en JVM.
 *
 * Formato: texto de líneas `clave=valor`. La primera es `heynertv-backup=1`; después `order=` y
 * `hidden=` (paquetes separados por coma), `resume_blocked=` (igual) y cada par de [HomeSettings.toMap]. Se puede leer y
 * editar a mano.
 */
data class Backup(
    val apps: AppPrefs,
    val settings: HomeSettings,
    /** Apps quitadas de "Seguir viendo"; null en copias anteriores a 1.3.0: no se cambian. */
    val resumeBlocked: Set<String>? = null,
)

private const val HEADER_KEY = "heynertv-backup"
private const val VERSION = "1"
private const val K_ORDER = "order"
private const val K_HIDDEN = "hidden"
private const val K_RESUME_BLOCKED = "resume_blocked"

fun encodeBackup(b: Backup): String = buildString {
    append("$HEADER_KEY=$VERSION\n")
    append("$K_ORDER=${b.apps.order.joinToString(",")}\n")
    append("$K_HIDDEN=${b.apps.order.filter { it in b.apps.hidden }.joinToString(",")}\n")
    b.resumeBlocked?.let { append("$K_RESUME_BLOCKED=${it.sorted().joinToString(",")}\n") }
    b.settings.toMap().forEach { (k, v) -> append("$k=$v\n") }
}

/**
 * Lee una copia. null si no empieza por la cabecera de la versión 1 o no tiene `order=`
 * con algún paquete. Las líneas sin `=` y las claves desconocidas se ignoran; un ajuste
 * ausente o con valor raro vale el de fábrica ([HomeSettings.fromMap]).
 */
fun decodeBackup(text: String): Backup? {
    val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (lines.firstOrNull() != "$HEADER_KEY=$VERSION") return null
    val pairs = lines.drop(1).mapNotNull { line ->
        val i = line.indexOf('=')
        if (i <= 0) null else line.substring(0, i).trim() to line.substring(i + 1).trim()
    }.toMap()
    val order = pairs[K_ORDER]?.splitPackages().orEmpty()
    if (order.isEmpty()) return null
    val hidden = pairs[K_HIDDEN]?.splitPackages().orEmpty().toSet()
    return Backup(
        apps = AppPrefs(order = order, hidden = hidden),
        settings = HomeSettings.fromMap(pairs - K_ORDER - K_HIDDEN - K_RESUME_BLOCKED),
        resumeBlocked = pairs[K_RESUME_BLOCKED]?.splitPackages()?.toSet(),
    )
}

/**
 * Orden de la copia ajustado a las apps instaladas ahora ([reconcile]); las que no están en la
 * copia quedan ocultas. null si ninguna app
 * visible de la copia está instalada (copia de otro equipo): no se deja la fila vacía.
 */
fun restoredPrefs(apps: AppPrefs, installed: List<String>): AppPrefs? =
    reconcile(apps, installed, hideNew = true).takeIf { visiblePackages(it).isNotEmpty() }

private fun String.splitPackages(): List<String> = split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
