package dev.heyner.tvhome.home

import dev.heyner.tvhome.data.WatchSession

/**
 * Convierte "qué app está al frente" en ratos de uso. Clase pura, probada en JVM.
 *
 * Con la pantalla apagada o el salvapantallas el rato se corta: si no, dejar una app abierta
 * contaría como visto aquí lo que se vea esa noche en otro dispositivo.
 */
class WatchTracker(private val self: String) {
    private var app: String? = null
    private var start = 0L
    private var idle = false

    /** [pkg] pasa al frente. Devuelve el rato que termina, si lo hay. */
    fun onApp(pkg: String, now: Long): WatchSession? {
        if (pkg == app) return null
        val ended = close(now)
        app = pkg.takeIf { it != self }
        start = now
        return ended
    }

    /** Pantalla apagada o salvapantallas. */
    fun onIdle(now: Long): WatchSession? = close(now).also { idle = true }

    /** Vuelve a usarse, con la misma app al frente. */
    fun onAwake(now: Long) {
        if (!idle) return
        idle = false
        start = now
    }

    private fun close(now: Long): WatchSession? = app?.takeIf { !idle }?.let { WatchSession(it, start, now) }
}
