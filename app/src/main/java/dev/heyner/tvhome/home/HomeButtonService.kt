package dev.heyner.tvhome.home

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import dev.heyner.tvhome.MainActivity
import dev.heyner.tvhome.data.HomeLongPressAction
import dev.heyner.tvhome.data.Prefs
import dev.heyner.tvhome.data.SettingsStore
import dev.heyner.tvhome.data.WatchSession
import dev.heyner.tvhome.data.addSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import dev.heyner.tvhome.openSystemSettings

/**
 * Toma el botón Home (decisión de P6: A con B de respaldo).
 *  - A (tecla, principal): filtra KEYCODE_HOME. Pulsación corta → abre TvHome al soltar
 *    (instantáneo, launcherx ni se inicia). Mantener 0,5 s → lo que diga el ajuste "Mantener
 *    HOME" (por defecto, los Ajustes del sistema, como el engranaje). Cualquier otra tecla pasa sin tocar (`onKeyEvent` devuelve false).
 *  - B (ventana, respaldo): si aun así aparece la pantalla de inicio de launcherx (p. ej. con
 *    el HOME inyectado por ADB, que no pasa por el filtro de teclas), abre TvHome encima.
 *  - Además anota cuándo está abierta cada app, para que "Seguir viendo" muestre solo lo visto
 *    en este dispositivo ([WatchTracker]). Se guarda solo en la TV.
 */
class HomeButtonService : AccessibilityService() {

    private var lastWindowLaunch = 0L
    private val foreground = ForegroundTracker(self = "dev.heyner.tvhome")

    private val watch = WatchTracker(self = "dev.heyner.tvhome")
    private var screenRegistered = false
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val now = System.currentTimeMillis()
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF, Intent.ACTION_DREAMING_STARTED -> save(watch.onIdle(now))
                Intent.ACTION_SCREEN_ON, Intent.ACTION_DREAMING_STOPPED ->
                    if (getSystemService(PowerManager::class.java).isInteractive) watch.onAwake(now)
            }
        }
    }

    private val longPress = HomeLongPress()
    private val handler = Handler(Looper.getMainLooper())
    private val longPressTimeout = Runnable {
        if (longPress.onTimeout() != HomeLongPress.Action.None) act(longPressAction(longPressSetting))
    }

    /** Ajuste "Mantener HOME", leído del mismo DataStore que la app (mismo proceso). */
    @Volatile private var longPressSetting = HomeLongPressAction.SYSTEM_SETTINGS
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onServiceConnected() {
        super.onServiceConnected()
        connected = this
        if (!screenRegistered) {
            // Avisos del sistema: llegan aunque el receptor no esté exportado.
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_DREAMING_STARTED)
                addAction(Intent.ACTION_DREAMING_STOPPED)
            }
            ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            screenRegistered = true
        }
        scope.launch {
            SettingsStore(this@HomeButtonService).settings
                .map { it.homeLongPress }
                .distinctUntilChanged()
                .collect { longPressSetting = it }
        }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_HOME) return false
        // Se consumen DOWN y UP para que el sistema no abra launcherx.
        when (event.action) {
            KeyEvent.ACTION_DOWN -> act(longPress.onDown(event.repeatCount))
            KeyEvent.ACTION_UP -> {
                handler.removeCallbacks(longPressTimeout)
                act(longPress.onUp())
            }
        }
        return true
    }

    private fun act(action: HomeLongPress.Action) {
        when (action) {
            HomeLongPress.Action.StartTimer ->
                handler.postDelayed(longPressTimeout, HomeLongPress.LONG_PRESS_MS)
            HomeLongPress.Action.OpenHome -> launchHome("A")
            HomeLongPress.Action.OpenSettings -> {
                Log.i(TAG, "A: HOME largo → Ajustes")
                openSystemSettings(this)
            }
            HomeLongPress.Action.OpenAppSettings -> {
                Log.i(TAG, "A: HOME largo → Ajustes de HeynerTV")
                startActivity(
                    Intent(this, MainActivity::class.java)
                        .setAction(ACTION_OPEN_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
                )
            }
            HomeLongPress.Action.None -> Unit
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        foreground.onWindow(event.packageName?.toString(), paneChange = event.contentChangeTypes != 0)
        trackApp(event)
        if (event.packageName?.toString() != LAUNCHERX) return
        // Solo la pantalla de inicio de launcherx. Otras pantallas suyas (p. ej. la respuesta de
        // Gemini, `gemini.chat.ChatActivity`) no se tapan.
        if (event.className?.toString() != LAUNCHERX_HOME) return
        // launcherx emite 2 eventos por cada HOME (~60 ms entre sí): uno basta.
        val now = SystemClock.uptimeMillis()
        if (now - lastWindowLaunch < WINDOW_DEBOUNCE_MS) return
        lastWindowLaunch = now
        launchHome("B")
    }

    /**
     * Solo cuentan las apps de TV: el teclado, el volumen o el asistente salen encima de la app
     * sin cerrarla, y al quitarse no siempre avisan de que ella vuelve al frente.
     */
    private fun trackApp(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString() ?: return
        if (event.contentChangeTypes != 0 || pkg in ForegroundTracker.DEFAULT_IGNORED) return
        if (pkg != packageName && packageManager.getLeanbackLaunchIntentForPackage(pkg) == null) return
        save(watch.onApp(pkg, System.currentTimeMillis()))
    }

    private fun save(session: WatchSession?) {
        if (session == null) return
        scope.launch { Prefs(this@HomeButtonService).updateLocalWatch { addSession(it, session) } }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (connected === this) connected = null
        handler.removeCallbacks(longPressTimeout)
        if (screenRegistered) unregisterReceiver(screenReceiver)
        scope.cancel()
        super.onDestroy()
    }

    private fun launchHome(from: String) {
        val inTvHome = foreground.inSelf()
        Log.i(TAG, "$from: HOME → TvHome (desde TvHome=$inTvHome)")
        startActivity(
            Intent(this, MainActivity::class.java)
                .setAction(ACTION_HOME)
                .putExtra(EXTRA_FROM_TVHOME, inTvHome)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
        )
    }

    companion object {
        /** El servicio activo (mismo proceso y hilo principal que la app); null si está apagado. */
        private var connected: HomeButtonService? = null

        /** Suspender necesita Android 9 o posterior. */
        val canSuspend: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P

        /** Apaga la pantalla como el botón de encendido. false si el servicio no está activo. */
        fun suspendDevice(): Boolean = canSuspend &&
            connected?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) == true

        const val TAG = "TvHomeHome"
        const val ACTION_HOME = "dev.heyner.tvhome.HOME"
        const val ACTION_OPEN_SETTINGS = "dev.heyner.tvhome.OPEN_SETTINGS"
        const val EXTRA_FROM_TVHOME = "from_tvhome"
        private const val LAUNCHERX = "com.google.android.apps.tv.launcherx"
        private const val LAUNCHERX_HOME = "com.google.android.apps.tv.launcherx.home.HomeActivity"
        private const val WINDOW_DEBOUNCE_MS = 250L
    }
}
