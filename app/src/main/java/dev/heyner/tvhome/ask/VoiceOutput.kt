package dev.heyner.tvhome.ask

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaDataSource
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.util.Log
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private val VOICE_AUDIO: AudioAttributes = AudioAttributes.Builder()
    .setUsage(AudioAttributes.USAGE_ASSISTANT)
    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
    .build()

/**
 * Lee las respuestas en voz alta y baja o pausa lo que suene mientras el popup está abierto.
 * Usa la voz de Google Cloud si hay clave ([CloudVoice]); si no hay o falla, la voz de la TV.
 */
class VoiceOutput(
    context: Context,
    private val scope: CoroutineScope,
    /** Google rechazó la petición (clave, API sin activar o cobro sin configurar): código HTTP. */
    private val onCloudRejected: (Int) -> Unit,
) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(VOICE_AUDIO)
        .build()
    private val cloud = CloudVoice(context)
    private var loading: Job? = null
    private var player: MediaPlayer? = null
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
        waiting?.let(::speakWithTv)
        waiting = null
    }

    /** Lee [text] con [voice] de Google o, si no se puede, con la voz de la TV. */
    fun speak(text: String, voice: String) = say(text, voice) { speakWithTv(text) }

    /** Muestra de [voice]. Si no se puede, avisa: la voz de la TV confundiría. */
    fun sample(text: String, voice: String, onFailed: () -> Unit) = say(text, voice, onFailed)

    private fun say(text: String, voice: String, onFailed: () -> Unit) {
        stop()
        loading = scope.launch {
            val mp3 = try {
                cloud.synthesize(text, voice)
            } catch (e: VoiceException) {
                Log.w(TAG, "Google respondió ${e.status}")
                onCloudRejected(e.status)
                null
            } catch (e: IOException) {
                Log.w(TAG, "Voz de Google: ${e.javaClass.simpleName}")
                null
            }
            if (mp3 == null) onFailed() else play(mp3, onFailed)
        }
    }

    private fun play(mp3: ByteArray, onFailed: () -> Unit) {
        val created = MediaPlayer()
        player = created
        created.setOnPreparedListener { if (player === it) it.start() }
        created.setOnCompletionListener { if (player === it) releasePlayer() }
        created.setOnErrorListener { failed, what, _ ->
            Log.w(TAG, "No se pudo reproducir: $what")
            if (player === failed) {
                releasePlayer()
                onFailed()
            }
            true
        }
        try {
            created.setAudioAttributes(VOICE_AUDIO)
            created.setDataSource(BytesSource(mp3))
            created.prepareAsync()
        } catch (e: IOException) {
            releasePlayer()
            onFailed()
        }
    }

    private fun speakWithTv(text: String) {
        if (ready) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "answer") else waiting = text
    }

    fun stop() {
        loading?.cancel()
        waiting = null
        releasePlayer()
        if (ready) tts.stop()
    }

    fun release() {
        stop()
        tts.shutdown()
        audio.abandonAudioFocusRequest(focus)
    }

    private fun releasePlayer() {
        player?.release()
        player = null
    }

    /** El audio se reproduce desde la memoria: no queda en disco. */
    private class BytesSource(private val data: ByteArray) : MediaDataSource() {
        override fun getSize(): Long = data.size.toLong()
        override fun close() = Unit
        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (position >= data.size) return -1
            val count = minOf(size, data.size - position.toInt())
            data.copyInto(buffer, offset, position.toInt(), position.toInt() + count)
            return count
        }
    }

    private companion object {
        const val TAG = "VoiceOutput"
    }
}
