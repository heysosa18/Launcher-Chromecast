package dev.heyner.tvhome.ask

/** Una pregunta ya contestada, con los títulos que se mostraron. */
data class Exchange(val question: String, val answer: String, val titles: List<FoundTitle> = emptyList())

/**
 * Hilo de la conversación: las últimas [MAX_TURNS] preguntas, hasta [EXPIRES_MS] después de la última
 * respuesta. Solo en memoria. [now] es un reloj en milisegundos que no retrocede.
 */
class Conversation(private val now: () -> Long) {
    private val turns = ArrayDeque<Exchange>()
    private var lastAt = 0L

    fun recent(): List<Exchange> {
        if (now() - lastAt >= EXPIRES_MS) turns.clear()
        return turns.toList()
    }

    fun add(exchange: Exchange) {
        recent()
        turns.addLast(exchange)
        if (turns.size > MAX_TURNS) turns.removeFirst()
        lastAt = now()
    }

    fun clear() = turns.clear()

    companion object {
        const val MAX_TURNS = 5
        const val EXPIRES_MS = 10 * 60 * 1000L
    }
}
