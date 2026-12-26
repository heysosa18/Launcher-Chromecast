package dev.heyner.tvhome.ask

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import java.util.Locale

/** Intent de reconocimiento en el idioma de la TV. */
fun speechIntent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
    .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)

/** De los decibelios del reconocedor (unos -2 a 10) a 0..1, para la animación. */
fun voiceLevel(rmsDb: Float): Float = ((rmsDb + 2f) / 12f).coerceIn(0f, 1f)

/**
 * Escucha sin salir del popup. Prueba el reconocedor por defecto y, si falla, el de Google TV;
 * si tampoco sirve llama a [onUnavailable]. No guarda lo dicho.
 */
class VoiceInput(
    private val context: Context,
    private val onPartial: (String) -> Unit,
    private val onLevel: (Float) -> Unit,
    /** null si no se oyó o no se entendió nada. */
    private val onResult: (String?) -> Unit,
    private val onUnavailable: () -> Unit,
) {
    private var recognizer: SpeechRecognizer? = null

    fun start() = start(engine = 0)

    fun stop() {
        recognizer?.destroy()
        recognizer = null
    }

    private fun start(engine: Int) {
        stop()
        if (engine > ENGINES.lastIndex) return onUnavailable()
        try {
            val created = SpeechRecognizer.createSpeechRecognizer(context, ENGINES[engine])
            recognizer = created
            created.setRecognitionListener(Listener(created, engine))
            created.startListening(speechIntent())
        } catch (e: RuntimeException) {
            Log.w(TAG, "Reconocedor $engine: ${e.javaClass.simpleName}")
            start(engine + 1)
        }
    }

    private inner class Listener(private val owner: SpeechRecognizer, private val engine: Int) : RecognitionListener {
        private val active get() = recognizer === owner

        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) { if (active) onLevel(voiceLevel(rmsdB)) }
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() { if (active) onLevel(0f) }
        override fun onEvent(eventType: Int, params: Bundle?) = Unit

        override fun onPartialResults(partialResults: Bundle?) {
            if (active) first(partialResults)?.let(onPartial)
        }

        override fun onResults(results: Bundle?) {
            if (!active) return
            stop()
            onResult(first(results))
        }

        override fun onError(error: Int) {
            if (!active) return
            if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                stop()
                onResult(null)
            } else {
                Log.w(TAG, "Reconocedor $engine: error $error")
                start(engine + 1)
            }
        }

        private fun first(bundle: Bundle?): String? =
            bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.takeIf { it.isNotBlank() }
    }

    private companion object {
        const val TAG = "VoiceInput"

        /** null es el reconocedor por defecto del sistema. */
        val ENGINES = listOf(
            null,
            ComponentName(
                "com.google.android.katniss",
                "com.google.android.apps.tv.katniss.voice.recognition.KatnissRecognitionService",
            ),
        )
    }
}
