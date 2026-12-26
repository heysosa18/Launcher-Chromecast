package dev.heyner.tvhome.ask

import android.content.Context
import java.io.IOException
import java.time.YearMonth
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okio.ByteString.Companion.decodeBase64
import org.json.JSONException
import org.json.JSONObject

/** Tope mensual propio: Google regala 1 millón de caracteres de Chirp 3 HD al mes y después cobra. */
const val VOICE_MONTHLY_LIMIT = 900_000

/** Caracteres enviados en [month] (p. ej. "2026-12"). */
data class VoiceUsage(val month: String, val chars: Int)

/** Uso después de enviar [chars] más, o null si pasaría el tope. Cada mes empieza de cero. */
fun addUsage(usage: VoiceUsage, month: String, chars: Int): VoiceUsage? {
    val total = (if (usage.month == month) usage.chars else 0) + chars
    return if (total > VOICE_MONTHLY_LIMIT) null else VoiceUsage(month, total)
}

/** Chirp 3 HD solo tiene español de España y de Estados Unidos (acento latino). */
fun voiceLanguage(locale: Locale): String = if (locale.country == "ES") "es-ES" else "es-US"

fun voiceRequest(text: String, language: String, voice: String): String = JSONObject()
    .put("input", JSONObject().put("text", text))
    .put("voice", JSONObject().put("languageCode", language).put("name", "$language-Chirp3-HD-$voice"))
    .put("audioConfig", JSONObject().put("audioEncoding", "MP3"))
    .toString()

/** El MP3 de la respuesta, o null si no trae audio. */
fun parseVoice(body: String): ByteArray? = try {
    JSONObject(body).optString("audioContent").decodeBase64()?.toByteArray()?.takeIf { it.isNotEmpty() }
} catch (e: JSONException) {
    null
}

/** Google no quiso generar el audio. [status] es el código HTTP. */
class VoiceException(val status: Int) : IOException("Voz: código $status")

/** Voz Chirp 3 HD de Google Cloud. Solo se usa si hay clave guardada. */
class CloudVoice(context: Context) {
    private val keys = ApiKeyStore(context, KeyKind.VOICE)
    private val usage = context.applicationContext.getSharedPreferences("voice_usage", Context.MODE_PRIVATE)

    /** MP3 de [text]; null si no hay clave o se llegó al tope del mes. */
    suspend fun synthesize(text: String, voice: String): ByteArray? = runInterruptible(Dispatchers.IO) {
        val key = keys.read() ?: return@runInterruptible null
        if (!count(text.length)) return@runInterruptible null
        val request = Request.Builder()
            .url("https://texttospeech.googleapis.com/v1/text:synthesize")
            .header("X-Goog-Api-Key", key)
            .post(voiceRequest(text, voiceLanguage(Locale.getDefault()), voice).toRequestBody("application/json".toMediaType()))
            .build()
        http.newCall(request).execute().use {
            if (!it.isSuccessful) throw VoiceException(it.code)
            parseVoice(it.body?.string().orEmpty()) ?: throw VoiceException(it.code)
        }
    }

    private fun count(chars: Int): Boolean {
        val before = VoiceUsage(usage.getString("month", null).orEmpty(), usage.getInt("chars", 0))
        val after = addUsage(before, YearMonth.now().toString(), chars) ?: return false
        return usage.edit().putString("month", after.month).putInt("chars", after.chars).commit()
    }

    private companion object {
        /** Corto: si Google tarda, es mejor contestar ya con la voz de la TV. */
        val http: OkHttpClient by lazy { OkHttpClient.Builder().callTimeout(8, TimeUnit.SECONDS).build() }
    }
}
