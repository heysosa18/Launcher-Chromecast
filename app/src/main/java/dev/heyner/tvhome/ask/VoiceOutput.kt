package dev.heyner.tvhome.ask

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale

private val VOICE_AUDIO: AudioAttributes = AudioAttributes.Builder()
    .setUsage(AudioAttributes.USAGE_ASSISTANT)
    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
    .build()

/** Lee las respuestas en voz alta y baja o pausa lo que suene mientras el popup está abierto. */
class VoiceOutput(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(VOICE_AUDIO)
        .build()
    private var ready = false
    private var waiting: String? = null
    private val tts: TextToSpeech

    init {
        audio.requestAudioFocus(focus)
        tts = TextToSpeech(context.applicationContext) { status -> onInit(status) }
    }

    private fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            Log.w(TAG, "Sin voz: $status")
            return
        }
        tts.setAudioAttributes(VOICE_AUDIO)
        // La voz del país si existe; si no, español de América; si no, la que tenga la TV.
        listOf(Locale.getDefault(), Locale("es", "US")).firstOrNull {
            tts.isLanguageAvailable(it) >= TextToSpeech.LANG_COUNTRY_AVAILABLE
        }?.let { tts.language = it }
        ready = true
        waiting?.let(::speak)
        waiting = null
    }

    fun speak(text: String) {
        if (ready) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "answer") else waiting = text
    }

    fun stop() {
        waiting = null
        if (ready) tts.stop()
    }

    fun release() {
        stop()
        tts.shutdown()
        audio.abandonAudioFocusRequest(focus)
    }

    private companion object {
        const val TAG = "VoiceOutput"
    }
}
