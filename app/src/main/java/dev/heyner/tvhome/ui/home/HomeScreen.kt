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
import dev.heyner.tvhome.ask.ApiKeyActivity
import dev.heyner.tvhome.data.resumeKey
import dev.heyner.tvhome.data.BackdropMode
import dev.heyner.tvhome.data.AppArt
import dev.heyner.tvhome.data.HomeSettings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import dev.heyner.tvhome.home.HomeButtonService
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
    var menuAnchor by remember { mutableStateOf<MenuAnchor?>(null) }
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
    // Póster de "Seguir viendo" con el menú abierto (mantener OK) y diálogo de apps de esa fila.
    var resumeMenu by remember { mutableStateOf<ContentItem?>(null) }
    var showResumeApps by remember { mutableStateOf(false) }
    val resumeApps by viewModel.resumeApps.collectAsState()
    val resumeFocus = remember { mutableMapOf<String, FocusRequester>() }
    val resumeRequesterFor: (ContentItem) -> FocusRequester = { resumeFocus.getOrPut(resumeKey(it)) { FocusRequester() } }
    val appsCardFocus = remember { FocusRequester() }
    val resume by viewModel.resume.collectAsState()
    // La fila "Seguir viendo" de abajo solo asoma; al entrar en ella toda la pantalla sube (0..1).
    val slide = remember { Animatable(0f) }
    LaunchedEffect(viewModel) {
        viewModel.focusArea
            .map { it == FocusArea.Resume }
            .distinctUntilChanged()
            .collectLatest { up -> slide.animateTo(if (up) 1f else 0f, tween(SLIDE_MS)) }
    }
    var showAppGrid by remember { mutableStateOf(false) }
    val gridApps by viewModel.gridApps.collectAsState()
    val appFocus = remember { mutableMapOf<String, FocusRequester>() }
    val requesterFor: (String) -> FocusRequester = { pkg -> appFocus.getOrPut(pkg) { FocusRequester() } }

    // Estado de la fila elevado aquí para que no se pierda la posición al salir del dock.
    val rowState = rememberLazyListState()

    val returnToDock: () -> FocusRequester = {
        // La misma app que tenía el foco (o la primera en pantalla, p. ej. si la desinstalaron).
        val onScreen = rowState.layoutInfo.visibleItemsInfo.map { it.key }
        dockReturnPackage(viewModel.focusedPackage.value, apps.map { it.packageName }, onScreen)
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

    // BACK: con el foco en la tira, la fila de abajo o el engranaje vuelve a la app del dock; en el dock no hace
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

    // Home estando en TvHome: se cierran menús y paneles, la fila vuelve al inicio y el foco a la
    // primera app. La tira sigue sola: cambia a la de la primera app, o (si ya era esa) vuelve al inicio al perder el foco.
    LaunchedEffect(viewModel) {
        viewModel.openSettingsPending.collect { pending ->
            if (!pending) return@collect
            viewModel.onOpenSettingsHandled()
            showGearMenu = false
            showAppsDialog = false
            showAppGrid = false
            showResumeApps = false
            resumeMenu = null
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
            showAppGrid = false
            showResumeApps = false
            resumeMenu = null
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

    val artFor: @Composable (AppEntry) -> AppArt? = { app ->
        produceState(initialValue = viewModel.peekArt(app), app) { value = viewModel.art(app) }.value
    }

    apps.firstOrNull { it.packageName == menuPkg }?.let { app ->
        val pkg = app.packageName
        val focusCard: (String) -> Unit = { target ->
            runCatching { requesterFor(target).requestFocus() }
                .onFailure { Log.w(HomeViewModel.TAG, "Menú: no se pudo enfocar $target", it) }
        }
        AppMenu(
            anchor = menuAnchor,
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

    resumeMenu?.let { item ->
        val focusPoster: (ContentItem?) -> Unit = { target ->
            runCatching { (target?.let(resumeRequesterFor) ?: returnToDock()).requestFocus() }
                .onFailure { Log.w(HomeViewModel.TAG, "Seguir viendo: no se pudo devolver el foco", it) }
        }
        ResumeMenu(
            anchor = menuAnchor,
            appLabel = apps.firstOrNull { it.packageName == item.packageName }?.label ?: item.packageName,
            // El foco pasa a otro póster antes de que este desaparezca.
            onRemove = {
                resumeMenu = null
                focusPoster(focusAfterRemove(resume, item) { resumeKey(it) == resumeKey(item) })
                viewModel.dismissResume(item)
            },
            onBlockApp = {
                resumeMenu = null
                focusPoster(focusAfterRemove(resume, item) { it.packageName == item.packageName })
                viewModel.setResumeVisible(item.packageName, false)
            },
            onDismiss = {
                resumeMenu = null
                focusPoster(item)
            },
        )
    }

    if (showResumeApps) {
        AppsDialog(
            title = stringResource(R.string.resume_apps_title),
            apps = resumeApps,
            artFor = artFor,
            onToggle = viewModel::setResumeVisible,
            onDismiss = {
                showResumeApps = false
                runCatching { settingsFocus.requestFocus() }
            },
        )
    }

    if (showGearMenu) {
        GearMenu(
            anchor = menuAnchor,
            homeAssigned = homeAssigned,
            onAssignHome = { showGearMenu = false; openAccessibilitySettings(context) },
            onHeynerSettings = { showGearMenu = false; showSettings = true },
            onSystemSettings = { showGearMenu = false; openSystemSettings(context) },
            onApps = { showGearMenu = false; showAppsDialog = true },
            onSuspend = if (homeAssigned && HomeButtonService.canSuspend) {
                {
                    showGearMenu = false
                    runCatching { returnToDock().requestFocus() }
                    suspendDevice(context)
                }
            } else {
                null
            },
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
            onOpenResumeApps = { showSettings = false; showResumeApps = true },
            onOpenKey = { context.startActivity(ApiKeyActivity.intent(context, it)) },
            onDismiss = {
                showSettings = false
                runCatching { settingsFocus.requestFocus() }
            },
        )
    }

    if (showAppsDialog) {
        AppsDialog(
            title = stringResource(R.string.apps_title),
            apps = allApps,
            artFor = artFor,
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

    // Lo que baja la fila de "Seguir viendo" respecto al dock, y lo que sube la pantalla al entrar en ella.
    val slideDistance = (settings.posterHeight.dp + RESUME_TITLE_DP).dp + RESUME_GAP

    if (showAppGrid) {
        AppGrid(
            apps = gridApps,
            artFor = artFor,
            focusedScale = settings.focusScale.dockFactor,
            onOpen = { app ->
                showAppGrid = false
                runCatching { returnToDock().requestFocus() }
                launchApp(context, app)
            },
            onInfo = { openAppInfo(context, it.packageName) },
            onDismiss = {
                showAppGrid = false
                runCatching { appsCardFocus.requestFocus() }
            },
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        FocusedBackdrop(viewModel)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { translationY = -slide.value * slideDistance.toPx() }
                .onFocusChanged { onScreenFocus(it.hasFocus) },
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = Overscan.Vertical),
        ) {
            HomeTopBar(
                viewModel = viewModel,
                apps = apps,
                settingsFocusRequester = settingsFocus,
                downTarget = downFromSettings,
                homeAssigned = homeAssigned,
                hint = if (movingPkg != null) stringResource(R.string.move_hint) else null,
                onSettingsLongClick = { menuAnchor = it; showGearMenu = true },
                settings = settings,
                online = online,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Overscan.Horizontal)
                    .onFocusChanged { if (it.hasFocus) viewModel.onSettingsFocused() },
            )
            // Zona de contenido: la tira, alineada abajo, 8 dp encima del dock.
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f).padding(bottom = 8.dp),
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
            Dock(
                cardHeight = settings.dockSize.heightDp.dp,
                fill = if (settings.backdropMode == BackdropMode.PHOTO) DockSpec.PhotoFill else DockSpec.Fill,
            ) {
                if (apps.isEmpty()) {
                    Text(
                        text = stringResource(R.string.loading_apps),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center),
                    )
                } else {
                    AppsRow(
                        apps = apps,
                        artFor = artFor,
                        focusRequesterFor = requesterFor,
                        upTarget = upFromDock,
                        downTarget = { resume.firstOrNull()?.let(resumeRequesterFor) ?: FocusRequester.Cancel },
                        appsCardFocus = appsCardFocus,
                        onAppsCardFocused = viewModel::onAppsCardFocused,
                        onAppsCardClick = { showAppGrid = true },
                        onFocused = { viewModel.onAppFocused(it.packageName) },
                        onClick = { launchApp(context, it) },
                        onLongClick = { app, anchor -> menuAnchor = anchor; menuPkg = app.packageName },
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
        if (resume.isNotEmpty()) {
            ResumeRow(
                items = resume,
                appLabel = { pkg -> apps.firstOrNull { it.packageName == pkg }?.label },
                posterHeightDp = settings.posterHeight.dp,
                focusedScale = settings.focusScale.factor,
                online = online,
                focusRequesterFor = resumeRequesterFor,
                upTarget = returnToDock,
                onFocused = viewModel::onResumeFocused,
                onClick = { item -> launchContent(context, item, apps) },
                onLongClick = { item, anchor -> menuAnchor = anchor; resumeMenu = item },
                modifier = Modifier.align(Alignment.BottomStart).offset(y = slideDistance - Overscan.Vertical),
            )
        }
        }
    }
}

/** Hueco entre el dock y la fila de abajo; en reposo asoman unos 14 dp. */
private val RESUME_GAP = 13.dp
private const val SLIDE_MS = 220

private fun suspendDevice(context: Context) {
    if (!HomeButtonService.suspendDevice()) Toast.makeText(context, R.string.suspend_failed, Toast.LENGTH_LONG).show()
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
    onSettingsLongClick: (MenuAnchor?) -> Unit,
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
