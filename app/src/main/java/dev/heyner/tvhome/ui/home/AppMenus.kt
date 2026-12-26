package dev.heyner.tvhome.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import dev.heyner.tvhome.data.AppArt
import dev.heyner.tvhome.data.model.AppEntry
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.ListItem
import androidx.tv.material3.Switch
import androidx.tv.material3.Text
import dev.heyner.tvhome.R

private val ThumbShape = RoundedCornerShape(6.dp)

/**
 * Panel de diálogo. Ignora el resto de la pulsación larga que lo abrió (repeticiones y el soltar)
 * para que no active la primera opción ([OpeningKeyGuard]).
 */
@Composable
private fun Panel(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        val guard = remember { OpeningKeyGuard() }
        Column(
            modifier = Modifier
                .width(380.dp)
                .background(MenuFill, MenuShape)
                .border(MenuBorder, MenuShape)
                .padding(24.dp)
                .onPreviewKeyEvent { e ->
                    guard.consume(e.type == KeyEventType.KeyDown, e.nativeKeyEvent.repeatCount)
                },
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(text = title, color = Color.White, fontSize = 18.sp)
            content()
        }
    }
}

/** Mantener OK sobre el engranaje: qué ajustes abrir. */
@Composable
fun GearMenu(
    anchor: MenuAnchor?,
    /** Home sin asignar: la primera opción lleva a activarlo. */
    homeAssigned: Boolean,
    onAssignHome: () -> Unit,
    onHeynerSettings: () -> Unit,
    onSystemSettings: () -> Unit,
    onApps: () -> Unit,
    /** null si no se puede suspender (servicio de Home apagado). */
    onSuspend: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val items = buildList {
        if (!homeAssigned) add(MenuItem(R.drawable.ic_home, stringResource(R.string.assign_home), onAssignHome))
        add(MenuItem(R.drawable.ic_tune, stringResource(R.string.app_settings), onHeynerSettings))
        add(MenuItem(R.drawable.ic_settings, stringResource(R.string.system_settings), onSystemSettings))
        add(MenuItem(R.drawable.ic_apps, stringResource(R.string.apps_order), onApps))
        if (onSuspend != null) add(MenuItem(R.drawable.ic_suspend, stringResource(R.string.suspend), onSuspend))
    }
    AnchoredMenu(anchor, items, onDismiss)
}

/** Mantener OK sobre una app del dock: qué hacer con ella. */
@Composable
fun AppMenu(anchor: MenuAnchor?, options: List<AppMenuOption>, onSelect: (AppMenuOption) -> Unit, onDismiss: () -> Unit) {
    val items = options.map { option ->
        val icon = when (option) {
            AppMenuOption.MOVE -> R.drawable.ic_move
            AppMenuOption.HIDE -> R.drawable.ic_hide
            AppMenuOption.INFO -> R.drawable.ic_info
        }
        MenuItem(icon, option.label) { onSelect(option) }
    }
    AnchoredMenu(anchor, items, onDismiss)
}

/** Mantener OK sobre un póster de "Seguir viendo": quitar ese título o toda su app. */
@Composable
fun ResumeMenu(anchor: MenuAnchor?, appLabel: String, onRemove: () -> Unit, onBlockApp: () -> Unit, onDismiss: () -> Unit) {
    AnchoredMenu(
        anchor,
        listOf(
            MenuItem(R.drawable.ic_remove, stringResource(R.string.resume_remove), onRemove),
            MenuItem(R.drawable.ic_block, stringResource(R.string.resume_block_app, appLabel), onBlockApp),
        ),
        onDismiss,
    )
}

/** Interruptor por app: "Apps" (desde el menú del engranaje o los Ajustes): todas las apps con
 * visible/oculta, y "Apps en Seguir viendo". */
@Composable
fun AppsDialog(
    title: String,
    apps: List<AppToggle>,
    artFor: @Composable (AppEntry) -> AppArt?,
    onToggle: (String, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val first = remember { FocusRequester() }
    val firstPkg = apps.firstOrNull()?.app?.packageName
    Panel(title = title, onDismiss = onDismiss) {
        LazyColumn(modifier = Modifier.heightIn(max = 380.dp)) {
            items(apps, key = { it.app.packageName }) { item ->
                ListItem(
                    selected = false,
                    onClick = { onToggle(item.app.packageName, !item.visible) },
                    leadingContent = { AppThumb(artFor(item.app)) },
                    headlineContent = { Text(item.app.label) },
                    trailingContent = { Switch(checked = item.visible, onCheckedChange = null) },
                    modifier = if (item.app.packageName == firstPkg) Modifier.focusRequester(first) else Modifier,
                )
            }
        }
    }
    LaunchedEffect(apps.isNotEmpty()) {
        if (apps.isEmpty()) return@LaunchedEffect
        withFrameNanos { }
        runCatching { first.requestFocus() }
    }
}

/** Portada pequeña de una app; el hueco no cambia de tamaño mientras carga. */
@Composable
private fun AppThumb(art: AppArt?) {
    val image = remember(art) { (art?.banner ?: art?.icon)?.asImageBitmap() }
    Box(Modifier.size(57.dp, 32.dp).clip(ThumbShape).background(Color.White.copy(alpha = 0.1f))) {
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = if (art?.banner != null) ContentScale.Crop else ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
