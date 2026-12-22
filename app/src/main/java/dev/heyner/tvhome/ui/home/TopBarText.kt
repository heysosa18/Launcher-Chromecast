package dev.heyner.tvhome.ui.home

// Texto a la izquierda de la barra superior (D2). Lógica pura, probada en JVM.

/** Cómo se pinta el texto de la izquierda: ayuda del modo mover, aviso o nombre de la app. */
enum class TopBarTextStyle { HINT, WARNING, APP_NAME }

/**
 * Qué texto va a la izquierda, por prioridad: la ayuda ([hint]), el aviso de Home sin asignar y
 * el nombre de la app enfocada (si [showAppName]). null = nada.
 */
fun topBarLeftText(hint: String?, homeAssigned: Boolean, appLabel: String?, showAppName: Boolean): String? = when {
    hint != null -> hint
    !homeAssigned -> "Home no está asignado a HeynerTV · Mantén OK en el engranaje"
    showAppName -> appLabel
    else -> null
}

/** Estilo del texto que devuelve [topBarLeftText], con la misma prioridad. */
fun topBarLeftStyle(hint: String?, homeAssigned: Boolean): TopBarTextStyle = when {
    hint != null -> TopBarTextStyle.HINT
    !homeAssigned -> TopBarTextStyle.WARNING
    else -> TopBarTextStyle.APP_NAME
}
