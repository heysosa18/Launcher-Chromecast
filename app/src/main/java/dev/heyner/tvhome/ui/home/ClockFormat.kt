package dev.heyner.tvhome.ui.home

import dev.heyner.tvhome.data.ClockMode

/**
 * Formatea la hora del reloj. Función pura (probada en JVM).
 * 24 h: "HH:mm" (09:05, 23:59). 12 h: "h:mm a. m." / "h:mm p. m." (12:00 a. m. = medianoche).
 */
fun formatClock(hour24: Int, minute: Int, is24Hour: Boolean): String {
    require(hour24 in 0..23 && minute in 0..59) { "Hora inválida: $hour24:$minute" }
    val mm = minute.toString().padStart(2, '0')
    if (is24Hour) return "${hour24.toString().padStart(2, '0')}:$mm"
    val h12 = if (hour24 % 12 == 0) 12 else hour24 % 12
    val suffix = if (hour24 < 12) "a. m." else "p. m."
    return "$h12:$mm $suffix"
}

private val DAYS = arrayOf("Domingo", "Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado")

/** Fecha corta en español: "Lunes 30". [dayOfWeek] según [java.util.Calendar] (1 = domingo). */
fun formatDate(dayOfWeek: Int, dayOfMonth: Int): String = "${DAYS[dayOfWeek - 1]} $dayOfMonth"

/** ¿Reloj en 24 h? Según el ajuste y el formato del sistema. null = reloj oculto. */
fun clockIs24(mode: ClockMode, system24: Boolean): Boolean? = when (mode) {
    ClockMode.SYSTEM -> system24
    ClockMode.H12 -> false
    ClockMode.H24 -> true
    ClockMode.HIDDEN -> null
}

/** Milisegundos hasta el próximo cambio de minuto. */
fun millisToNextMinute(nowMillis: Long): Long = 60_000L - (nowMillis % 60_000L)
