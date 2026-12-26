package dev.heyner.tvhome.ask

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import dev.heyner.tvhome.R
import dev.heyner.tvhome.ui.theme.TvHomeTheme
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Lo que muestra la pantalla de preguntas. */
sealed interface AskState {
    data object Idle : AskState
    data object NeedsKey : AskState
    data class Thinking(val question: String) : AskState
    data class Answered(val question: String, val answer: String) : AskState
    /** [message] es el id de un string. */
    data class Problem(val question: String?, val message: Int) : AskState
}

/**
 * "Preguntar a Claude": escucha con la pantalla de voz del sistema y muestra la respuesta.
 * Ni la pregunta ni la respuesta se guardan.
 */
class AskActivity : ComponentActivity() {
    private var state by mutableStateOf<AskState>(AskState.Idle)
    private val keys by lazy { ApiKeyStore(this) }
    private var asking: Job? = null

    private val speech = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val said = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (said.isNullOrBlank()) state = AskState.Problem(null, R.string.ask_not_heard) else ask(said)
    }

    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) openSpeech() else state = AskState.Problem(null, R.string.ask_no_mic)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TvHomeTheme {
                AskScreen(state = state, onAsk = ::listen, onEnterKey = ::enterKey)
            }
        }
        if (savedInstanceState == null) listen()
    }

    override fun onResume() {
        super.onResume()
        if (state == AskState.NeedsKey && keys.hasKey()) state = AskState.Idle
    }

    private fun enterKey() = startActivity(Intent(this, ApiKeyActivity::class.java))

    private fun listen() {
        asking?.cancel()
        when {
            !keys.hasKey() -> state = AskState.NeedsKey
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> openSpeech()
            else -> micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun openSpeech() {
        state = AskState.Idle
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            .putExtra(RecognizerIntent.EXTRA_PROMPT, getString(R.string.ask_prompt))
        try {
            speech.launch(intent)
        } catch (e: ActivityNotFoundException) {
            state = AskState.Problem(null, R.string.ask_no_speech)
        }
    }

    private fun ask(question: String) {
        val key = keys.read()
        if (key == null) {
            // Ya no se puede descifrar: se pide de nuevo.
            keys.clear()
            state = AskState.NeedsKey
            return
        }
        state = AskState.Thinking(question)
        asking = lifecycleScope.launch {
            val system = systemPrompt(LocalDate.now().toString(), Locale.getDefault().displayCountry)
            state = when (val result = client.ask(key, question, system)) {
                is AskResult.Answer -> AskState.Answered(question, result.text)
                is AskResult.Failed -> AskState.Problem(question, messageFor(result.reason))
            }
        }
    }

    private fun messageFor(error: AskError): Int = when (error) {
        AskError.BAD_KEY -> R.string.ask_bad_key
        AskError.NO_CREDIT -> R.string.ask_no_credit
        AskError.BUSY -> R.string.ask_busy
        AskError.NETWORK -> R.string.ask_network
        AskError.REFUSED -> R.string.ask_refused
        AskError.OTHER -> R.string.ask_failed
    }

    private companion object {
        val client by lazy { ClaudeClient() }
    }
}
