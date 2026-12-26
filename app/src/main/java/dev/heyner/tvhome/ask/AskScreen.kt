package dev.heyner.tvhome.ask

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dev.heyner.tvhome.R
import dev.heyner.tvhome.ui.theme.Overscan
import dev.heyner.tvhome.ui.theme.TvHomeColors
import kotlinx.coroutines.launch

private const val SCROLL_STEP = 200f
private val CardHeight = 150.dp
private val CardWidth = 272.dp

/** Pregunta arriba, respuesta, títulos con póster y botones abajo. */
@Composable
fun AskScreen(
    state: AskState,
    hasCatalog: Boolean,
    onAsk: () -> Unit,
    onEnterKey: (KeyKind) -> Unit,
    onOpenApp: (WatchApp) -> Unit,
) {
    val main = remember { FocusRequester() }
    val firstCard = remember { FocusRequester() }
    val titles = (state as? AskState.Answered)?.titles.orEmpty()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(TvHomeColors.BackgroundTop, TvHomeColors.BackgroundBottom)))
            .padding(horizontal = Overscan.Horizontal, vertical = Overscan.Vertical),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.ask_title), color = TvHomeColors.Accent, fontSize = 16.sp)
        questionOf(state)?.let {
            Text("“$it”", color = TvHomeColors.OnSurfaceMuted, fontSize = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        AnswerText(state, compact = titles.isNotEmpty(), modifier = Modifier.weight(1f).fillMaxWidth())
        (state as? AskState.Answered)?.notice?.let {
            Text(stringResource(it), color = TvHomeColors.OnSurfaceMuted, fontSize = 14.sp)
        }
        if (titles.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                titles.forEachIndexed { i, title ->
                    TitleCard(title, onOpenApp, if (i == 0) Modifier.focusRequester(firstCard) else Modifier)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            val needsKey = state == AskState.NeedsKey
            Button(
                onClick = { if (needsKey) onEnterKey(KeyKind.CLAUDE) else onAsk() },
                modifier = Modifier.focusRequester(main),
            ) {
                Text(stringResource(if (needsKey) R.string.ask_enter_key else R.string.ask_again))
            }
            if (state is AskState.Problem && state.message == R.string.ask_bad_key) {
                Button(onClick = { onEnterKey(KeyKind.CLAUDE) }) { Text(stringResource(R.string.ask_enter_key)) }
            }
            if (!hasCatalog && !needsKey) {
                Button(onClick = { onEnterKey(KeyKind.TMDB) }) { Text(stringResource(R.string.ask_enter_tmdb_key)) }
            }
            if (titles.isNotEmpty()) {
                Text(stringResource(R.string.ask_source), color = TvHomeColors.OnSurfaceMuted, fontSize = 12.sp)
            }
        }
    }
    // Al llegar títulos el foco va al primero; si no, al botón de preguntar.
    LaunchedEffect(state) {
        withFrameNanos { }
        runCatching { (if (titles.isNotEmpty()) firstCard else main).requestFocus() }
    }
}

/** Texto de la respuesta. Solo se puede enfocar si no cabe: entonces arriba / abajo lo desplazan. */
@Composable
private fun AnswerText(state: AskState, compact: Boolean, modifier: Modifier) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(state) { scroll.scrollTo(0) }
    Column(
        modifier
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { e ->
                // En los extremos la tecla pasa, y el foco sale del texto.
                val step = when {
                    e.key == Key.DirectionUp && scroll.canScrollBackward -> -SCROLL_STEP
                    e.key == Key.DirectionDown && scroll.canScrollForward -> SCROLL_STEP
                    else -> return@onKeyEvent false
                }
                if (e.type == KeyEventType.KeyDown) scope.launch { scroll.animateScrollBy(step) }
                true
            }
            .focusable(scroll.canScrollForward || scroll.canScrollBackward)
            .border(1.dp, if (focused) TvHomeColors.Accent else Color.Transparent, RoundedCornerShape(8.dp))
            .verticalScroll(scroll)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            bodyOf(state),
            color = TvHomeColors.OnSurface,
            fontSize = if (compact) 20.sp else 24.sp,
            lineHeight = if (compact) 28.sp else 34.sp,
        )
    }
}

/** Póster, título y dónde verlo. OK abre la app si está instalada. */
@Composable
private fun TitleCard(title: FoundTitle, onOpenApp: (WatchApp) -> Unit, modifier: Modifier) {
    Card(
        onClick = { title.app?.let(onOpenApp) },
        modifier = modifier.width(CardWidth).height(CardHeight),
        scale = CardDefaults.scale(focusedScale = 1.04f),
        colors = CardDefaults.colors(containerColor = TvHomeColors.Surface),
    ) {
        Row(Modifier.fillMaxSize()) {
            AsyncImage(
                model = title.posterUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.width(100.dp).fillMaxHeight().background(TvHomeColors.BackgroundTop),
            )
            Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(
                        title.title,
                        color = TvHomeColors.OnSurface,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    title.year?.let { Text(it.toString(), color = TvHomeColors.OnSurfaceMuted, fontSize = 13.sp) }
                }
                Text(
                    whereToWatch(title),
                    color = if (title.app != null) TvHomeColors.Accent else TvHomeColors.OnSurfaceMuted,
                    fontSize = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun whereToWatch(title: FoundTitle): String = when {
    title.app != null -> stringResource(R.string.ask_open_app, title.app.label)
    title.streaming.isNotEmpty() -> stringResource(R.string.ask_not_installed, title.streaming.first())
    title.paid.isNotEmpty() -> stringResource(R.string.ask_paid, title.paid.first())
    else -> stringResource(R.string.ask_nowhere)
}

private fun questionOf(state: AskState): String? = when (state) {
    is AskState.Thinking -> state.question
    is AskState.Answered -> state.question
    is AskState.Problem -> state.question
    AskState.Idle, AskState.NeedsKey -> null
}

@Composable
private fun bodyOf(state: AskState): String = when (state) {
    AskState.Idle -> stringResource(R.string.ask_idle)
    AskState.NeedsKey -> stringResource(R.string.ask_needs_key)
    is AskState.Thinking -> stringResource(if (state.searching) R.string.ask_searching else R.string.ask_thinking)
    is AskState.Answered -> state.answer
    is AskState.Problem -> {
        val message = stringResource(state.message)
        state.status?.let { stringResource(R.string.ask_status, message, it) } ?: message
    }
}
