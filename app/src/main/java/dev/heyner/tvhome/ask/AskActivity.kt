package dev.heyner.tvhome.ask

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import dev.heyner.tvhome.R
import dev.heyner.tvhome.data.AppsRepository
import dev.heyner.tvhome.data.gridApps
import dev.heyner.tvhome.ui.theme.TvHomeTheme
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Lo que muestra la pantalla de preguntas. */
sealed interface AskState {
    data object Idle : AskState
    data object NeedsKey : AskState
    /** [searching]: está consultando catálogos. */
    data class Thinking(val question: String, val searching: Boolean = false) : AskState

    /** [notice] es el id de un aviso, o null. */
    data class Answered(val question: String, val answer: String, val titles: List<FoundTitle>, val notice: Int?) : AskState

    /** [message] es el id de un string; [status], el código HTTP si ayuda a entender el fallo. */
    data class Problem(val question: String?, val message: Int, val status: Int? = null) : AskState
}

/**
 * "Preguntar a Claude": escucha con la pantalla de voz del sistema y muestra la respuesta.
 * Ni la pregunta ni la respuesta se guardan.
 */
class AskActivity : ComponentActivity() {
    private var state by mutableStateOf<AskState>(AskState.Idle)
    private var hasCatalog by mutableStateOf(false)
    private val keys by lazy { ApiKeyStore(this, KeyKind.CLAUDE) }
    private val tmdbKeys by lazy { ApiKeyStore(this, KeyKind.TMDB) }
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
                AskScreen(
                    state = state,
                    hasCatalog = hasCatalog,
                    onAsk = ::listen,
                    onEnterKey = { startActivity(ApiKeyActivity.intent(this, it)) },
                    onOpenApp = ::openApp,
                )
            }
        }
        if (savedInstanceState == null) listen()
    }

    override fun onResume() {
        super.onResume()
        hasCatalog = tmdbKeys.hasKey()
        if (state == AskState.NeedsKey && keys.hasKey()) state = AskState.Idle
    }

    private fun openApp(app: WatchApp) {
        val launch = packageManager.getLeanbackLaunchIntentForPackage(app.packageName)
            ?: packageManager.getLaunchIntentForPackage(app.packageName)
        try {
            startActivity(launch ?: throw ActivityNotFoundException())
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, getString(R.string.ask_app_failed, app.label), Toast.LENGTH_SHORT).show()
        }
    }

    /** Catálogos del país de la TV, con la app instalada de cada título. null sin clave de TMDB. */
    private fun lookup(): TitleLookup? {
        val key = tmdbKeys.read() ?: return null
        val locale = Locale.getDefault()
        // TMDB apenas tiene fichas en es-CO, es-AR…: para América se usa su español de México.
        val language = if (locale.language == "es" && locale.country != "ES") "es-MX" else locale.toLanguageTag()
        val tmdb = TmdbClient(client.http, key, locale.country, language)
        val repository = AppsRepository(this)
        return TitleLookup { queries ->
            val installed = gridApps(repository.loadInstalled(), repository.loadMobile()).map { WatchApp(it.packageName, it.label) }
            tmdb.find(queries).map { it.copy(app = matchApp(it.streaming, installed)) }
        }
    }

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
            val lookup = lookup()
            val system = systemPrompt(LocalDate.now().toString(), Locale.getDefault().displayCountry, lookup != null)
            val result = client.ask(key, question, system, lookup) { state = AskState.Thinking(question, searching = true) }
            state = when (result) {
                is AskResult.Answer -> AskState.Answered(question, result.text, result.titles, noticeFor(result.catalogError))
                is AskResult.Failed -> AskState.Problem(
                    question,
                    messageFor(result.reason),
                    result.status.takeIf { result.reason == AskError.OTHER },
                )
            }
        }
    }

    private fun noticeFor(error: CatalogException?): Int? = when (error?.badKey) {
        null -> null
        true -> R.string.ask_tmdb_bad_key
        false -> R.string.ask_tmdb_down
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
