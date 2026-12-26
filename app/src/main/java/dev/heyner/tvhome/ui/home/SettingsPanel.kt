package dev.heyner.tvhome.ui.home

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.tv.material3.DenseListItem
import androidx.tv.material3.Text
import dev.heyner.tvhome.R
import dev.heyner.tvhome.ask.ApiKeyStore
import dev.heyner.tvhome.ask.KeyKind
import dev.heyner.tvhome.ask.VoiceOutput
import dev.heyner.tvhome.data.ClaudeVoice
import dev.heyner.tvhome.data.HomeSettings
import dev.heyner.tvhome.ui.theme.TvHomeColors
import dev.heyner.tvhome.ui.theme.fontFamilyFor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SideShape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp)
private val SideColor = Color(0xFC202024)

/**
 * "Ajustes de HeynerTV": panel a la derecha sin oscurecer el resto, para ver el home cambiar
 * en vivo detrás. OK o › pasa al valor siguiente; ‹ al anterior. Cada cambio se guarda al momento.
 */
@Composable
fun SettingsPanel(
    settings: HomeSettings,
    onChange: (HomeSettings) -> Unit,
    onReset: () -> Unit,
    onExport: suspend () -> String?,
    onImport: suspend () -> ImportResult,
    onOpenApps: () -> Unit,
    onOpenResumeApps: () -> Unit,
    onOpenKey: (KeyKind) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        // La ventana ocupa todo el ancho (usePlatformDefaultWidth = false): el panel se alinea
        // a la derecha dentro de un Box, y sin atenuar para ver el home detrás.
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(0f) }
        // Ignora el resto de la pulsación que lo abrió (repeticiones y el soltar).
        val guard = remember { OpeningKeyGuard() }
        val first = remember { FocusRequester() }
        VoiceSample(settings.claudeVoice)
        var confirmReset by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        // Resultado de exportar / importar, visible en la fila durante 3 s.
        var exportMsg by remember { mutableStateOf<Int?>(null) } // id de string
        var importMsg by remember { mutableStateOf<Int?>(null) }
        LaunchedEffect(exportMsg) { if (exportMsg != null) { delay(3_000); exportMsg = null } }
        LaunchedEffect(importMsg) { if (importMsg != null) { delay(3_000); importMsg = null } }
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
        Column(
            modifier = Modifier
                .width(400.dp)
                .fillMaxHeight()
                .background(SideColor, SideShape)
                .padding(horizontal = 20.dp, vertical = 28.dp)
                .onPreviewKeyEvent { e ->
                    guard.consume(e.type == KeyEventType.KeyDown, e.nativeKeyEvent.repeatCount)
                },
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(text = stringResource(R.string.app_settings), color = Color.White, fontSize = 20.sp)
            val listState = rememberLazyListState()
            val more by remember { derivedStateOf { listState.canScrollForward } }
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f),
            ) {
                SettingRow.entries.groupBy { it.section }.forEach { (section, rows) ->
                    item(key = "section-" + section.name) { SectionTitle(section) }
                    items(rows, key = { it.name }) { row ->
                        val enabled = isEnabled(settings, row)
                        DenseListItem(
                            selected = false,
                            enabled = enabled,
                            onClick = { onChange(cycle(settings, row, +1)) },
                            headlineContent = { Text(row.label) },
                            trailingContent = {
                                // La fila de fuente se muestra con su propia fuente: vista previa.
                                val family = if (row == SettingRow.FONT) fontFamilyFor(settings.font) else null
                                val value = stringResource(R.string.settings_value, valueLabel(settings, row))
                                Text(value, fontSize = 14.sp, fontFamily = family)
                            },
                            modifier = Modifier
                                .then(if (row.ordinal == 0) Modifier.focusRequester(first) else Modifier)
                                // Al volver a la primera fila se ve también el título de su sección.
                                .onFocusChanged {
                                    if (it.isFocused && row.ordinal == 0) scope.launch { listState.animateScrollToItem(0) }
                                }
                                .onPreviewKeyEvent { e ->
                                    val delta = when (e.key) {
                                        Key.DirectionLeft -> -1
                                        Key.DirectionRight -> +1
                                        else -> return@onPreviewKeyEvent false
                                    }
                                    // Fila atenuada: se puede enfocar pero no cambia.
                                    if (enabled && e.type == KeyEventType.KeyDown) onChange(cycle(settings, row, delta))
                                    true
                                },
                        )
                    }
                    if (section == SettingSection.CONTENT) item(key = "resume-apps") {
                        DenseListItem(
                            selected = false,
                            enabled = settings.showContinueWatching,
                            onClick = onOpenResumeApps,
                            headlineContent = { Text(stringResource(R.string.settings_resume_apps)) },
                        )
                    }
                }
                item(key = "apps") {
                    DenseListItem(
                        selected = false,
                        onClick = onOpenApps,
                        headlineContent = { Text(stringResource(R.string.settings_apps_order)) },
                    )
                }
                items(KeyKind.entries, key = { "key-" + it.name }) { kind ->
                    val label = when (kind) {
                        KeyKind.CLAUDE -> R.string.settings_claude_key
                        KeyKind.TMDB -> R.string.settings_tmdb_key
                        KeyKind.VOICE -> R.string.settings_voice_key
                    }
                    DenseListItem(
                        selected = false,
                        onClick = { onOpenKey(kind) },
                        headlineContent = { Text(stringResource(label)) },
                    )
                }
                item(key = "section-" + SettingSection.BACKUP.name) { SectionTitle(SettingSection.BACKUP) }
                item(key = "export") {
                    DenseListItem(
                        selected = false,
                        onClick = {
                            scope.launch {
                                exportMsg = if (onExport() != null) R.string.backup_saved else R.string.backup_save_failed
                            }
                        },
                        headlineContent = { Text(stringResource(exportMsg ?: R.string.backup_export)) },
                    )
                }
                item(key = "import") {
                    DenseListItem(
                        selected = false,
                        onClick = {
                            scope.launch {
                                importMsg = when (onImport()) {
                                    ImportResult.OK -> R.string.backup_restored
                                    ImportResult.MISSING -> R.string.backup_missing
                                    ImportResult.INVALID -> R.string.backup_invalid
                                }
                            }
                        },
                        headlineContent = { Text(stringResource(importMsg ?: R.string.backup_import)) },
                    )
                }
                item(key = "reset") {
                    DenseListItem(
                        selected = false,
                        onClick = {
                            if (confirmReset) onReset()
                            confirmReset = !confirmReset
                        },
                        headlineContent = {
                            Text(stringResource(if (confirmReset) R.string.settings_reset_confirm else R.string.settings_reset))
                        },
                        modifier = Modifier.onFocusChanged { if (!it.isFocused) confirmReset = false },
                    )
                }
            }
            // Alto reservado aunque esté vacío, para que la lista no salte.
            Text(
                text = if (more) stringResource(R.string.settings_more) else "",
                color = TvHomeColors.OnSurfaceMuted,
                fontSize = 13.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally).height(18.dp),
            )
        }
        }
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { first.requestFocus() }
        }
    }
}

/** Al cambiar la voz de Claude suena una muestra; al pasar rápido por varias, solo la última. */
@Composable
private fun VoiceSample(voice: ClaudeVoice) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sampleText = stringResource(R.string.voice_sample)
    // Se crea con la primera muestra: antes no hay que pausar lo que esté sonando.
    var output by remember { mutableStateOf<VoiceOutput?>(null) }
    var last by remember { mutableStateOf(voice) }
    LaunchedEffect(voice) {
        if (voice == last) return@LaunchedEffect
        last = voice
        output?.stop()
        delay(500)
        if (!ApiKeyStore(context, KeyKind.VOICE).hasKey()) {
            Toast.makeText(context, R.string.voice_sample_no_key, Toast.LENGTH_LONG).show()
            return@LaunchedEffect
        }
        val current = output ?: VoiceOutput(context, scope) { }.also { output = it }
        current.sample(sampleText, voice.label) {
            Toast.makeText(context, R.string.voice_sample_failed, Toast.LENGTH_LONG).show()
        }
    }
    DisposableEffect(Unit) { onDispose { output?.release() } }
}

@Composable
private fun SectionTitle(section: SettingSection) {
    Text(
        text = section.label,
        color = TvHomeColors.Accent,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 2.dp),
    )
}
