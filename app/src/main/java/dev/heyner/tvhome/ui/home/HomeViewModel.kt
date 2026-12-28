package dev.heyner.tvhome.ui.home

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.heyner.tvhome.data.AppArt
import dev.heyner.tvhome.data.AppArtCache
import dev.heyner.tvhome.data.AppPrefs
import dev.heyner.tvhome.data.Backup
import dev.heyner.tvhome.data.decodeBackup
import dev.heyner.tvhome.data.encodeBackup
import dev.heyner.tvhome.data.restoredPrefs
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import dev.heyner.tvhome.data.BackdropMode
import dev.heyner.tvhome.data.AppsRepository
import dev.heyner.tvhome.data.Prefs
import dev.heyner.tvhome.data.HomeSettings
import dev.heyner.tvhome.data.NetworkState
import dev.heyner.tvhome.data.SettingsStore
import dev.heyner.tvhome.data.confirmSeen
import dev.heyner.tvhome.data.continueWatching
import dev.heyner.tvhome.data.dismiss
import dev.heyner.tvhome.data.setBlocked
import dev.heyner.tvhome.data.gridApps
import dev.heyner.tvhome.data.hideApp
import dev.heyner.tvhome.data.moveApp
import dev.heyner.tvhome.data.orderApps
import dev.heyner.tvhome.data.reconcile
import dev.heyner.tvhome.data.showApp
import dev.heyner.tvhome.data.TvContentRepository
import dev.heyner.tvhome.data.model.AppEntry
import dev.heyner.tvhome.data.model.ContentItem
import dev.heyner.tvhome.data.model.TvContentResult
import dev.heyner.tvhome.ui.backdrop.BackdropRepository
import dev.heyner.tvhome.ui.backdrop.BackdropRequest
import dev.heyner.tvhome.ui.backdrop.BackdropState
import dev.heyner.tvhome.ui.backdrop.BackdropStyle
import dev.heyner.tvhome.ui.backdrop.PhotoBackdrop
import dev.heyner.tvhome.ui.backdrop.backdropStates
import dev.heyner.tvhome.ui.backdrop.photoSlots
import java.util.TimeZone
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = AppsRepository(app)
    private val network = NetworkState(app)

    /** ¿Hay conexión? true al arrancar, hasta que la red diga otra cosa. */
    val online: StateFlow<Boolean> = network.online
    private val tvContent = TvContentRepository(app, viewModelScope)

    /** Caché del contenido de TvProvider por paquete. null = aún no cargado. */
    val content: StateFlow<TvContentResult?> = tvContent.content

    private val prefs = Prefs(app)
    private val settingsStore = SettingsStore(app)

    /** Ajustes de HeynerTV. Vale los de fábrica hasta que se lee el DataStore. */
    val settings: StateFlow<HomeSettings> =
        settingsStore.settings.stateIn(viewModelScope, SharingStarted.Eagerly, HomeSettings())

    /** Todas las apps con ícono de TV (null = aún no cargadas). */
    private val installed = MutableStateFlow<List<AppEntry>?>(null)

    private val mobileApps = MutableStateFlow<List<AppEntry>>(emptyList())

    /** Todas las apps instaladas, para la parrilla. */
    val gridApps: StateFlow<List<AppEntry>> =
        combine(installed.filterNotNull(), mobileApps) { tv, mobile -> gridApps(tv, mobile) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Preferencias ya ajustadas a lo instalado ahora. */
    private val appPrefs: StateFlow<AppPrefs?> =
        combine(installed.filterNotNull(), prefs.apps) { inst, p -> reconcile(p, inst.map { it.packageName }) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())

    /** Apps visibles de la fila, en el orden del usuario. */
    val apps: StateFlow<List<AppEntry>> = _apps.asStateFlow()

    /** Todas las apps para el diálogo "Apps", en el orden guardado (no cambia al alternar). */
    val allApps: StateFlow<List<AppToggle>> =
        combine(installed.filterNotNull(), appPrefs.filterNotNull()) { inst, p ->
            val byPkg = inst.associateBy { it.packageName }
            p.order.mapNotNull { pkg -> byPkg[pkg]?.let { AppToggle(it, visible = pkg !in p.hidden) } }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val focus = HomeFocus()

    /** App enfocada en el dock. No cambia con el foco en la tira o en el engranaje. */
    val focusedPackage: StateFlow<String?> = focus.focusedPackage
    val focusArea: StateFlow<FocusArea> = focus.area

    /**
     * Tira de la app enfocada, con debounce de 250 ms sobre el foco. Espera a leer los ajustes
     * (flujo del store, no [settings]) para no mostrar un instante una tira oculta.
     */
    val shelf: StateFlow<ShelfState> = shelfStates(
        focus.focusedPackage,
        combine(tvContent.content, settingsStore.settings) { r, s ->
            filterSections(r, s.showRecommendations)
        },
    )
        .stateIn(viewModelScope, SharingStarted.Eagerly, ShelfState.Loading)

    /** "Seguir viendo" de todas las apps visibles, para la fila de abajo; vacía si está apagada. */
    val resume: StateFlow<List<ContentItem>> =
        combine(tvContent.content, _apps, settingsStore.settings, prefs.resume, prefs.localWatch) { r, apps, s, p, local ->
            if (!s.showContinueWatching) return@combine emptyList()
            resumeItems(r, apps.map { it.packageName }, p, local.takeIf { s.continueLocalOnly })
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Apps del dock para el diálogo "Apps en Seguir viendo". */
    val resumeApps: StateFlow<List<AppToggle>> =
        combine(_apps, prefs.resume) { apps, p -> apps.map { AppToggle(it, visible = it.packageName !in p.blocked) } }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Quita un título de "Seguir viendo" hasta que se vea de nuevo. */
    fun dismissResume(item: ContentItem) {
        val published = continueWatching(tvContent.content.value)
        viewModelScope.launch { prefs.updateResume { dismiss(it, item, published) } }
    }

    fun setResumeVisible(pkg: String, visible: Boolean) {
        viewModelScope.launch { prefs.updateResume { setBlocked(it, pkg, !visible) } }
    }

    /** Banners e íconos del dock, compartidos con el fondo. */
    private val artCache = AppArtCache()

    /** Imagen de [app], rasterizada fuera del hilo principal (una vez por versión de la app). */
    suspend fun art(app: AppEntry): AppArt = artCache.get(app)

    /** Imagen de [app] si ya está en caché, sin esperar. */
    fun peekArt(app: AppEntry): AppArt? = artCache.peek(app)

    private val backdrops = BackdropRepository(PhotoBackdrop { getApplication<Application>().getExternalFilesDir(null) })
    private val visible = MutableStateFlow(true)
    private val _backdrop = MutableStateFlow<BackdropState>(BackdropState.Default)

    /** Fondo de la app enfocada, con debounce de 400 ms; un cambio de foco cancela la generación. */
    val backdrop: StateFlow<BackdropState> = _backdrop.asStateFlow()

    private val _homeAssigned = MutableStateFlow(true)

    /** ¿El botón Home abre TvHome? (servicio de accesibilidad activo). false → aviso en la barra. */
    val homeAssigned: StateFlow<Boolean> = _homeAssigned.asStateFlow()

    private val _homeInTvHome = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Home pulsado estando ya en TvHome: el foco vuelve a la primera app del dock. */
    val homeInTvHome: SharedFlow<Unit> = _homeInTvHome

    private val _openSettingsPending = MutableStateFlow(false)

    /**
     * Pedido pendiente de abrir el panel de Ajustes (mantener HOME → "Ajustes de HeynerTV").
     * StateFlow y no evento: en un arranque en frío llega antes de que la pantalla escuche.
     */
    val openSettingsPending: StateFlow<Boolean> = _openSettingsPending.asStateFlow()

    fun openSettings() {
        _openSettingsPending.value = true
    }

    fun onOpenSettingsHandled() {
        _openSettingsPending.value = false
    }

    fun setHomeAssigned(assigned: Boolean) {
        _homeAssigned.value = assigned
    }

    fun onHomeInTvHome() {
        _homeInTvHome.tryEmit(Unit)
    }

    private fun appEntry(pkg: String): AppEntry? = _apps.value.firstOrNull { it.packageName == pkg }

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            Log.i(TAG, "Cambio de paquetes: ${intent.action} ${intent.data}")
            // Una actualización emite REMOVED (replacing) y luego ADDED: no tratarla como
            // desinstalación, o la app saldría de las preferencias y perdería su sitio.
            if (intent.action == Intent.ACTION_PACKAGE_REMOVED &&
                intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)
            ) {
                return
            }
            reload()
        }
    }

    init {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            app.registerReceiver(packageReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            app.registerReceiver(packageReceiver, filter)
        }
        viewModelScope.launch {
            combine(installed.filterNotNull(), appPrefs.filterNotNull()) { inst, p -> orderApps(inst, p) }
                .collect { _apps.value = it }
        }
        reload()
        reloadContent()
        viewModelScope.launch {
            val requests = combine(focus.focusedPackage, backdropStyle()) { pkg, style ->
                pkg?.let { BackdropRequest(it, style) }
            }
            backdropStates(requests) { r -> backdrops.get(r.packageName, bannerFor(r.packageName, r.style), r.style) }
                .collect { _backdrop.value = it }
        }
        pregenerateFirstBackdrop()
        // Recuerda lo visto aquí en cuanto la app lo publica.
        viewModelScope.launch {
            combine(tvContent.content, prefs.localWatch, prefs.resume) { r, local, p -> Triple(continueWatching(r), local, p) }
                .collect { (published, local, p) ->
                    if (confirmSeen(local, published, p) != local) prefs.updateLocalWatch { confirmSeen(it, published, p) }
                }
        }
        // Precarga las imágenes del dock en su orden; una lista nueva corta la anterior.
        viewModelScope.launch {
            _apps.collectLatest { list -> list.forEach { artCache.get(it) } }
        }
    }

    /** Banner para el fondo; "Negro" no lo necesita. */
    private suspend fun bannerFor(pkg: String, style: BackdropStyle) =
        if (style.mode == BackdropMode.BLACK) null else appEntry(pkg)?.let { artCache.get(it).banner }

    /**
     * Genera el fondo de la primera app en cuanto hay apps, sin esperar el debounce,
     * para que la pantalla inicial no se quede con el degradado genérico.
     */
    private fun pregenerateFirstBackdrop() {
        viewModelScope.launch {
            val first = _apps.first { it.isNotEmpty() }.first().packageName
            val style = backdropStyle().first()
            val state = backdrops.get(first, bannerFor(first, style), style)
            val pkg = focus.focusedPackage.value
            if (_backdrop.value == BackdropState.Default && (pkg == null || pkg == first)) {
                _backdrop.value = state
            }
        }
    }

    /** Estilo del fondo según los ajustes guardados (espera a leerlos) y el turno de la foto. */
    private fun backdropStyle(): Flow<BackdropStyle> =
        combine(settingsStore.settings, visible) { s, shown -> s to shown }
            .flatMapLatest { (s, shown) ->
                // Oculta no cambia de foto; al volver a la pantalla se pone al día.
                if (!shown) return@flatMapLatest emptyFlow()
                val hours = if (s.backdropMode == BackdropMode.PHOTO) s.photoRotation.hours else 0
                photoSlots(hours) { System.currentTimeMillis().let { it + TimeZone.getDefault().getOffset(it) } }
                    .map { BackdropStyle(s.backdropMode, s.backdropIntensity, it) }
            }
            .distinctUntilChanged()

    /** Relee TvProvider (al iniciar y cuando se concede el permiso). */
    fun reloadContent() {
        viewModelScope.launch { tvContent.load() }
    }

    /** ¿HeynerTV está en pantalla? Oculta no relee TvProvider. */
    fun setVisible(visible: Boolean) {
        this.visible.value = visible
        tvContent.setActive(visible)
    }

    fun reload() {
        viewModelScope.launch {
            val inst = repo.loadInstalled()
            installed.value = inst
            // Guarda el resultado de ajustar (primera ejecución, apps nuevas o desinstaladas).
            updatePrefs { it }
            mobileApps.value = repo.loadMobile()
        }
    }

    /** Mueve una app del dock ([delta] = -1 izquierda, +1 derecha). */
    fun moveApp(pkg: String, delta: Int) = updatePrefs { moveApp(it, pkg, delta) }

    /** Interruptor del diálogo "Apps". */
    fun setAppVisible(pkg: String, visible: Boolean) =
        updatePrefs { if (visible) showApp(it, pkg) else hideApp(it, pkg) }

    private fun updatePrefs(change: (AppPrefs) -> AppPrefs) {
        val pkgs = installed.value?.map { it.packageName } ?: return
        viewModelScope.launch { prefs.update { change(reconcile(it, pkgs)) } }
    }

    /** Cambia un ajuste (pantalla de Ajustes). Se guarda al momento. */
    fun updateSettings(next: HomeSettings) {
        viewModelScope.launch { settingsStore.update { next } }
    }

    fun resetSettings() {
        viewModelScope.launch { settingsStore.reset() }
    }

    /** Archivo de la copia; null si el almacenamiento externo no está disponible. */
    private fun backupFile(): File? = externalFile(BACKUP_FILE)

    private fun externalFile(name: String): File? =
        getApplication<Application>().getExternalFilesDir(null)?.let { File(it, name) }

    /** Guarda el orden y los ajustes en [backupFile]. Devuelve la ruta, o null si falla. */
    suspend fun exportBackup(): String? {
        val apps = appPrefs.filterNotNull().first()
        val text = encodeBackup(Backup(apps, settingsStore.settings.first(), prefs.resume.first().blocked))
        return withContext(Dispatchers.IO) {
            runCatching { backupFile()?.apply { writeText(text) }?.absolutePath }
                .onFailure { Log.w(TAG, "No se pudo exportar la copia", it) }
                .getOrNull()
        }
    }

    /**
     * Restaura una copia de [backupFile]. Una copia dañada, de otra versión o sin ninguna app
     * visible instalada no cambia nada.
     */
    suspend fun importBackup(): ImportResult {
        val text = withContext(Dispatchers.IO) {
            runCatching { backupFile()?.takeIf { it.isFile }?.readText() }.getOrNull()
        } ?: return ImportResult.MISSING
        val backup = decodeBackup(text) ?: return ImportResult.INVALID
        val pkgs = installed.filterNotNull().first().map { it.packageName }
        val restored = restoredPrefs(backup.apps, pkgs) ?: return ImportResult.INVALID
        prefs.update { restored }
        settingsStore.update { backup.settings }
        backup.resumeBlocked?.let { blocked -> prefs.updateResume { it.copy(blocked = blocked) } }
        return ImportResult.OK
    }

    fun onAppFocused(packageName: String) = focus.onDockFocused(packageName)

    fun onShelfItemFocused(item: ContentItem) = focus.onShelfFocused(item)

    fun onResumeFocused() = focus.onResumeFocused()

    fun onAppsCardFocused() = focus.onAppsCardFocused()

    fun onSettingsFocused() = focus.onSettingsFocused()

    override fun onCleared() {
        tvContent.close()
        network.close()
        getApplication<Application>().unregisterReceiver(packageReceiver)
    }

    companion object {
        const val TAG = "TvHome"
        const val BACKUP_FILE = "heynertv-backup.txt"
    }
}

/** Resultado de "Importar copia". */
enum class ImportResult { OK, MISSING, INVALID }

/** Fila del diálogo "Apps". */
data class AppToggle(val app: AppEntry, val visible: Boolean)
