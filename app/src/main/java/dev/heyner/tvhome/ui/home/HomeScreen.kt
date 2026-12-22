package dev.heyner.tvhome.ui.home

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.heyner.tvhome.R
import dev.heyner.tvhome.data.HomeSettings
import dev.heyner.tvhome.data.model.AppEntry
import dev.heyner.tvhome.openAccessibilitySettings
import dev.heyner.tvhome.openSystemSettings
import dev.heyner.tvhome.data.model.ContentItem
import dev.heyner.tvhome.ui.backdrop.BackdropState
import dev.heyner.tvhome.ui.theme.HomeBackground
import dev.heyner.tvhome.ui.theme.Overscan
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(viewModel: HomeViewModel) {
    val apps by viewModel.apps.collectAsState()
    val shelf by viewModel.shelf.collectAsState()
    val homeAssigned by viewModel.homeAssigned.collectAsState()
    val allApps by viewModel.allApps.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val online by viewModel.online.collectAsState()
    // Menú de una app (mantener OK sobre ella), modo mover (P8) y diálogo "Apps" (mantener OK en
    // el engranaje).
    var menuPkg by remember { mutableStateOf<String?>(null) }
    var movingPkg by remember { mutableStateOf<String?>(null) }
    val moveKeys = remember { arrayOfNulls<MoveModeKeys>(1) }
    // Posición de la fila antes del último movimiento (índice, desplazamiento). Sin estado de Compose.
    val scrollBeforeMove = remember { arrayOfNulls<Pair<Int, Int>>(1) }
    var showAppsDialog by remember { mutableStateOf(false) }
    var showGearMenu by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val settingsFocus = remember { FocusRequester() }
    val shelfFocus = remember { FocusRequester() }
    val appFocus = remember { mutableMapOf<String, FocusRequester>() }
    val requesterFor: (String) -> FocusRequester = { pkg -> appFocus.getOrPut(pkg) { FocusRequester() } }

    val returnToDock: () -> FocusRequester = {
        // La misma app que tenía el foco (o la primera, p. ej. si la desinstalaron).
        dockReturnPackage(viewModel.focusedPackage.value, apps.map { it.packageName })
            ?.let(requesterFor) ?: FocusRequester.Default
    }
    // App que la tira muestra de verdad (tras el fundido). Sin estado de Compose: no recompone.
    val displayedShelf = remember { arrayOfNulls<String>(1) }
    // ¿La tira mostrada es la de la app enfocada y tiene pósters?
    val shelfReady: () -> Boolean = {
        val s = viewModel.shelf.value
        s is ShelfState.Content && s.packageName == viewModel.focusedPackage.value &&
            displayedShelf[0] == s.packageName
    }
    // ARRIBA desde el dock: primer póster; sin contenido → engranaje. Durante el debounce
    // (la tira aún es de otra app) no se mueve, para no entrar en la tira equivocada.
    val upFromDock: () -> FocusRequester = {
        val s = viewModel.shelf.value
        when {
            shelfReady() -> shelfFocus
            s.packageName != null && s.packageName != viewModel.focusedPackage.value -> FocusRequester.Cancel
            s is ShelfState.Content && displayedShelf[0] != s.packageName -> FocusRequester.Cancel
            else -> settingsFocus
        }
    }
    // ABAJO desde el engranaje: la tira si hay contenido; si no, la app del dock.
    val downFromSettings: () -> FocusRequester = { if (shelfReady()) shelfFocus else returnToDock() }

    // BACK: con el foco en la tira o el engranaje vuelve a la app del dock; en el dock no hace
    // nada (un launcher no se cierra).
    BackHandler(enabled = true) {
        if (viewModel.focusArea.value != FocusArea.Dock) {
            runCatching { returnToDock().requestFocus() }
                .onFailure { Log.w(HomeViewModel.TAG, "BACK: no se pudo volver al dock", it) }
        }
    }

    // Si el elemento enfocado desaparece (p. ej. la app reescribe sus filas en TvProvider y el
    // póster enfocado deja de existir), el foco vuelve a la app del dock en vez de caer en el
    // primer elemento de la pantalla (el engranaje).
    val scope = rememberCoroutineScope()
    val screenHasFocus = remember { BooleanArray(1) } // sin estado de Compose: no recompone
    val onScreenFocus: (Boolean) -> Unit = { has ->
        val lost = screenHasFocus[0] && !has
        screenHasFocus[0] = has
        if (lost && apps.isNotEmpty()) {
            scope.launch {
                withFrameNanos { }
                if (!screenHasFocus[0]) {
                    Log.i(HomeViewModel.TAG, "Foco perdido; vuelvo al dock")
                    runCatching { returnToDock().requestFocus() }
                }
            }
        }
    }

    // Estado de la fila elevado aquí para que no se pierda la posición al salir del dock.
    val rowState = rememberLazyListState()

    // Home estando en TvHome: se cierran menús y paneles, la fila vuelve al inicio y el foco a la
    // primera app. La tira sigue sola: cambia a la de la primera app, o (si ya era esa) vuelve al inicio al perder el foco.
    LaunchedEffect(viewModel) {
        viewModel.openSettingsPending.collect { pending ->
            if (!pending) return@collect
            viewModel.onOpenSettingsHandled()
            showGearMenu = false
            showAppsDialog = false
            menuPkg = null
            movingPkg = null
            showSettings = true
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.homeInTvHome.collect {
            // Home cierra lo que haya abierto encima.
            showGearMenu = false
            showSettings = false
            showAppsDialog = false
            menuPkg = null
            movingPkg = null
            val first = apps.firstOrNull() ?: return@collect
            Log.i(HomeViewModel.TAG, "HOME en TvHome: foco a ${first.packageName}")
            rowState.scrollToItem(0)
            withFrameNanos { }
            runCatching { requesterFor(first.packageName).requestFocus() }
                .onFailure { Log.w(HomeViewModel.TAG, "HOME: no se pudo enfocar la primera app", it) }
        }
    }

    // Modo mover: IZQ/DER mueven la app, OK o BACK la fijan. Todas las teclas del control se
    // consumen mientras dura, así el foco no sale de la tarjeta.
    val onMoveKey: (KeyEvent) -> Boolean = handler@{ e ->
        val pkg = movingPkg ?: return@handler false
        val keys = moveKeys[0] ?: return@handler false
        val key = when (e.key) {
            Key.DirectionLeft -> MoveKey.Left
            Key.DirectionRight -> MoveKey.Right
            Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> MoveKey.Confirm
            Key.Back -> MoveKey.Back
            Key.DirectionUp -> MoveKey.Up
            Key.DirectionDown -> MoveKey.Down
            else -> return@handler false
        }
        when (val effect = keys.onKey(key, e.type == KeyEventType.KeyDown, e.nativeKeyEvent.repeatCount)) {
            is MoveEffect.Move -> {
                scrollBeforeMove[0] = rowState.firstVisibleItemIndex to rowState.firstVisibleItemScrollOffset
                viewModel.moveApp(pkg, effect.delta)
            }
            MoveEffect.Exit -> movingPkg = null
            MoveEffect.None -> Unit
        }
        true
    }

    // Tras cada movimiento (la fila ya tiene el orden nuevo): LazyRow sigue a la primera tarjeta
    // visible por su clave y, si esa es la que se movió, desplaza la vista. Se vuelve a la
    // posición de antes (solo se mueve la tarjeta) y se asegura que la tarjeta se vea entera.
    LaunchedEffect(apps) {
        val pkg = movingPkg ?: return@LaunchedEffect
        val (i, off) = scrollBeforeMove[0] ?: return@LaunchedEffect
        scrollBeforeMove[0] = null
        val index = apps.indexOfFirst { it.packageName == pkg }
        if (index < 0) return@LaunchedEffect
        withFrameNanos { }
        rowState.scrollToItem(i, off)
        rowState.ensureVisible(index)
    }

    apps.firstOrNull { it.packageName == menuPkg }?.let { app ->
        val pkg = app.packageName
        val focusCard: (String) -> Unit = { target ->
            runCatching { requesterFor(target).requestFocus() }
                .onFailure { Log.w(HomeViewModel.TAG, "Menú: no se pudo enfocar $target", it) }
        }
        AppMenu(
            appLabel = app.label,
            options = appMenuOptions(apps.size),
            onSelect = { option ->
                menuPkg = null
                when (option) {
                    AppMenuOption.MOVE -> {
                        focusCard(pkg)
                        moveKeys[0] = MoveModeKeys()
                        movingPkg = pkg
                    }
                    AppMenuOption.HIDE -> {
                        // El foco pasa a la vecina antes de que la tarjeta desaparezca; si no,
                        // acabaría en el engranaje.
                        focusAfterHide(pkg, apps.map { it.packageName })?.let(focusCard)
                        viewModel.setAppVisible(pkg, false)
                    }
                    AppMenuOption.INFO -> {
                        focusCard(pkg)
                        openAppInfo(context, pkg)
                    }
                }
            },
            onDismiss = {
                menuPkg = null
                focusCard(pkg)
            },
        )
    }

    if (showGearMenu) {
        GearMenu(
            homeAssigned = homeAssigned,
            onAssignHome = { showGearMenu = false; openAccessibilitySettings(context) },
            onHeynerSettings = { showGearMenu = false; showSettings = true },
            onSystemSettings = { showGearMenu = false; openSystemSettings(context) },
            onApps = { showGearMenu = false; showAppsDialog = true },
            onDismiss = {
                showGearMenu = false
                runCatching { settingsFocus.requestFocus() }
            },
        )
    }

    if (showSettings) {
        SettingsPanel(
            settings = settings,
            onChange = viewModel::updateSettings,
            onReset = viewModel::resetSettings,
            onExport = viewModel::exportBackup,
            onImport = viewModel::importBackup,
            onOpenApps = { showSettings = false; showAppsDialog = true },
            onDismiss = {
                showSettings = false
                runCatching { settingsFocus.requestFocus() }
            },
        )
    }

    if (showAppsDialog) {
        AppsDialog(
            apps = allApps,
            onToggle = viewModel::setAppVisible,
            onDismiss = {
                showAppsDialog = false
                runCatching { settingsFocus.requestFocus() }
            },
        )
    }

    // Foco inicial en la primera tarjeta en cuanto la lista existe. Solo al cargar: si la clave
    // fuera la primera app, mover una app desde el inicio mandaría el foco a la nueva primera.
    LaunchedEffect(apps.isNotEmpty()) {
        val first = apps.firstOrNull() ?: return@LaunchedEffect
        withFrameNanos { }
        runCatching { requesterFor(first.packageName).requestFocus() }
            .onFailure { Log.w(HomeViewModel.TAG, "No se pudo enfocar la primera app", it) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        FocusedBackdrop(viewModel)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .onFocusChanged { onScreenFocus(it.hasFocus) }
                .padding(vertical = Overscan.Vertical),
        ) {
            HomeTopBar(
                viewModel = viewModel,
                apps = apps,
                settingsFocusRequester = settingsFocus,
                downTarget = downFromSettings,
                homeAssigned = homeAssigned,
                hint = if (movingPkg != null) stringResource(R.string.move_hint) else null,
                onSettingsLongClick = { showGearMenu = true },
                settings = settings,
                online = online,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Overscan.Horizontal)
                    .onFocusChanged { if (it.hasFocus) viewModel.onSettingsFocused() },
            )
            // Zona de contenido: la tira, alineada abajo, 20 dp encima del dock.
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f).padding(bottom = 20.dp),
                contentAlignment = Alignment.BottomStart,
            ) {
                ContentShelf(
                    state = shelf,
                    firstItemFocus = shelfFocus,
                    upTarget = settingsFocus,
                    downTarget = returnToDock,
                    onItemFocused = viewModel::onShelfItemFocused,
                    onItemClick = { item -> launchContent(context, item, apps) },
                    onDisplayed = { displayedShelf[0] = it },
                    posterHeightDp = settings.posterHeight.dp,
                    focusedScale = settings.focusScale.factor,
                    online = online,
                )
            }
            Dock(cardHeight = settings.dockSize.heightDp.dp) {
                if (apps.isEmpty()) {
                    Text(
                        text = stringResource(R.string.loading_apps),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center),
                    )
                } else {
                    AppsRow(
                        apps = apps,
                        artFor = { app ->
                            produceState(initialValue = viewModel.peekArt(app), app) { value = viewModel.art(app) }.value
                        },
                        focusRequesterFor = requesterFor,
                        upTarget = upFromDock,
                        onFocused = { viewModel.onAppFocused(it.packageName) },
                        onClick = { launchApp(context, it) },
                        onLongClick = { menuPkg = it.packageName },
                        state = rowState,
                        movingPkg = movingPkg,
                        onMoveKey = onMoveKey,
                        onMovingFocusLost = { movingPkg = null },
                        cardSize = settings.dockSize,
                        focusedScale = settings.focusScale.dockFactor,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

/** Desplaza la fila lo justo para que el ítem [index] se vea entero. */
private suspend fun LazyListState.ensureVisible(index: Int) {
    val info = layoutInfo
    val item = info.visibleItemsInfo.firstOrNull { it.index == index }
    if (item == null) {
        scrollToItem(index)
        return
    }
    val end = info.viewportEndOffset - info.afterContentPadding
    when {
        item.offset < 0 -> animateScrollBy(item.offset.toFloat())
        item.offset + item.size > end -> animateScrollBy((item.offset + item.size - end).toFloat())
    }
}

/**
 * Barra superior con el nombre de la app enfocada. Lee el foco aquí para que moverse por el dock
 * no recomponga la pantalla.
 */
@Composable
private fun HomeTopBar(
    viewModel: HomeViewModel,
    apps: List<AppEntry>,
    settings: HomeSettings,
    settingsFocusRequester: FocusRequester,
    downTarget: () -> FocusRequester,
    homeAssigned: Boolean,
    hint: String?,
    onSettingsLongClick: () -> Unit,
    online: Boolean,
    modifier: Modifier = Modifier,
) {
    val focused by viewModel.focusedPackage.collectAsState()
    val appLabel = apps.firstOrNull { it.packageName == focused }?.label
    TopBar(
        settingsFocusRequester = settingsFocusRequester,
        downTarget = downTarget,
        leftText = topBarLeftText(hint, homeAssigned, appLabel, settings.showAppName),
        leftStyle = topBarLeftStyle(hint, homeAssigned),
        onSettingsLongClick = onSettingsLongClick,
        clockMode = settings.clockMode,
        showDate = settings.showDate,
        online = online,
        modifier = modifier,
    )
}

/** Fondo de la app enfocada. Lee el estado aquí para que un cambio de fondo no recomponga la pantalla. */
@Composable
private fun FocusedBackdrop(viewModel: HomeViewModel) {
    val state by viewModel.backdrop.collectAsState()
    HomeBackground(backdrop = (state as? BackdropState.Ready)?.image)
}

/**
 * Abre un póster, solo dentro de la app que lo publicó. Si el `intent_uri` no sirve, apunta a
 * otro paquete, no resuelve o falla al lanzarse, abre la app normalmente como respaldo.
 */
private fun launchContent(context: Context, item: ContentItem, apps: List<AppEntry>) {
    val fallback = {
        val app = apps.firstOrNull { it.packageName == item.packageName }
        if (app != null) {
            launchApp(context, app)
        } else {
            context.packageManager.getLeanbackLaunchIntentForPackage(item.packageName)
                ?.let { runCatching { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
        }
    }
    when (val target = resolveLaunch(item.intentUri)) {
        LaunchTarget.OpenApp -> {
            Log.w(HomeViewModel.TAG, "intent_uri inválido (${item.packageName}): abro la app")
            fallback()
        }
        is LaunchTarget.OpenContent -> {
            val intent = try {
                Intent.parseUri(target.uri, Intent.URI_INTENT_SCHEME)
            } catch (e: Exception) {
                Log.w(HomeViewModel.TAG, "parseUri falló (${item.packageName}): $e; abro la app")
                fallback()
                return
            }
            if (!contentTargetAllowed(intent.component?.packageName, intent.`package`, item.packageName)) {
                Log.w(HomeViewModel.TAG, "El contenido de ${item.packageName} apunta a otro paquete; abro la app")
                fallback()
                return
            }
            // El URI lo escribe otra app: sin selector (esquivaría el paquete) y sin sus flags
            // (p. ej. FLAG_GRANT_*).
            intent.selector = null
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            // Enlaces sin componente (https://…, twitch://…): solo en la app que los publicó.
            if (intent.component == null) intent.setPackage(item.packageName)
            if (intent.resolveActivity(context.packageManager) == null) {
                Log.w(HomeViewModel.TAG, "Nada resuelve el contenido de ${item.packageName}; abro la app")
                fallback()
                return
            }
            try {
                context.startActivity(intent)
                Log.i(HomeViewModel.TAG, "Contenido abierto: ${item.packageName} → ${intent.component ?: intent.`package`}")
            } catch (e: Exception) {
                Log.w(HomeViewModel.TAG, "No se pudo abrir el contenido de ${item.packageName}: $e; abro la app")
                fallback()
            }
        }
    }
}

/**
 * Pantalla del sistema con la información de una app (desinstalar, permisos, forzar cierre…).
 * CLEAR_TASK: si Ajustes seguía abierto detrás, Atrás pasaría por su menú antes de volver aquí.
 */
private fun openAppInfo(context: Context, pkg: String) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", pkg, null))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    try {
        context.startActivity(intent)
    } catch (e: Exception) {
        Log.w(HomeViewModel.TAG, "No se pudo abrir la información de $pkg", e)
    }
}

private fun launchApp(context: Context, app: AppEntry) {
    val intent = app.launchIntent
    if (intent == null) {
        Log.w(HomeViewModel.TAG, "Sin intent de lanzamiento: ${app.packageName}")
        showOpenFailed(context, app)
        return
    }
    try {
        context.startActivity(intent)
    } catch (e: Exception) {
        // ActivityNotFound (p. ej. desinstalada justo antes), SecurityException, etc.
        Log.e(HomeViewModel.TAG, "No se pudo abrir ${app.packageName}", e)
        showOpenFailed(context, app)
    }
}

private fun showOpenFailed(context: Context, app: AppEntry) =
    Toast.makeText(context, context.getString(R.string.app_open_failed, app.label), Toast.LENGTH_LONG).show()
