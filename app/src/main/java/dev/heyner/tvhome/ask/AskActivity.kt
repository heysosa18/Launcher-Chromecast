package dev.heyner.tvhome.ask

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import dev.heyner.tvhome.R
import dev.heyner.tvhome.data.AppsRepository
import dev.heyner.tvhome.data.HomeSettings
import dev.heyner.tvhome.data.SettingsStore
import dev.heyner.tvhome.data.gridApps
import dev.heyner.tvhome.ui.theme.TvHomeTheme
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Lo que muestra el popup. */
sealed interface AskState {
    /** [partial]: lo entendido hasta ahora. */
    data class Listening(val partial: String = "") : AskState
    data object NeedsKey : AskState

    /** [searching]: está consultando catálogos. */
    data class Thinking(val question: String, val searching: Boolean = false) : AskState

    /** [notice] es el id de un aviso, o null. */
    data class Answered(val question: String, val answer: String, val titles: List<FoundTitle>, val notice: Int?) : AskState

    /** [message] es el id de un string; [status], el código HTTP si ayuda a entender el fallo. */
    data class Problem(val question: String?, val message: Int, val status: Int? = null) : AskState
}

/**
 * "Preguntar a Claude": popup sobre lo que haya en pantalla. Escucha, consulta y responde en texto
 * y en voz alta. Se abre desde la barra superior o con el botón de micrófono del control, si
 * HeynerTV es el asistente de la TV (scripts/use-claude-mic.ps1); otra pulsación pregunta de nuevo.
 * El hilo ([Conversation]) vive solo en memoria: nada se guarda en disco.
 */
class AskActivity : ComponentActivity() {
    private var state by mutableStateOf<AskState>(AskState.Listening())
    private var hasCatalog by mutableStateOf(false)
    private var level by mutableFloatStateOf(0f)
    private val keys by lazy { ApiKeyStore(this, KeyKind.CLAUDE) }
    private val tmdbKeys by lazy { ApiKeyStore(this, KeyKind.TMDB) }
    private var asking: Job? = null
    private lateinit var output: VoiceOutput

    /** Se abrió otra pantalla propia o la voz del sistema: al volver, el popup debe seguir. */
    private var childOpen = false

    private val input by lazy {
        VoiceInput(
            context = this,
            onPartial = { state = AskState.Listening(it) },
            onLevel = { level = it },
            onResult = ::onHeard,
            onUnavailable = ::openSystemSpeech,
        )
    }

    private val systemSpeech = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        childOpen = false
        onHeard(result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull())
    }

    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) input.start() else state = AskState.Problem(null, R.string.ask_no_mic)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        output = VoiceOutput(this, lifecycleScope) { status ->
            Toast.makeText(this, getString(R.string.ask_voice_rejected, status), Toast.LENGTH_LONG).show()
        }
        setContent {
            val font by remember { SettingsStore(this).settings.map { it.font } }.collectAsState(HomeSettings().font)
            TvHomeTheme(font = font) {
                AskPopup(
                    state = state,
                    level = { level },
                    hasCatalog = hasCatalog,
                    onAsk = ::listen,
                    onNewThread = {
                        thread.clear()
                        listen()
                    },
                    onEnterKey = {
                        childOpen = true
                        startActivity(ApiKeyActivity.intent(this, it))
                    },
                    onOpenApp = ::openApp,
                )
            }
        }
        listen()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        listen()
    }

    override fun onResume() {
        super.onResume()
        hasCatalog = tmdbKeys.hasKey()
        val back = childOpen
        childOpen = false
        if (back && state == AskState.NeedsKey && keys.hasKey()) listen()
    }

    override fun onStop() {
        super.onStop()
        input.stop()
        output.stop()
        // Al ir a otra app o a Home no queda nada escuchando ni hablando detrás.
        if (!childOpen) finish()
    }

    override fun onDestroy() {
        input.stop()
        output.release()
        super.onDestroy()
    }

    private fun listen() {
        asking?.cancel()
        output.stop()
        input.stop()
        level = 0f
        if (!keys.hasKey()) {
            state = AskState.NeedsKey
            return
        }
        state = AskState.Listening()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            input.start()
        } else {
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    /** Último recurso: la pantalla de voz de Google. */
    private fun openSystemSpeech() {
        childOpen = true
        try {
            systemSpeech.launch(speechIntent().putExtra(RecognizerIntent.EXTRA_PROMPT, getString(R.string.ask_prompt)))
        } catch (e: ActivityNotFoundException) {
            childOpen = false
            state = AskState.Problem(null, R.string.ask_no_speech)
        }
    }

    private fun onHeard(said: String?) {
        if (said.isNullOrBlank()) state = AskState.Problem(null, R.string.ask_not_heard) else ask(said)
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
            val result = client.ask(key, question, system, lookup, thread.recent()) { state = AskState.Thinking(question, searching = true) }
            state = when (result) {
                is AskResult.Answer -> {
                    thread.add(Exchange(question, result.text, result.titles))
                    output.speak(result.text, SettingsStore(this@AskActivity).settings.first().claudeVoice.label)
                    AskState.Answered(question, result.text, result.titles, noticeFor(result.catalogError))
                }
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

        /** Fuera de la pantalla: el hilo sigue al cerrar y volver a abrir el popup. */
        val thread = Conversation(SystemClock::elapsedRealtime)
    }
}
